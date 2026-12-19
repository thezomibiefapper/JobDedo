"""Orchestration: one hourly refresh run and the optional "snapshot to main" step.

Exit codes (consumed by the GitHub workflow):
    0  everything fine
    1  crash or broken configuration (registry invalid, unreadable inputs)
    2  publish gate HELD: previous data was kept, a human should look
    3  published, but something needs attention (news step crashed, runner network incident, ...)
"""
from __future__ import annotations

import dataclasses
import datetime as dt
import json
import pathlib
import subprocess
import time
from typing import Any, Callable

from .common import iso_z, parse_iso, pretty_json, read_json, to_ist, write_text_atomic
from .curate import curate_live
from .fetcher import Fetcher
from .outputs import (
    SCHEMA_VERSION, build_status, check_curated_gates, check_gates, content_hash,
    render_atom, render_index_html, validate_curated, validate_live,
)
from .enrich import enrich_notices
from .parsers import parse_feed
from .scanner import (
    RegistryError, Source, blank_status, derive_state, load_registry, merge_notices, scan_many, select_due,
)
from .snapshots import build_android_feed, validate_android_feed

# A run where EVERY scanned source fails with one of these means the runner/network is down, not the sources.
# (robots_unreachable is included because robots.txt is the first request made to every site.)
INFRA_FAILURES = {"network", "timeout", "deadline", "ssrf", "robots_unreachable"}
STATE_KEYS = ("status", "lastAttemptAt", "lastSuccessAt", "lastChangeAt", "consecutiveFailures", "lastFailureKind", "lastError",
              "itemsSeen", "itemsHistory", "etag", "lastModified", "contentHash", "tlsRelaxed")
GOV_SUFFIXES = (".gov.in", ".nic.in", ".ac.in", ".res.in", ".org.in", ".edu.in")
REGISTRY_REL = "website/src/data/sources.json"
ANDROID_REL = "android-app/app/src/main/assets/news_feed.json"
ANDROID_FEED_REL = "android-app/app/src/main/assets/android_feed.json"
WEB_NEWS_REL = "website/src/data/news-feed.json"
WEB_FALLBACK_REL = "website/src/data/generated/live.fallback.json"


def _web_data_dir(repo_root: pathlib.Path) -> pathlib.Path:
    nested = repo_root / "website" / "src" / "data"
    if nested.is_dir():
        return nested
    return repo_root / "src" / "data"


@dataclasses.dataclass
class RunOptions:
    mode: str = "live"                 # "live" | "dry-run"
    only: set[str] | None = None
    force: bool = False
    max_sources: int = 25
    skip_news: bool = False
    skip_sources: bool = False
    workers: int = 6
    budget_s: float = 720.0            # whole-run wall-clock budget
    doc_limit: int = 12                # notice documents (pdf/page) read per run; 0 disables the document pass
    pages_url: str = ""


@dataclasses.dataclass
class RunResult:
    exit_code: int
    wrote: bool
    report: dict[str, Any]


def _empty_news(now: dt.datetime) -> dict[str, Any]:
    return {"schemaVersion": 2, "generatedAt": iso_z(now), "lastCheckedIst": "", "contentHash": "", "preservedPreviousFeed": False,
            "protocol": "", "disclaimer": "", "discoveryHealth": {}, "verificationStats": {}, "boardAudit": {}, "warnings": [], "items": []}


def _default_fetcher(budget_s: float) -> Fetcher:
    return Fetcher(timeout=20, per_host_gap=2.0, retries=1, respect_robots=True,
                   tls_fallback=lambda host: any(host.endswith(s) for s in GOV_SUFFIXES),
                   deadline=time.monotonic() + budget_s)


def _default_news_builder() -> Callable[..., dict[str, Any]]:
    import verify_news_feed  # imported lazily: it lives next to this package in scripts/
    return verify_news_feed.build_payload


def _collect_aggregators(registry: list[Source], fetcher: Fetcher) -> tuple[list[dict[str, str]], dict[str, bool]]:
    """Tier-2 aggregator RSS feeds: discovery signals only; they can never publish anything alone."""
    items: list[dict[str, str]] = []
    health: dict[str, bool] = {}
    for src in registry:
        if src.tier == 1 or not src.enabled or src.parser != "rss":
            continue
        res = fetcher.fetch(src.url, extra_allowed_hosts=src.hosts, check_robots=False,
                            accept="application/rss+xml,application/atom+xml,application/xml,text/xml;q=0.9,*/*;q=0.5")
        health[f"{src.name} RSS"] = bool(res.ok)
        if res.ok:
            for raw in parse_feed(res.text, src.url)[:40]:
                items.append({"title": raw.title, "source": src.name, "href": "", "officialDirect": ""})
    return items, health


