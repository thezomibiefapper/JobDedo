"""Registry-driven scanning of official sources and merging results into the live store.

Safety rules implemented here (all tested in tests/test_scanner.py):

* a failed / suspicious scan NEVER removes or edits previously published notices
* a source that suddenly returns far fewer items (site redesign) is treated as a failure
* sources are retried with back-off, never hammered
* only tier-1 (official) sources can create notices; tier>=2 are "discovery" signals handled elsewhere
* a notice from a page fetched over relaxed TLS is labelled so the UI can say so
"""
from __future__ import annotations

import concurrent.futures
import dataclasses
import datetime as dt
import re
import statistics
import urllib.parse
from typing import Any

from .common import iso_z, parse_iso, sha256_hex, to_ist
from .dates import extract_dates, in_window
from .fetcher import Fetcher, FetchResult, registrable_domain
from .notices import classify_kind, is_candidate_title, notice_id, same_site
from .parsers import RawItem, parse_for

CADENCE_MINUTES = {"30m": 30, "1h": 60, "6h": 360, "24h": 1440}
PARSERS = {"rss", "html-list", "ssc-api", "json-api"}
_ID_RE = re.compile(r"^[a-z0-9][a-z0-9\-]{1,40}$")
TOLERANCE_MIN = 5
MAX_NOTICES_PER_SOURCE = 60
MAX_NOTICES_TOTAL = 500
NOTICE_TTL_DAYS = 30
MAX_CANDIDATES_PER_SCAN = 40
_GOV_SUFFIXES = (".gov.in", ".nic.in", ".ac.in", ".res.in", ".org.in", ".edu.in")


class RegistryError(ValueError):
    pass


@dataclasses.dataclass(frozen=True)
class Source:
    id: str
    name: str
    url: str
    homepage: str
    tier: int
    parser: str
    cadence: str
    enabled: bool
    raw: dict

    @property
    def domains(self) -> set[str]:
        out = set()
        for link in (self.url, self.homepage):
            host = (urllib.parse.urlparse(link).hostname or "").lower()
            if host:
                out.add(registrable_domain(host))
        return out

    @property
    def hosts(self) -> set[str]:
        return {h for h in ((urllib.parse.urlparse(u).hostname or "").lower() for u in (self.url, self.homepage)) if h}


def load_registry(rows: Any) -> list[Source]:
    """Validate the registry strictly: a typo here should fail CI, not silently skip a source."""
    if not isinstance(rows, list) or not rows:
        raise RegistryError("registry must be a non-empty list")
    seen: set[str] = set()
    out: list[Source] = []
    for index, row in enumerate(rows):
        if not isinstance(row, dict):
            raise RegistryError(f"entry {index} is not an object")
        sid = str(row.get("id", ""))
        if not _ID_RE.match(sid):
            raise RegistryError(f"entry {index}: bad id {sid!r}")
        if sid in seen:
            raise RegistryError(f"duplicate source id {sid!r}")
        seen.add(sid)
        url = str(row.get("url", ""))
        if urllib.parse.urlparse(url).scheme != "https" or not urllib.parse.urlparse(url).hostname:
            raise RegistryError(f"{sid}: url must be https, got {url!r}")
        parser = str(row.get("parser", ""))
        if parser not in PARSERS:
            raise RegistryError(f"{sid}: unknown parser {parser!r}")
        cadence = str(row.get("cadence", ""))
        if cadence not in CADENCE_MINUTES:
            raise RegistryError(f"{sid}: unknown cadence {cadence!r}")
        try:
            tier = int(row.get("tier"))
        except (TypeError, ValueError):
            raise RegistryError(f"{sid}: tier must be an integer") from None
        out.append(Source(
            id=sid, name=str(row.get("name") or sid), url=url, homepage=str(row.get("homepage") or url),
            tier=tier, parser=parser, cadence=cadence, enabled=bool(row.get("enabled")), raw=row,
        ))
    return out


# --------------------------------------------------------------------------- status
def blank_status(src: Source) -> dict:
    return {
        "id": src.id, "status": "pending", "lastAttemptAt": None, "lastSuccessAt": None, "lastChangeAt": None,
        "consecutiveFailures": 0, "lastFailureKind": None, "lastError": None, "itemsSeen": 0,
        "itemsHistory": [], "etag": None, "lastModified": None, "contentHash": None, "tlsRelaxed": False,
    }


def derive_state(src: Source, status: dict) -> str:
    if src.tier != 1:
        return "discovery"
    if not src.enabled:
        return "paused"
    failures = int(status.get("consecutiveFailures") or 0)
    if failures >= 3:
        return "degraded"
    if failures >= 1:
        return "failing"
    return "ok" if status.get("lastSuccessAt") else "pending"


def retry_minutes(failures: int, cadence_min: int) -> int:
    if failures <= 0:
        return cadence_min
    ladder = 55 if failures <= 2 else 175 if failures <= 5 else 355
    return min(cadence_min, ladder)


