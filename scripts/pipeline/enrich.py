"""Document pass: read each new notice's OWN pdf/page so its dates come from the document, not from a headline.

Safety rules (each covered by tests/test_enrich.py):

* only official-source notices that have their own link and were fetched over verified TLS are read
* at most ``limit`` documents per run, newest first, each tried at most MAX_ATTEMPTS times
* PDF parsing runs in a resource-limited subprocess (see detail.py); failures never break the run
* dates need an explicit cue ("last date to apply", "examination will be held on" ...); fee deadlines,
  age cut-offs and conflicting dates are dropped, never guessed
* a notice is only ever *annotated* here; its identity, title and link are never changed
"""
from __future__ import annotations

import datetime as dt
from typing import Any

from .common import iso_z, to_ist
from .detail import analyze, body_text
from .fetcher import Fetcher
from .notices import same_site
from .scanner import Source

MAX_ATTEMPTS = 3
DOC_VERSION = 2  # bump when extraction rules change; legacy dated notices are re-read under the new rules
DOC_KINDS = {"notification", "corrigendum", "other"}
DOC_MAX_BYTES = 8_000_000
DOC_TIMEOUT = 25.0
NOTE_MAX = 140
MAX_DOC_DATES = 6
ACCEPT = "application/pdf,text/html,application/xhtml+xml;q=0.9,*/*;q=0.5"


def pending_documents(notices: list[dict[str, Any]]) -> list[dict[str, Any]]:
    out = []
    for n in notices:
        if n.get("docChecked") or int(n.get("docAttempts") or 0) >= MAX_ATTEMPTS:
            continue
        if n.get("kind") not in DOC_KINDS or n.get("linkKind") != "notice" or n.get("integrity") != "verified-tls":
            continue
        out.append(n)
    # newest first; first-ever (backfill) listings are the lowest priority
    out.sort(key=lambda n: n.get("firstSeenAt") or "", reverse=True)
    out.sort(key=lambda n: bool(n.get("backfill")))
    return out


def enrich_notices(notices: list[dict[str, Any]], sources: dict[str, Source], fetcher: Fetcher, now: dt.datetime, *,
                   limit: int = 12) -> dict[str, int]:
    """Annotate up to ``limit`` notices in place. Returns counters for the run report."""
    stats = {"read": 0, "dated": 0, "failed": 0, "empty": 0, "ambiguous": 0}
    today = to_ist(now).date()
    # Dates extracted before DOC_VERSION may come from old, looser rules (e.g. listing pages). Drop them now and
    # let the pending pass re-read the document; until then the notice simply carries no dates (never wrong ones).
    for notice in notices:
        if notice.get("docDates") and notice.get("docVersion") != DOC_VERSION:
            for key in ("docDates", "docAmbiguous", "docChecked", "docError", "docInfo"):
                notice.pop(key, None)
            notice["docAttempts"] = 0
    for notice in pending_documents(notices)[: max(0, limit)]:
        src = sources.get(notice.get("sourceId", ""))
        if src is None:
            continue
        res = fetcher.fetch(notice["url"], extra_allowed_hosts=src.hosts, keep_bytes=True, max_bytes=DOC_MAX_BYTES,
                            timeout=DOC_TIMEOUT, accept=ACCEPT)
        if res.failure_kind == "deadline":
            break  # out of time: leave the rest for the next run without burning attempts
        notice["docAttempts"] = int(notice.get("docAttempts") or 0) + 1
        if not res.ok:
            stats["failed"] += 1
            notice["docError"] = (res.failure_kind or "network")[:40]
            if notice["docAttempts"] >= MAX_ATTEMPTS:
                notice["docChecked"] = iso_z(now)  # give up for good
                notice["docVersion"] = DOC_VERSION
            continue
        try:
            text, kind = body_text(res)
            info = analyze(text, kind, tier=src.tier, strict_tls=not res.tls_relaxed,
                           official_domain=same_site(res.url, src.domains), today=today)
        except Exception as exc:  # one hostile or odd document must never stall the rest of the batch
            stats["failed"] += 1
            notice["docError"] = f"unreadable: {type(exc).__name__}"[:40]
            if notice["docAttempts"] >= MAX_ATTEMPTS:
                notice["docChecked"] = iso_z(now)
                notice["docVersion"] = DOC_VERSION
            continue
        notice["docChecked"] = iso_z(now)
        notice["docVersion"] = DOC_VERSION
        notice.pop("docError", None)
        stats["read"] += 1
        if not info.ok:
            notice["docError"] = "no readable text"
            stats["empty"] += 1
            continue
        notice["docDates"] = [
            {"stage": d.stage, "date": d.date, "confidence": d.confidence, "note": d.note[:NOTE_MAX]}
            for d in info.dates[:MAX_DOC_DATES]
        ]
        facts = {k: v for k, v in (("vacancies", info.vacancies), ("advtNo", info.advt_no)) if v}
        if info.change_cue:
            facts["revision"] = True
        if facts:
            notice["docInfo"] = facts
        if info.ambiguous:
            stats["ambiguous"] += 1
            notice["docAmbiguous"] = len(info.ambiguous)
        if info.dates:
            stats["dated"] += 1
    return stats
