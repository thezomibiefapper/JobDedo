"""Fast watch lane: conditional listing scans for healthy tier-1 sources, merged & published to Worker."""
from __future__ import annotations

import copy
import datetime as dt
import pathlib
import tempfile
import time
from typing import Any

from .common import iso_z, parse_iso, pretty_json, read_json, to_ist, write_text_atomic
from .fetcher import Fetcher
from .notices import same_site
from .outputs import validate_live
from .publish import _parse_json_bytes, publish_snapshots, save_state
from .runner import GOV_SUFFIXES, INFRA_FAILURES, STATE_KEYS, _web_data_dir
from .scanner import (
    CADENCE_MINUTES,
    RegistryError,
    Source,
    blank_status,
    derive_state,
    load_registry,
    merge_notices,
    retry_minutes,
    scan_many,
)
from .snapshots import build_android_feed, encode_snapshot, recompute_live_stats_and_hash, semantic_etag, validate_android_feed
from .worker import WorkerClient, WorkerError

FAST_HEALTHY_CADENCE_MIN = 15
FAST_TOLERANCE_MIN = 1


def select_fast_due(
    sources: list[Source],
    statuses: dict[str, dict[str, Any]],
    now: dt.datetime,
    *,
    limit: int = 25,
) -> list[Source]:
    """Select enabled tier-1 sources due for fast watching.

    - Healthy/pending: due every 15 minutes (14 min with tolerance), or custom ``fast_cadence_minutes >= 15``.
    - Failing/degraded: uses existing retry ladder (minimum 15 minutes).
    - Paused, disabled, tier != 1, or ``fast_watch: false``: never selected.
    """
    due: list[Source] = []
    for src in sources:
        if src.tier != 1 or not src.enabled:
            continue
        if src.raw.get("fast_watch") is False:
            continue
        st = statuses.get(src.id) or blank_status(src)
        last = parse_iso(st.get("lastAttemptAt"))
        if last is None:
            due.append(src)
            continue

        failures = int(st.get("consecutiveFailures") or 0)
        custom = src.raw.get("fast_cadence_minutes")
        healthy_wait = FAST_HEALTHY_CADENCE_MIN
        if not isinstance(custom, bool) and isinstance(custom, (int, float)) and custom >= FAST_HEALTHY_CADENCE_MIN:
            healthy_wait = int(custom)

        if failures <= 0:
            wait = healthy_wait
        else:
            wait = max(FAST_HEALTHY_CADENCE_MIN, retry_minutes(failures, CADENCE_MINUTES[src.cadence]))

        if (now - last) >= dt.timedelta(minutes=max(1, wait - FAST_TOLERANCE_MIN)):
            due.append(src)

    due.sort(
        key=lambda s: (
            parse_iso((statuses.get(s.id) or {}).get("lastAttemptAt"))
            or dt.datetime.min.replace(tzinfo=dt.timezone.utc),
            s.id,
        )
    )
    return due[: max(1, limit)]


def _default_fast_fetcher(budget_s: float) -> Fetcher:
    return Fetcher(
        timeout=15,
        per_host_gap=2.0,
        retries=1,
        respect_robots=True,
        tls_fallback=lambda host: any(host.endswith(s) for s in GOV_SUFFIXES),
        deadline=time.monotonic() + max(10.0, budget_s),
    )


def _validate_fast_live(live: dict[str, Any], registry_domains: dict[str, set[str]], today: dt.date) -> list[str]:
    problems = validate_live(live)
    if problems:
        return problems
    for n in live.get("notices") or []:
        domains = registry_domains.get(n["sourceId"])
        if domains is None:
            problems.append(f"unknown source for notice {n['id']}: {n['sourceId']}")
            continue
        if not same_site(n["url"], domains):
            problems.append(f"url off-domain: {n['url']}")
        published = n.get("publishedOn")
        if published:
            try:
                if dt.date.fromisoformat(published) > today + dt.timedelta(days=1):
                    problems.append(f"future publishedOn: {n['id']} ({published})")
            except ValueError:
                problems.append(f"invalid publishedOn: {n['id']} ({published})")
    try:
        encode_snapshot(live)
    except ValueError as exc:
        problems.append(str(exc))
    return problems[:40]