def is_due(src: Source, status: dict, now: dt.datetime, force: bool = False) -> bool:
    if src.tier != 1 or not src.enabled:
        return False
    if force:
        return True
    last = parse_iso(status.get("lastAttemptAt"))
    if last is None:
        return True
    wait = retry_minutes(int(status.get("consecutiveFailures") or 0), CADENCE_MINUTES[src.cadence])
    return (now - last) >= dt.timedelta(minutes=max(1, wait - TOLERANCE_MIN))


def select_due(sources: list[Source], statuses: dict[str, dict], now: dt.datetime, *, force: bool = False,
               only: set[str] | None = None, limit: int = 25) -> list[Source]:
    due = [s for s in sources if (only is None or s.id in only) and is_due(s, statuses.get(s.id, blank_status(s)), now, force or bool(only))]
    due.sort(key=lambda s: (parse_iso(statuses.get(s.id, {}).get("lastAttemptAt")) or dt.datetime.min.replace(tzinfo=dt.timezone.utc), s.id))
    return due[:limit] if not only else due


# ------------------------------------------------------------------------- scanning
@dataclasses.dataclass
class ScanOutcome:
    source: Source
    status: dict
    notices: list[dict] | None  # None => scan failed: do not touch previously published notices
    report: dict
    unchanged: bool = False  # True => healthy and identical to last time: refresh "last seen" only


def _accept_for(parser: str) -> str:
    return {
        "rss": "application/rss+xml,application/atom+xml,application/xml,text/xml;q=0.9,*/*;q=0.5",
        "ssc-api": "application/json,text/plain;q=0.8,*/*;q=0.5",
        "json-api": "application/json,text/plain;q=0.8,*/*;q=0.5",
    }.get(parser, "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")


def _fail(src: Source, status: dict, now: dt.datetime, kind: str, error: str, report: dict) -> ScanOutcome:
    status = dict(status)
    status["lastAttemptAt"] = iso_z(now)
    status["consecutiveFailures"] = int(status.get("consecutiveFailures") or 0) + 1
    status["lastFailureKind"] = kind
    status["lastError"] = (error or kind)[:160]
    status["status"] = derive_state(src, status)
    report.update(result="failed", failureKind=kind, error=status["lastError"])
    return ScanOutcome(src, status, None, report)


def scan_source(src: Source, fetcher: Fetcher, prev: dict | None, now: dt.datetime) -> ScanOutcome:
    prev = dict(prev or blank_status(src))
    report: dict[str, Any] = {"id": src.id, "url": src.url, "parser": src.parser}
    today = to_ist(now).date()

    res: FetchResult = fetcher.fetch(
        src.url,
        extra_allowed_hosts=src.hosts,
        etag=prev.get("etag") if prev.get("lastSuccessAt") else None,
        last_modified=prev.get("lastModified") if prev.get("lastSuccessAt") else None,
        accept=_accept_for(src.parser),
    )
    report.update(httpStatus=res.status, elapsedMs=res.elapsed_ms, bytes=res.bytes_read, tlsRelaxed=res.tls_relaxed)
    if not res.ok:
        if res.failure_kind == "deadline":
            report.update(result="deferred", failureKind="deadline", error=(res.error or "run time budget exhausted")[:160])
            return ScanOutcome(src, prev, None, report)
        return _fail(src, prev, now, res.failure_kind or "network", res.error, report)

    status = dict(prev)
    status.update(lastAttemptAt=iso_z(now), lastSuccessAt=iso_z(now), consecutiveFailures=0, lastFailureKind=None,
                  lastError=None, tlsRelaxed=bool(res.tls_relaxed))
    if res.etag:
        status["etag"] = res.etag
    if res.last_modified:
        status["lastModified"] = res.last_modified

    if res.not_modified:
        status["status"] = derive_state(src, status)
        report.update(result="unchanged", reason="304 Not Modified")
        return ScanOutcome(src, status, [], report, unchanged=True)

    content_hash = sha256_hex(res.text)
    if prev.get("lastSuccessAt") and content_hash == prev.get("contentHash"):
        status["status"] = derive_state(src, status)
        report.update(result="unchanged", reason="identical content")
        return ScanOutcome(src, status, [], report, unchanged=True)

    items = parse_for(src.parser, res.text, res.url, src.url)
    allowed = src.domains
    candidates: list[RawItem] = []
    for item in items:
        if not is_candidate_title(item.title, today):
            continue
        if not same_site(item.url, allowed):
            continue
        candidates.append(item)
        if len(candidates) >= MAX_CANDIDATES_PER_SCAN:
            break

    history = [int(n) for n in (prev.get("itemsHistory") or [])][-3:]
    median = statistics.median(history) if history else 0
    if not items:
        return _fail(src, prev, now, "parse_error", "page had no links/entries we could read", report)
    if median >= 3 and len(candidates) == 0:
        return _fail(src, prev, now, "parse_zero", f"0 notices found, usually {int(median)} (page layout may have changed)", report)
    if median >= 5 and len(candidates) < 0.2 * median:
        return _fail(src, prev, now, "parse_collapse", f"{len(candidates)} notices found, usually {int(median)}", report)

    status.update(contentHash=content_hash, itemsSeen=len(candidates), itemsHistory=(history + [len(candidates)])[-3:],
                  lastChangeAt=iso_z(now))
    status["status"] = derive_state(src, status)
    notices = [_to_notice(src, item, now, today, res.tls_relaxed) for item in candidates]
    report.update(result="ok", itemsParsed=len(items), candidates=len(candidates))
    return ScanOutcome(src, status, notices, report)