def run_refresh(repo_root: pathlib.Path, data_dir: pathlib.Path, now: dt.datetime, options: RunOptions | None = None, *,
                fetcher: Fetcher | None = None, news_builder: Callable[..., dict[str, Any]] | None = None) -> RunResult:
    options = options or RunOptions()
    started = time.monotonic()
    report: dict[str, Any] = {"startedAt": iso_z(now), "mode": options.mode, "problems": [], "gateFailures": [], "sources": [], "news": {}}
    problems: list[str] = report["problems"]
    repo_root, data_dir = pathlib.Path(repo_root), pathlib.Path(data_dir)

    web_data_dir = _web_data_dir(repo_root)
    try:
        registry = load_registry(read_json(web_data_dir / "sources.json"))
    except RegistryError as exc:
        report["fatal"] = f"registry invalid: {exc}"
        return RunResult(1, False, report)
    by_id = {s.id: s for s in registry}

    previous = read_json(data_dir / "live.json")
    if previous is not None and validate_live(previous):
        problems.append("previous live.json failed validation; starting from a clean state")
        previous = None
    previous = previous or {}
    injected_fetcher = fetcher is not None
    news_budget = min(max(20.0, options.budget_s * 0.4), options.budget_s)

    # ---------------------------------------------------------------- news
    previous_news = previous.get("news") or _empty_news(now)
    news = previous_news
    if not options.skip_news:
        try:
            news_fetcher = fetcher or _default_fetcher(news_budget)
            extra_items, extra_health = _collect_aggregators(registry, news_fetcher)
            builder = news_builder or _default_news_builder()
            news = builder(previous_news if previous_news.get("items") is not None else {}, now,
                           extra_discovery=extra_items, extra_health=extra_health, audit=False,
                           budget_s=max(20.0, news_budget))
            stats = news.get("verificationStats", {})
            report["news"] = {"published": stats.get("publishedCount"), "new": stats.get("newlyVerified"),
                              "carried": stats.get("carriedForward"), "held": stats.get("heldUnverified"),
                              "health": news.get("discoveryHealth")}
        except Exception as exc:  # the notice scan must still run if the news step breaks
            problems.append(f"news step crashed: {type(exc).__name__}: {exc}")
            news = previous_news

    # ------------------------------------------------------------- sources
    statuses: dict[str, dict] = {}
    prev_status_rows = {s.get("id"): s for s in previous.get("sources", []) if isinstance(s, dict)}
    for src in registry:
        base = blank_status(src)
        base.update({k: prev_status_rows.get(src.id, {}).get(k) for k in STATE_KEYS if k in prev_status_rows.get(src.id, {})})
        statuses[src.id] = base

    elapsed_after_news = time.monotonic() - started
    remaining_budget = max(25.0, options.budget_s - elapsed_after_news)
    reserve_for_docs = min(25.0, max(12.0, options.budget_s * 0.22)) if (not options.skip_sources and options.doc_limit > 0 and remaining_budget > 40.0) else 0.0
    scan_fetcher = fetcher if injected_fetcher else _default_fetcher(max(20.0, remaining_budget - reserve_for_docs))

    outcomes: list = []
    first_scan: set[str] = set()
    if not options.skip_sources:
        due = select_due(registry, statuses, now, force=options.force, only=options.only, limit=options.max_sources)
        first_scan = {s.id for s in due if not statuses[s.id].get("lastSuccessAt")}
        outcomes = scan_many(due, scan_fetcher, statuses, now, workers=options.workers)
        infra = [o for o in outcomes if o.notices is None and (o.report.get("failureKind") or o.status.get("lastFailureKind")) in INFRA_FAILURES]
        if len(outcomes) >= 5 and len(infra) == len(outcomes):
            problems.append(f"all {len(outcomes)} scanned sources failed with network-level errors; treated as a runner/network incident, source statuses left untouched")
            outcomes = []
        for o in outcomes:
            statuses[o.source.id] = o.status
        report["sources"] = [o.report for o in outcomes]

    notices = merge_notices(previous.get("notices", []), outcomes, now, first_scan)
    if not options.skip_sources and options.doc_limit > 0:
        try:
            enrich_budget = max(12.0, options.budget_s - (time.monotonic() - started))
            enrich_fetcher = fetcher if injected_fetcher else _default_fetcher(enrich_budget)
            report["documents"] = enrich_notices(notices, by_id, enrich_fetcher, now, limit=options.doc_limit)
        except Exception as exc:  # reading documents is a bonus; it must never stop publishing
            problems.append(f"document pass crashed: {type(exc).__name__}: {exc}")

    # ---------------------------------------------------------------- assemble
    source_rows = []
    for src in registry:
        st = statuses[src.id]
        row = {"id": src.id, "name": src.name, "tier": src.tier, "parser": src.parser, "cadence": src.cadence, "enabled": src.enabled}
        row.update({k: st.get(k) for k in STATE_KEYS if k != "status"})
        row["status"] = derive_state(src, st)
        source_rows.append(row)
    tier1 = [r for r in source_rows if r["tier"] == 1 and r["enabled"]]
    day_ago = now - dt.timedelta(hours=24)
    stats = {
        "sourcesTotal": len(tier1),
        "sourcesOk": sum(1 for r in tier1 if r["status"] == "ok"),
        "sourcesFailing": sum(1 for r in tier1 if r["status"] == "failing"),
        "sourcesDegraded": sum(1 for r in tier1 if r["status"] == "degraded"),
        "sourcesPending": sum(1 for r in tier1 if r["status"] == "pending"),
        "noticesTotal": len(notices),
        "newLast24h": sum(1 for n in notices if not n.get("backfill") and (parse_iso(n.get("firstSeenAt")) or now) >= day_ago),
        "newsItems": len(news.get("items", [])),
    }
    live: dict[str, Any] = {
        "schemaVersion": SCHEMA_VERSION, "generatedAt": iso_z(now), "lastChangeAt": iso_z(now), "contentHash": "",
        "stats": stats, "news": news, "notices": notices, "sources": source_rows,
    }
    live["contentHash"] = content_hash(live)
    if previous.get("contentHash") == live["contentHash"] and previous.get("lastChangeAt"):
        live["lastChangeAt"] = previous["lastChangeAt"]

    text = pretty_json(live)
    today = to_ist(now).date()
    failures = check_gates(live, previous or None, {s.id: s.domains for s in registry}, today,
                           cold_start=bool(first_scan) or not previous, size_bytes=len(text.encode("utf-8")))
    report["gateFailures"] = failures
    report["stats"] = stats
    report["newNotices"] = [{"title": n["title"], "source": n["sourceName"], "url": n["url"]} for n in notices
                            if n.get("firstSeenAt") == iso_z(now) and not n.get("backfill")][:25]
    report["contentChanged"] = previous.get("contentHash") != live["contentHash"]

    if failures:
        report["durationSec"] = round(time.monotonic() - started, 1)
        return RunResult(2, False, report)

    # ---------------------------------------------------------------- curate
    prev_curated = read_json(data_dir / "curated.json")
    families = read_json(web_data_dir / "families.json") or []
    base_notices = read_json(web_data_dir / "notices.json") or {}
    base_board = read_json(web_data_dir / "board.json") or []
    base_events = read_json(web_data_dir / "events.json") or []
    base_recent = read_json(web_data_dir / "recent.json") or []
    overrides = read_json(web_data_dir / "overrides.json") or {}

    curated = curate_live(
        live, families, now,
        base_notices=base_notices if isinstance(base_notices, dict) else {},
        base_board=base_board if isinstance(base_board, list) else [],
        base_events=base_events if isinstance(base_events, list) else [],
        base_recent=base_recent if isinstance(base_recent, list) else [],
        overrides=overrides if isinstance(overrides, dict) else {},
        previous_curated=prev_curated if isinstance(prev_curated, dict) else None,
    )
    curated_text = pretty_json(curated)
    curated_failures = check_curated_gates(
        curated,
        prev_curated if isinstance(prev_curated, dict) else None,
        size_bytes=len(curated_text.encode("utf-8")),
    )
    report["curated"] = curated.get("stats") or {}
    report["staleOverrides"] = curated.get("staleOverrides") or []
    report["curatedGateFailures"] = curated_failures
    if report["staleOverrides"]:
        problems.append(f"stale overrides in overrides.json: {', '.join(report['staleOverrides'][:10])}")
    if curated_failures:
        problems.extend(f"curated gate held: {f}" for f in curated_failures)

    if options.mode == "dry-run":
        report["durationSec"] = round(time.monotonic() - started, 1)
        return RunResult(2 if curated_failures else (3 if problems else 0), False, report)

    pages = options.pages_url or "https://thezomibiefapper.github.io/JobDedo/"
    data_dir.mkdir(parents=True, exist_ok=True)
    write_text_atomic(data_dir / "news-feed.json", pretty_json(news))
    android_feed = build_android_feed(live, live["generatedAt"])
    android_feed_errors = validate_android_feed(android_feed)
    if android_feed_errors:
        problems.append(f"android-feed.json skipped validation: {'; '.join(android_feed_errors[:3])}")
    else:
        write_text_atomic(data_dir / "android-feed.json", pretty_json(android_feed))
    write_text_atomic(data_dir / "feed.xml", render_atom(live, pages))
    write_text_atomic(data_dir / "index.html", render_index_html(live, pages))
    write_text_atomic(data_dir / "status.json", pretty_json(build_status(live, problems)))
    write_text_atomic(data_dir / ".nojekyll", "")
    if not curated_failures:
        write_text_atomic(data_dir / "curated.json", curated_text)
    write_text_atomic(data_dir / "live.json", text)  # last: clients treat live.json as "the release"
    report["durationSec"] = round(time.monotonic() - started, 1)
    return RunResult(2 if curated_failures else (3 if problems else 0), True, report)