def run_fast_watch(
    repo_root: pathlib.Path,
    client: WorkerClient,
    now: dt.datetime,
    *,
    budget_s: float = 240.0,
    fetcher: Fetcher | None = None,
    workers: int = 6,
    state_file: pathlib.Path | None = None,
) -> tuple[int, dict[str, Any]]:
    """Run one fast-watch pass against the Worker live baseline and publish live + android-feed."""
    started = time.monotonic()
    repo_root = pathlib.Path(repo_root)
    report: dict[str, Any] = {
        "startedAt": iso_z(now),
        "mode": "fast",
        "sourcesDue": 0,
        "sourcesScanned": 0,
        "unchanged": 0,
        "newNotices": 0,
        "problems": [],
    }

    web_data_dir = _web_data_dir(repo_root)
    try:
        registry = load_registry(read_json(web_data_dir / "sources.json"))
    except RegistryError as exc:
        report["fatal"] = f"registry invalid: {exc}"
        return 1, report
    by_id = {s.id: s for s in registry}

    try:
        live_reply = client.get_snapshot("live")
        af_reply = client.get_snapshot("android-feed")
    except WorkerError as exc:
        report["fatal"] = f"failed to fetch Worker baseline: {exc}"
        return 1, report

    if live_reply is None:
        report["fatal"] = "Worker live snapshot missing (bootstrap with a manual full Refresh data run first)"
        return 1, report

    baseline_live = _parse_json_bytes(live_reply.body_bytes)
    if baseline_live is None or validate_live(baseline_live):
        report["fatal"] = "Worker live snapshot failed validation"
        return 1, report

    statuses: dict[str, dict[str, Any]] = {}
    prev_rows_by_id: dict[str, dict[str, Any]] = {}
    for row in baseline_live.get("sources") or []:
        if isinstance(row, dict) and isinstance(row.get("id"), str):
            prev_rows_by_id[row["id"]] = row
    for src in registry:
        base = blank_status(src)
        prev = prev_rows_by_id.get(src.id, {})
        base.update({k: prev.get(k) for k in STATE_KEYS if k in prev})
        statuses[src.id] = base

    due = select_fast_due(registry, statuses, now)
    report["sourcesDue"] = len(due)

    live = copy.deepcopy(baseline_live)
    before_ids = {str(n.get("id")) for n in baseline_live.get("notices") or [] if isinstance(n, dict)}

    if due:
        scan_fetcher = fetcher or _default_fast_fetcher(budget_s)
        first_scan = {s.id for s in due if not statuses[s.id].get("lastSuccessAt")}
        outcomes = scan_many(due, scan_fetcher, statuses, now, workers=max(1, min(workers, 6)))
        report["sourcesScanned"] = len(outcomes)
        report["unchanged"] = sum(1 for o in outcomes if o.unchanged)

        infra = [
            o
            for o in outcomes
            if o.notices is None and (o.report.get("failureKind") or o.status.get("lastFailureKind")) in INFRA_FAILURES
        ]
        if outcomes and len(infra) == len(outcomes):
            report["fatal"] = (
                f"all {len(outcomes)} attempted sources failed with infrastructure/network errors; "
                "skipping heartbeat so freshness reflects the incident"
            )
            report["durationSec"] = round(time.monotonic() - started, 1)
            return 1, report

        updated_status_by_id: dict[str, dict[str, Any]] = {}
        for o in outcomes:
            updated_status_by_id[o.source.id] = o.status

        merged_notices = merge_notices(baseline_live.get("notices") or [], outcomes, now, first_scan)
        live["notices"] = merged_notices
        after_ids = {str(n.get("id")) for n in merged_notices if isinstance(n, dict)}
        report["newNotices"] = len(after_ids - before_ids)

        source_rows: list[dict[str, Any]] = []
        seen_source_ids: set[str] = set()
        for prev_row in baseline_live.get("sources") or []:
            if not isinstance(prev_row, dict) or not isinstance(prev_row.get("id"), str):
                continue
            sid = prev_row["id"]
            seen_source_ids.add(sid)
            if sid in updated_status_by_id and sid in by_id:
                src = by_id[sid]
                st = updated_status_by_id[sid]
                row = {
                    "id": src.id,
                    "name": src.name,
                    "tier": src.tier,
                    "parser": src.parser,
                    "cadence": src.cadence,
                    "enabled": src.enabled,
                }
                row.update({k: st.get(k) for k in STATE_KEYS if k != "status"})
                row["status"] = derive_state(src, st)
                source_rows.append(row)
            else:
                source_rows.append(copy.deepcopy(prev_row))

        for src in registry:
            if src.id not in seen_source_ids:
                st = statuses[src.id]
                row = {
                    "id": src.id,
                    "name": src.name,
                    "tier": src.tier,
                    "parser": src.parser,
                    "cadence": src.cadence,
                    "enabled": src.enabled,
                }
                row.update({k: st.get(k) for k in STATE_KEYS if k != "status"})
                row["status"] = derive_state(src, st)
                source_rows.append(row)

        live["sources"] = source_rows
        live["news"] = copy.deepcopy(baseline_live.get("news") or {"items": []})
        recompute_live_stats_and_hash(
            live,
            now,
            prev_hash=baseline_live.get("contentHash"),
            prev_last_change_at=baseline_live.get("lastChangeAt"),
        )
    else:
        live["generatedAt"] = iso_z(now)

    today = to_ist(now).date()
    problems = _validate_fast_live(live, {s.id: s.domains for s in registry}, today)
    if problems:
        report["fatal"] = f"fast-watch live validation failed: {'; '.join(problems[:5])}"
        report["durationSec"] = round(time.monotonic() - started, 1)
        return 1, report

    feed = build_android_feed(live, live["generatedAt"])
    feed_problems = validate_android_feed(feed)
    if feed_problems:
        report["fatal"] = f"fast-watch android-feed validation failed: {'; '.join(feed_problems[:5])}"
        report["durationSec"] = round(time.monotonic() - started, 1)
        return 1, report

    with tempfile.TemporaryDirectory(prefix="jobdedo-fast-") as tmp:
        tmp_dir = pathlib.Path(tmp)
        tmp_state = pathlib.Path(state_file) if state_file is not None else (tmp_dir / "state.json")
        state = {
            "pulledAt": iso_z(now),
            "baselines": {
                "live": {
                    "etag": live_reply.etag or semantic_etag("live", baseline_live),
                    "generatedAt": baseline_live.get("generatedAt"),
                    "contentHash": baseline_live.get("contentHash"),
                    "checkedAt": live_reply.checked_at,
                },
                "android-feed": {
                    "etag": af_reply.etag,
                    "generatedAt": af_reply.generated_at,
                    "contentHash": af_reply.content_hash,
                    "checkedAt": af_reply.checked_at,
                }
                if af_reply is not None
                else None,
            },
        }
        save_state(tmp_state, state)
        write_text_atomic(tmp_dir / "live.json", pretty_json(live))
        write_text_atomic(tmp_dir / "android-feed.json", pretty_json(feed))

        code, pub_report = publish_snapshots(
            client,
            tmp_dir,
            tmp_state,
            mode="fast",
            repo_root=repo_root,
            now=now,
            require_worker=True,
            baseline_live=baseline_live,
        )
        report["publish"] = pub_report
        report["durationSec"] = round(time.monotonic() - started, 1)
        return code, report