_EXPIRY_DATE_CTX_RE = re.compile(
    r"(?:visible\s+up\s*to|valid\s+up\s*to|up\s*to|expires?(?:\s+on)?|last\s+date(?:\s+to\s+apply)?|closing(?:\s+date)?|deadline|available\s+till)\s*[:\-]?\s*$",
    re.I,
)


def _to_notice(src: Source, item: RawItem, now: dt.datetime, today: dt.date, tls_relaxed: bool) -> dict:
    title_dates = [d for d in extract_dates(item.title) if in_window(d, today)][:3]
    published_on = None
    if item.published:
        published_on = to_ist(item.published).date()
    else:
        title_starts = {d.start for d in title_dates}
        for found in extract_dates(item.context):
            if _EXPIRY_DATE_CTX_RE.search(item.context[:found.position]):
                continue
            if found.start and found.precision == "day" and found.start not in title_starts and in_window(found, today) \
                    and found.start <= today:
                published_on = found.start
                break
    if published_on and published_on > today:
        published_on = None
    return {
        "id": notice_id(src.id, item.url, item.title, item.link_kind),
        "sourceId": src.id,
        "sourceName": src.name,
        "title": item.title,
        "url": item.url,
        "linkKind": item.link_kind,
        "kind": classify_kind(item.title),
        "publishedOn": published_on.isoformat() if published_on else None,
        "dates": [
            {"start": d.start.isoformat() if d.start else None, "end": d.end.isoformat() if d.end else None,
             "month": f"{d.month[0]:04d}-{d.month[1]:02d}" if d.month else None, "precision": d.precision, "tentative": d.tentative}
            for d in title_dates
        ],
        "integrity": "relaxed-tls" if tls_relaxed else "verified-tls",
    }


def scan_many(sources: list[Source], fetcher: Fetcher, statuses: dict[str, dict], now: dt.datetime, *, workers: int = 4) -> list[ScanOutcome]:
    outcomes: list[ScanOutcome] = []
    if not sources:
        return outcomes

    def run(src: Source) -> ScanOutcome:
        try:
            return scan_source(src, fetcher, statuses.get(src.id), now)
        except Exception as exc:  # a bug in one source must never take down the run
            return _fail(src, statuses.get(src.id) or blank_status(src), now, "internal", f"{type(exc).__name__}: {exc}", {"id": src.id, "url": src.url, "parser": src.parser})

    with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, workers)) as pool:
        for outcome in pool.map(run, sources):
            outcomes.append(outcome)
    return outcomes


# --------------------------------------------------------------------------- merging
def merge_notices(previous: list[dict], outcomes: list[ScanOutcome], now: dt.datetime, first_scan_sources: set[str] | None = None) -> list[dict]:
    """Merge scan results into the stored list. Failed scans (notices is None) change nothing."""
    first_scan_sources = first_scan_sources or set()
    store: dict[str, dict] = {n["id"]: dict(n) for n in previous if isinstance(n, dict) and n.get("id")}
    stamp = iso_z(now)
    for outcome in outcomes:
        if outcome.notices is None:
            continue
        if outcome.unchanged:
            for record in store.values():
                if record.get("sourceId") == outcome.source.id:
                    record["lastSeenAt"] = stamp
            continue
        for fresh in outcome.notices:
            existing = store.get(fresh["id"])
            if existing:
                existing.update({k: v for k, v in fresh.items() if k not in ("firstSeenAt", "backfill")})
                existing["lastSeenAt"] = stamp
            else:
                record = dict(fresh)
                record["firstSeenAt"] = stamp
                record["lastSeenAt"] = stamp
                record["backfill"] = outcome.source.id in first_scan_sources
                store[record["id"]] = record
    cutoff = now - dt.timedelta(days=NOTICE_TTL_DAYS)
    kept = [n for n in store.values() if (parse_iso(n.get("lastSeenAt")) or now) >= cutoff]

    def order(n: dict):
        return (n.get("publishedOn") or (n.get("firstSeenAt") or "")[:10], n.get("firstSeenAt") or "", n["id"])

    kept.sort(key=order, reverse=True)
    per_source: dict[str, int] = {}
    capped: list[dict] = []
    for n in kept:
        count = per_source.get(n["sourceId"], 0)
        if count >= MAX_NOTICES_PER_SOURCE:
            continue
        per_source[n["sourceId"]] = count + 1
        capped.append(n)
    return capped[:MAX_NOTICES_TOTAL]