# ---------------------------------------------------------------------------------- snapshot
def _git_commit_time(repo_root: pathlib.Path, rel: str) -> dt.datetime | None:
    try:
        out = subprocess.run(["git", "log", "-1", "--format=%cI", "--", rel], cwd=repo_root, capture_output=True, text=True, timeout=30, check=True).stdout.strip()
    except (OSError, subprocess.SubprocessError):
        return None
    return parse_iso(out) if out else None


def make_fallback(live: dict[str, Any]) -> dict[str, Any]:
    """A compact copy bundled into the website as the offline fallback."""
    keep = ("id", "status", "lastAttemptAt", "lastSuccessAt", "consecutiveFailures", "itemsSeen")
    return {
        "schemaVersion": SCHEMA_VERSION, "generatedAt": live["generatedAt"], "lastChangeAt": live["lastChangeAt"],
        "contentHash": live["contentHash"], "stats": live["stats"],
        "notices": live["notices"][:60],
        "sources": [{k: s.get(k) for k in keep} for s in live["sources"]],
    }


def run_snapshot(repo_root: pathlib.Path, data_dir: pathlib.Path, now: dt.datetime, *, android_min_hours: float = 2.0,
                 web_min_hours: float = 12.0, force: bool = False,
                 commit_time: Callable[[pathlib.Path, str], dt.datetime | None] | None = None) -> dict[str, Any]:
    """Copy the freshest published data into the main branch tree.

    * Android reads ``news_feed.json`` from the main branch on GitHub, so that file must keep moving.
    * The website bundles a compact fallback so it still shows something if the data host is unreachable.
    Each target is rate-limited (it triggers a Cloudflare build) and only written when its content changed.
    """
    repo_root, data_dir = pathlib.Path(repo_root), pathlib.Path(data_dir)
    commit_time = commit_time or _git_commit_time
    live = read_json(data_dir / "live.json")
    news = read_json(data_dir / "news-feed.json")
    result: dict[str, Any] = {"android": [], "web": [], "skipped": []}
    if not isinstance(live, dict) or validate_live(live) or not isinstance(news, dict):
        result["error"] = "published data is missing or invalid; nothing copied"
        return result

    def due(rel: str, min_hours: float) -> bool:
        if force:
            return True
        last = commit_time(repo_root, rel)
        return last is None or (now - last) >= dt.timedelta(hours=min_hours)

    android_path = repo_root / ANDROID_REL
    existing = read_json(android_path) or {}
    if existing.get("contentHash") != news.get("contentHash") or not android_path.exists():
        if due(ANDROID_REL, android_min_hours):
            write_text_atomic(android_path, pretty_json(news))
            result["android"].append(ANDROID_REL)
        else:
            result["skipped"].append(f"{ANDROID_REL} (changed, waiting for min interval)")

    android_feed = read_json(data_dir / "android-feed.json")
    if not isinstance(android_feed, dict) or validate_android_feed(android_feed):
        android_feed = build_android_feed(live, live["generatedAt"])
    if not validate_android_feed(android_feed):
        android_feed_path = repo_root / ANDROID_FEED_REL
        existing_af = read_json(android_feed_path) or {}
        if existing_af.get("contentHash") != android_feed.get("contentHash") or not android_feed_path.exists():
            if due(ANDROID_FEED_REL, android_min_hours):
                write_text_atomic(android_feed_path, pretty_json(android_feed))
                result["android"].append(ANDROID_FEED_REL)
            else:
                result["skipped"].append(f"{ANDROID_FEED_REL} (changed, waiting for min interval)")

    web_data_dir = _web_data_dir(repo_root)
    rel_prefix = "website/src/data" if (repo_root / "website" / "src" / "data").is_dir() else "src/data"
    fallback_rel = f"{rel_prefix}/generated/live.fallback.json"
    news_rel = f"{rel_prefix}/news-feed.json"
    curated_fb_rel = f"{rel_prefix}/generated/curated.fallback.json"

    fallback_path = repo_root / fallback_rel
    existing_fb = read_json(fallback_path) or {}
    if existing_fb.get("contentHash") != live["contentHash"] or not fallback_path.exists():
        if due(fallback_rel, web_min_hours):
            write_text_atomic(fallback_path, pretty_json(make_fallback(live)))
            write_text_atomic(repo_root / news_rel, pretty_json(news))
            result["web"] += [fallback_rel, news_rel]
        else:
            result["skipped"].append(f"{fallback_rel} (changed, waiting for min interval)")

    curated = read_json(data_dir / "curated.json")
    if isinstance(curated, dict) and not validate_curated(curated):
        curated_fb_path = repo_root / curated_fb_rel
        existing_cfb = read_json(curated_fb_path) or {}
        if existing_cfb.get("contentHash") != curated.get("contentHash") or not curated_fb_path.exists():
            if due(curated_fb_rel, web_min_hours):
                write_text_atomic(curated_fb_path, pretty_json(curated))
                result["web"].append(curated_fb_rel)
            else:
                result["skipped"].append(f"{curated_fb_rel} (changed, waiting for min interval)")
    return result


# ------------------------------------------------------------------------------------ reports
def render_report_md(report: dict[str, Any]) -> str:
    lines = [f"## JobDedo data refresh - {report.get('startedAt', '')}", ""]
    if report.get("fatal"):
        return "\n".join(lines + [f"**FATAL:** {report['fatal']}", ""])
    stats = report.get("stats", {})
    lines += [f"- mode: `{report.get('mode')}` - duration {report.get('durationSec', '?')} s - content changed: **{report.get('contentChanged')}**",
              f"- official sources healthy: **{stats.get('sourcesOk')}/{stats.get('sourcesTotal')}** "
              f"(failing {stats.get('sourcesFailing')}, degraded {stats.get('sourcesDegraded')}, pending {stats.get('sourcesPending')})",
              f"- notices published: **{stats.get('noticesTotal')}** (new in 24h: {stats.get('newLast24h')}) - news items: **{stats.get('newsItems')}**"]
    news = report.get("news") or {}
    if news:
        lines.append(f"- news: published {news.get('published')}, newly verified {news.get('new')}, carried {news.get('carried')}, held {news.get('held')}")
    docs = report.get("documents")
    if docs:
        lines.append(f"- documents read: {docs.get('read')} (with dates {docs.get('dated')}, unreadable {docs.get('empty')}, failed {docs.get('failed')}, ambiguous {docs.get('ambiguous')})")
    cur = report.get("curated")
    if cur:
        lines.append(
            f"- curated layer: {cur.get('noticesCount', 0)} notices ({cur.get('officialCount', 0)} from official docs), "
            f"{cur.get('boardCount', 0)} board milestones, {cur.get('unclassifiedCount', 0)} unclassified, {cur.get('archivedCount', 0)} archived"
        )
    if report.get("staleOverrides"):
        lines += ["", "### Stale overrides (not matching any notice)", *[f"- `{k}`" for k in report["staleOverrides"][:20]]]
    if report.get("curatedGateFailures"):
        lines += ["", "### CURATED PUBLISH GATES FAILED - previous curated.json kept", *[f"- {f}" for f in report["curatedGateFailures"][:20]]]
    if report.get("gateFailures"):
        lines += ["", "### PUBLISH GATES FAILED - previous data kept", *[f"- {f}" for f in report["gateFailures"][:20]]]
    if report.get("problems"):
        lines += ["", "### Needs attention", *[f"- {p}" for p in report["problems"]]]
    scanned = report.get("sources") or []
    if scanned:
        lines += ["", "### Sources scanned this run", "", "| source | result | detail | ms |", "|---|---|---|---|"]
        for s in scanned:
            detail = s.get("failureKind") or s.get("reason") or f"{s.get('candidates', 0)} notices"
            lines.append(f"| {s.get('id')} | {s.get('result')} | {str(s.get('error') or detail)[:70]} | {s.get('elapsedMs', '')} |")
    if report.get("newNotices"):
        lines += ["", "### New notices", *[f"- {n['source']}: {n['title']}" for n in report["newNotices"][:15]]]
    return "\n".join(lines) + "\n"
