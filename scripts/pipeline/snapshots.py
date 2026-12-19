"""Pure snapshot helpers: semantic ETags, size guards, android-feed build/validation, and union merges."""
from __future__ import annotations

import copy
import datetime as dt
import re
import urllib.parse
from typing import Any

from .common import canonical_json, iso_z, parse_iso, pretty_json, sha256_hex
from .outputs import DOC_CONFIDENCE, DOC_STAGES, NEWS_STATUSES, content_hash as live_content_hash, validate_live
from .scanner import MAX_NOTICES_PER_SOURCE, MAX_NOTICES_TOTAL, NOTICE_TTL_DAYS

SNAPSHOT_FILES: dict[str, str] = {
    "live": "live.json",
    "curated": "curated.json",
    "news": "news-feed.json",
    "android-feed": "android-feed.json",
}
MAX_SNAPSHOT_BYTES = 1_800_000
ANDROID_FEED_SCHEMA_VERSION = 1
MAX_ANDROID_FEED_ITEMS = 600
MAX_ANDROID_NEWS_ITEMS = 80
MAX_URL_LENGTH = 2048
MAX_NOTE_LENGTH = 140
MAX_CHECKED_AT_LENGTH = 60

ANDROID_VERIFICATION_STATUSES = {"OFFICIAL_SOURCE", "DOUBLE_VERIFIED", "TRIPLE_VERIFIED"}
ANDROID_ITEM_TYPES = {"official_notice", "verified_news"}
ANDROID_KINDS = {"job", "exam", "notification", "admit_card", "result", "answer_key", "corrigendum", "other"}
ANDROID_NEWS_KINDS = {"job", "exam", "admit_card", "answer_key", "result", "corrigendum"}
ANDROID_DATE_STAGES = DOC_STAGES | {"application_begin", "notification", "interview"}

_ISO_Z_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$")
_DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
_HASH_RE = re.compile(r"^[0-9a-f]{16,64}$")
_ANDROID_TRACKING_PARAMS = {"fbclid", "gclid", "mc_cid", "mc_eid", "amp", "ref"}
_CONF_RANK = {"official": 3, "reported": 2, "expected": 1}
_ENRICH_KEYS = ("docDates", "docInfo", "docChecked", "docError", "docAttempts", "docVersion", "docAmbiguous")


def _is_valid_day(value: Any) -> bool:
    if not isinstance(value, str) or not _DATE_RE.match(value):
        return False
    try:
        dt.date.fromisoformat(value)
        return True
    except ValueError:
        return False


def _is_valid_iso_z(value: Any) -> bool:
    if not isinstance(value, str) or not _ISO_Z_RE.match(value):
        return False
    parsed = parse_iso(value)
    return parsed is not None and iso_z(parsed) == value


def _is_http_url(value: Any) -> bool:
    if not isinstance(value, str) or not value or len(value) > MAX_URL_LENGTH:
        return False
    try:
        parsed = urllib.parse.urlparse(value)
    except ValueError:
        return False
    return parsed.scheme.lower() in ("http", "https") and bool(parsed.hostname) and not parsed.username and not parsed.password


def canonicalize_url(raw: str) -> str:
    """Canonicalize URL matching Android's ExamNormalizer.canonicalizeUrl semantics."""
    trimmed = (raw or "").strip()
    try:
        parsed = urllib.parse.urlparse(trimmed)
    except ValueError:
        return trimmed
    scheme = parsed.scheme.lower()
    if scheme not in ("http", "https"):
        return trimmed
    if not parsed.hostname:
        return trimmed
    host = parsed.hostname.lower()
    port = parsed.port
    netloc = host if port in (None, 80, 443) else f"{host}:{port}"
    path = parsed.path or ""
    if len(path) > 1 and path.endswith("/"):
        path = path.rstrip("/")
    kept_pairs: list[str] = []
    if parsed.query:
        for pair in parsed.query.split("&"):
            if not pair:
                continue
            key = pair.split("=", 1)[0].lower()
            if not key or key.startswith("utm_") or key in _ANDROID_TRACKING_PARAMS:
                continue
            kept_pairs.append(pair)
    query = "&".join(kept_pairs)
    return urllib.parse.urlunparse((scheme, netloc, path, "", query, ""))


def semantic_view(name: str, doc: dict[str, Any]) -> dict[str, Any]:
    """Return a deep copy of ``doc`` with only the contract-defined volatile fields removed."""
    if name not in SNAPSHOT_FILES:
        raise ValueError(f"Unsupported snapshot name: {name!r}")
    if not isinstance(doc, dict):
        raise ValueError(f"Snapshot {name!r} must be a JSON object")
    view = copy.deepcopy(doc)

    if name == "live":
        for key in ("generatedAt", "lastChangeAt", "checkedAt"):
            view.pop(key, None)
        if isinstance(view.get("notices"), list):
            for n in view["notices"]:
                if isinstance(n, dict):
                    n.pop("lastSeenAt", None)
        if isinstance(view.get("sources"), list):
            for s in view["sources"]:
                if isinstance(s, dict):
                    for key in ("lastAttemptAt", "lastSuccessAt", "lastChangeAt"):
                        s.pop(key, None)
        news = view.get("news")
        if isinstance(news, dict):
            news.pop("lastCheckedIst", None)
            if isinstance(news.get("items"), list):
                for item in news["items"]:
                    if isinstance(item, dict):
                        for key in ("checkedAt", "firstSeenAt", "lastVerifiedAt"):
                            item.pop(key, None)
    elif name == "curated":
        for key in ("generatedAt", "lastChangeAt", "checkedAt"):
            view.pop(key, None)
        notices = view.get("notices")
        if isinstance(notices, dict):
            for n in notices.values():
                if not isinstance(n, dict):
                    continue
                n.pop("last_verified_at", None)
                n.pop("docCheckedAt", None)
                if isinstance(n.get("history"), list):
                    for entry in n["history"]:
                        if isinstance(entry, dict):
                            entry.pop("changedAt", None)
                if isinstance(n.get("revisions"), list):
                    for rev in n["revisions"]:
                        if isinstance(rev, dict):
                            rev.pop("changed_at", None)
                if isinstance(n.get("sources"), list):
                    for src in n["sources"]:
                        if isinstance(src, dict):
                            src.pop("seen_at", None)
    elif name == "news":
        for key in ("generatedAt", "lastChangeAt", "lastCheckedIst"):
            view.pop(key, None)
        if isinstance(view.get("items"), list):
            for item in view["items"]:
                if isinstance(item, dict):
                    for key in ("checkedAt", "firstSeenAt", "lastVerifiedAt"):
                        item.pop(key, None)
    elif name == "android-feed":
        for key in ("generatedAt", "lastChangeAt"):
            view.pop(key, None)
        if isinstance(view.get("items"), list):
            for item in view["items"]:
                if isinstance(item, dict):
                    for key in ("checkedAt", "firstSeenAt", "lastVerifiedAt"):
                        item.pop(key, None)
    return view


def semantic_etag(name: str, doc: dict[str, Any]) -> str:
    """Compute strong SHA-256 semantic ETag quoted per RFC 9110."""
    return '"' + sha256_hex(canonical_json(semantic_view(name, doc))) + '"'


def snapshot_content_hash(name: str, doc: dict[str, Any]) -> str:
    """Return 16..64 lowercase hex content hash for X-JobDedo-Content-Hash."""
    if name == "live":
        return live_content_hash(doc)
    existing = doc.get("contentHash")
    if isinstance(existing, str) and _HASH_RE.match(existing):
        return existing
    view = semantic_view(name, doc)
    view.pop("contentHash", None)
    return sha256_hex(canonical_json(view))[:16]


def encode_snapshot(doc: dict[str, Any]) -> bytes:
    """Encode snapshot with project pretty formatting and enforce the UTF-8 byte cap."""
    encoded = pretty_json(doc).encode("utf-8")
    if len(encoded) > MAX_SNAPSHOT_BYTES:
        raise ValueError(f"Snapshot size {len(encoded)} bytes exceeds limit {MAX_SNAPSHOT_BYTES}")
    return encoded


def build_android_feed(live: dict[str, Any], generated_at: str) -> dict[str, Any]:
    """Build combined android-feed v1 payload: official notices first, then verified news."""
    if not _is_valid_iso_z(generated_at):
        parsed = parse_iso(generated_at)
        generated_at = iso_z(parsed) if parsed else iso_z(dt.datetime.now(dt.timezone.utc))

    items: list[dict[str, Any]] = []
    seen_urls: set[str] = set()

    for n in (live.get("notices") or [])[:MAX_NOTICES_TOTAL]:
        if not isinstance(n, dict):
            continue
        nid = str(n.get("id") or "").strip()
        title = str(n.get("title") or "").strip()
        url = str(n.get("url") or "").strip()
        if not nid or not title or not _is_http_url(url):
            continue
        canon = canonicalize_url(url)
        if canon in seen_urls:
            continue
        seen_urls.add(canon)

        source_name = str(n.get("sourceName") or n.get("sourceId") or "Official Source").strip()
        source_id = str(n.get("sourceId") or "").strip()
        kind = str(n.get("kind") or "other").strip().lower()
        published_on = n.get("publishedOn")
        first_seen = str(n.get("firstSeenAt") or "")
        if _is_valid_day(published_on):
            published_at: str | None = published_on
        elif _is_valid_day(first_seen[:10]):
            published_at = first_seen[:10]
        else:
            published_at = None

        entry: dict[str, Any] = {
            "item_type": "official_notice",
            "id": f"official:{nid}",
            "title": title,
            "official_url": url,
            "category": "Official Notice",
            "kind": kind if kind in ("notification", "admit_card", "result", "answer_key", "corrigendum", "other") else "other",
            "summary": f"Official notice from {source_name}. Verify directly on the official website.",
            "verificationStatus": "OFFICIAL_SOURCE",
        }
        if published_at:
            entry["published_at"] = published_at
        if source_id:
            entry["source_id"] = source_id
        if source_name:
            entry["source_name"] = source_name

        mapped_dates: list[dict[str, str]] = []
        for d in (n.get("docDates") or [])[:12]:
            if not isinstance(d, dict):
                continue
            stage = d.get("stage")
            date_val = d.get("date")
            conf = d.get("confidence")
            if stage not in DOC_STAGES or conf not in DOC_CONFIDENCE or not _is_valid_day(date_val):
                continue
            note = str(d.get("note") or "")[:MAX_NOTE_LENGTH]
            mapped_dates.append({"stage": stage, "date": date_val, "confidence": conf, "note": note})
        if mapped_dates:
            entry["dates"] = mapped_dates

        doc_info = n.get("docInfo") if isinstance(n.get("docInfo"), dict) else {}
        vacancies = doc_info.get("vacancies")
        advt_no = doc_info.get("advtNo")
        if isinstance(vacancies, str) and vacancies.strip():
            entry["vacancies"] = vacancies.strip()
        if isinstance(advt_no, str) and advt_no.strip():
            entry["advt_no"] = advt_no.strip()

        items.append(entry)

    news_raw = live.get("news") if isinstance(live.get("news"), dict) else {}
    news_added = 0
    for item in news_raw.get("items") or []:
        if news_added >= MAX_ANDROID_NEWS_ITEMS or len(items) >= MAX_ANDROID_FEED_ITEMS:
            break
        if not isinstance(item, dict):
            continue
        status = str(item.get("verificationStatus") or "").strip().upper()
        if status not in NEWS_STATUSES:
            continue
        nid = str(item.get("id") or "").strip()
        title = str(item.get("title") or "").strip()
        url = str(item.get("officialUrl") or item.get("official_url") or "").strip()
        if not nid or not title or not _is_http_url(url):
            continue
        canon = canonicalize_url(url)
        if canon in seen_urls:
            continue
        seen_urls.add(canon)

        conducting_body = str(item.get("conductingBody") or "").strip()
        category = str(item.get("category") or "Exam Update").strip()
        summary = str(item.get("summary") or "").strip()
        if not summary:
            summary = f"{conducting_body} · {category} ({status}). Verify directly on the official portal.".strip(" ·")

        entry = {
            "item_type": "verified_news",
            "id": f"news:{nid}",
            "title": title,
            "official_url": url,
            "category": category,
            "summary": summary,
            "verificationStatus": status,
        }
        kind = str(item.get("kind") or "").strip().lower()
        if kind in ANDROID_NEWS_KINDS:
            entry["kind"] = kind
        if conducting_body:
            entry["conductingBody"] = conducting_body
        checked_at = item.get("checkedAt")
        if isinstance(checked_at, str) and checked_at.strip():
            entry["checkedAt"] = checked_at.strip()[:MAX_CHECKED_AT_LENGTH]
        if isinstance(item.get("googleCrossChecked"), bool):
            entry["googleCrossChecked"] = item["googleCrossChecked"]
        if isinstance(item.get("officialPortalLive"), bool):
            entry["officialPortalLive"] = item["officialPortalLive"]

        items.append(entry)
        news_added += 1

    feed: dict[str, Any] = {
        "schemaVersion": ANDROID_FEED_SCHEMA_VERSION,
        "generatedAt": generated_at,
        "contentHash": "",
        "items": items[:MAX_ANDROID_FEED_ITEMS],
    }
    sem = semantic_view("android-feed", feed)
    sem.pop("contentHash", None)
    feed["contentHash"] = sha256_hex(canonical_json(sem))[:16]
    return feed


def validate_android_feed(doc: Any) -> list[str]:
    """Validate an android-feed v1 payload. Returns a list of problems (empty = valid)."""
    problems: list[str] = []
    if not isinstance(doc, dict):
        return ["android-feed is not an object"]
    if doc.get("schemaVersion") != ANDROID_FEED_SCHEMA_VERSION:
        problems.append(f"schemaVersion must be {ANDROID_FEED_SCHEMA_VERSION}")
    if not _is_valid_iso_z(doc.get("generatedAt")):
        problems.append("generatedAt must be an ISO UTC timestamp")
    content_hash = doc.get("contentHash")
    if not isinstance(content_hash, str) or not content_hash.strip():
        problems.append("contentHash missing")
    items = doc.get("items")
    if not isinstance(items, list):
        problems.append("items must be a list")
        return problems
    if len(items) > MAX_ANDROID_FEED_ITEMS:
        problems.append(f"items length {len(items)} exceeds cap {MAX_ANDROID_FEED_ITEMS}")

    for idx, item in enumerate(items):
        where = f"items[{idx}]"
        if not isinstance(item, dict):
            problems.append(f"{where} is not an object")
            continue
        if item.get("item_type") not in ANDROID_ITEM_TYPES:
            problems.append(f"{where}.item_type invalid")
        if not isinstance(item.get("id"), str) or not item["id"].strip():
            problems.append(f"{where}.id missing")
        if not isinstance(item.get("title"), str) or not item["title"].strip():
            problems.append(f"{where}.title missing")
        if not _is_http_url(item.get("official_url")):
            problems.append(f"{where}.official_url must be valid http(s) URL <= {MAX_URL_LENGTH} chars")
        if item.get("verificationStatus") not in ANDROID_VERIFICATION_STATUSES:
            problems.append(f"{where}.verificationStatus invalid")
        if "published_at" in item and item["published_at"] is not None and not _is_valid_day(item["published_at"]):
            problems.append(f"{where}.published_at invalid")
        if "kind" in item and item["kind"] is not None and item["kind"] not in ANDROID_KINDS:
            problems.append(f"{where}.kind invalid")
        if "checkedAt" in item and item["checkedAt"] is not None:
            if not isinstance(item["checkedAt"], str) or len(item["checkedAt"]) > MAX_CHECKED_AT_LENGTH:
                problems.append(f"{where}.checkedAt invalid")
        dates = item.get("dates")
        if dates is not None:
            if not isinstance(dates, list) or len(dates) > 12:
                problems.append(f"{where}.dates must be a list <= 12")
            else:
                for d in dates:
                    if not isinstance(d, dict):
                        problems.append(f"{where}.dates entry must be an object")
                        break
                    if d.get("stage") not in ANDROID_DATE_STAGES:
                        problems.append(f"{where}.dates.stage invalid")
                        break
                    if not _is_valid_day(d.get("date")):
                        problems.append(f"{where}.dates.date invalid")
                        break
                    if d.get("confidence") not in DOC_CONFIDENCE:
                        problems.append(f"{where}.dates.confidence invalid")
                        break
                    note = d.get("note", "")
                    if not isinstance(note, str) or len(note) > MAX_NOTE_LENGTH:
                        problems.append(f"{where}.dates.note invalid")
                        break

    if not problems:
        try:
            encoded = pretty_json(doc).encode("utf-8")
            if len(encoded) > MAX_SNAPSHOT_BYTES:
                problems.append(f"size {len(encoded)} exceeds limit {MAX_SNAPSHOT_BYTES}")
        except (TypeError, ValueError) as exc:
            problems.append(f"encoding failed: {exc}")
    return problems[:40]


def _notice_richness(n: dict[str, Any]) -> tuple[int, int, str, int]:
    has_dates = 1 if n.get("docDates") else 0
    has_info = 1 if n.get("docInfo") else 0
    return (
        int(n.get("docVersion") or 0),
        int(n.get("docAttempts") or 0),
        str(n.get("docChecked") or ""),
        has_dates * 2 + has_info,
    )


def _merge_doc_dates(a_dates: list[dict[str, Any]], b_dates: list[dict[str, Any]], a_newer: bool) -> list[dict[str, Any]]:
    combined: dict[tuple[str, str], tuple[dict[str, Any], bool]] = {}
    for entry in b_dates:
        if not isinstance(entry, dict) or not entry.get("stage") or not entry.get("date"):
            continue
        key = (str(entry["stage"]), str(entry["date"]))
        combined[key] = (copy.deepcopy(entry), False)
    for entry in a_dates:
        if not isinstance(entry, dict) or not entry.get("stage") or not entry.get("date"):
            continue
        key = (str(entry["stage"]), str(entry["date"]))
        if key not in combined:
            combined[key] = (copy.deepcopy(entry), True)
            continue
        prev, _ = combined[key]
        rank_a = _CONF_RANK.get(str(entry.get("confidence") or ""), 0)
        rank_b = _CONF_RANK.get(str(prev.get("confidence") or ""), 0)
        if rank_a > rank_b or (rank_a == rank_b and a_newer):
            combined[key] = (copy.deepcopy(entry), True)
    result = [pair[0] for pair in combined.values()]
    result.sort(key=lambda d: (str(d.get("date") or ""), str(d.get("stage") or "")))
    return result[:12]


def _merge_enrichment_fields(target: dict[str, Any], ours: dict[str, Any], latest: dict[str, Any], *, combine_dates: bool) -> None:
    ours_rank = _notice_richness(ours)
    latest_rank = _notice_richness(latest)
    ours_wins = ours_rank > latest_rank

    ours_dates = ours.get("docDates") if isinstance(ours.get("docDates"), list) else []
    latest_dates = latest.get("docDates") if isinstance(latest.get("docDates"), list) else []
    ours_info = ours.get("docInfo") if isinstance(ours.get("docInfo"), dict) else {}
    latest_info = latest.get("docInfo") if isinstance(latest.get("docInfo"), dict) else {}

    if combine_dates and (ours_dates or latest_dates):
        merged_dates = _merge_doc_dates(ours_dates, latest_dates, a_newer=ours_wins)
        if merged_dates:
            target["docDates"] = merged_dates
    elif ours_dates and not latest_dates:
        target["docDates"] = copy.deepcopy(ours_dates)
    elif latest_dates and not ours_dates:
        target["docDates"] = copy.deepcopy(latest_dates)
    elif ours_dates and latest_dates:
        target["docDates"] = copy.deepcopy(ours_dates if ours_wins else latest_dates)

    if ours_info and not latest_info:
        target["docInfo"] = copy.deepcopy(ours_info)
    elif latest_info and not ours_info:
        target["docInfo"] = copy.deepcopy(latest_info)
    elif ours_info and latest_info:
        merged_info = copy.deepcopy(latest_info)
        if ours_wins:
            merged_info.update(copy.deepcopy(ours_info))
        else:
            for k, v in ours_info.items():
                if k not in merged_info or not merged_info[k]:
                    merged_info[k] = copy.deepcopy(v)
        target["docInfo"] = merged_info

    max_attempts = max(int(ours.get("docAttempts") or 0), int(latest.get("docAttempts") or 0))
    if max_attempts or "docAttempts" in ours or "docAttempts" in latest:
        target["docAttempts"] = max_attempts

    primary = ours if ours_wins else latest
    for key in ("docChecked", "docVersion", "docAmbiguous", "docError"):
        if key in primary and primary[key] is not None:
            target[key] = copy.deepcopy(primary[key])
        elif key == "docError" and target.get("docDates"):
            target.pop("docError", None)


def _merge_two_notices(latest: dict[str, Any], ours: dict[str, Any], *, mode: str) -> dict[str, Any]:
    merged = copy.deepcopy(latest)

    # Preserve earliest valid firstSeenAt and latest valid lastSeenAt
    l_first = parse_iso(latest.get("firstSeenAt"))
    o_first = parse_iso(ours.get("firstSeenAt"))
    if l_first and o_first:
        merged["firstSeenAt"] = latest["firstSeenAt"] if l_first <= o_first else ours["firstSeenAt"]
    elif o_first and not l_first:
        merged["firstSeenAt"] = ours["firstSeenAt"]

    l_last = parse_iso(latest.get("lastSeenAt"))
    o_last = parse_iso(ours.get("lastSeenAt"))
    if l_last and o_last:
        merged["lastSeenAt"] = latest["lastSeenAt"] if l_last >= o_last else ours["lastSeenAt"]
    elif o_last and not l_last:
        merged["lastSeenAt"] = ours["lastSeenAt"]

    if "backfill" in latest or "backfill" in ours:
        merged["backfill"] = bool(latest.get("backfill")) if "backfill" in latest else bool(ours.get("backfill"))

    # Fill empty scalar fields from ours (latest scalar values win)
    for key, val in ours.items():
        if key in _ENRICH_KEYS or key in ("firstSeenAt", "lastSeenAt", "backfill"):
            continue
        if key not in merged or merged[key] in (None, ""):
            merged[key] = copy.deepcopy(val)

    _merge_enrichment_fields(merged, ours, latest, combine_dates=(mode == "enrich"))
    return merged


def _source_health_rank(status: str | None) -> int:
    return {"ok": 4, "pending": 3, "failing": 2, "degraded": 1, "paused": 0, "discovery": 0}.get(str(status or ""), 0)


def _merge_sources(latest_rows: list[dict[str, Any]], ours_rows: list[dict[str, Any]]) -> list[dict[str, Any]]:
    by_id: dict[str, dict[str, Any]] = {}
    order: list[str] = []
    for row in latest_rows:
        if isinstance(row, dict) and isinstance(row.get("id"), str):
            sid = row["id"]
            by_id[sid] = copy.deepcopy(row)
            order.append(sid)

    for row in ours_rows:
        if not isinstance(row, dict) or not isinstance(row.get("id"), str):
            continue
        sid = row["id"]
        if sid not in by_id:
            by_id[sid] = copy.deepcopy(row)
            order.append(sid)
            continue
        cur = by_id[sid]
        cur_attempt = parse_iso(cur.get("lastAttemptAt"))
        our_attempt = parse_iso(row.get("lastAttemptAt"))

        take_ours = False
        if our_attempt and not cur_attempt:
            take_ours = True
        elif our_attempt and cur_attempt:
            if our_attempt > cur_attempt:
                take_ours = True
            elif our_attempt == cur_attempt and _source_health_rank(row.get("status")) > _source_health_rank(cur.get("status")):
                take_ours = True

        if take_ours:
            winner = copy.deepcopy(row)
            loser = cur
        else:
            winner = copy.deepcopy(cur)
            loser = row

        # Preserve validators/contentHash/history from the newer successful scan
        win_ok = parse_iso(winner.get("lastSuccessAt"))
        lose_ok = parse_iso(loser.get("lastSuccessAt"))
        if lose_ok and (not win_ok or lose_ok > win_ok):
            for key in ("etag", "lastModified", "contentHash", "itemsHistory", "lastSuccessAt", "lastChangeAt"):
                if loser.get(key) not in (None, []):
                    winner[key] = copy.deepcopy(loser[key])
        else:
            for key in ("etag", "lastModified", "contentHash"):
                if winner.get(key) is None and loser.get(key) is not None:
                    winner[key] = copy.deepcopy(loser[key])

        by_id[sid] = winner

    return [by_id[sid] for sid in order]


def _merge_news(latest_news: dict[str, Any] | None, ours_news: dict[str, Any] | None, *, mode: str) -> dict[str, Any]:
    l_news = copy.deepcopy(latest_news) if isinstance(latest_news, dict) else {"items": []}
    o_news = copy.deepcopy(ours_news) if isinstance(ours_news, dict) else {"items": []}
    if mode in ("fast", "enrich"):
        return l_news if l_news.get("items") or not o_news.get("items") else o_news

    l_gen = parse_iso(l_news.get("generatedAt"))
    o_gen = parse_iso(o_news.get("generatedAt"))
    if o_gen and (not l_gen or o_gen > l_gen):
        return o_news
    if l_gen and o_gen and o_gen == l_gen:
        l_checked = str(l_news.get("lastCheckedIst") or "")
        o_checked = str(o_news.get("lastCheckedIst") or "")
        if o_checked > l_checked:
            return o_news
    return l_news


def recompute_live_stats_and_hash(
    live: dict[str, Any],
    now: dt.datetime,
    *,
    prev_hash: str | None = None,
    prev_last_change_at: str | None = None,
) -> dict[str, Any]:
    """Recompute stats, contentHash, lastChangeAt, and generatedAt for a live snapshot."""
    source_rows = [r for r in (live.get("sources") or []) if isinstance(r, dict)]
    tier1 = [r for r in source_rows if r.get("tier") == 1 and r.get("enabled")]
    notices = [n for n in (live.get("notices") or []) if isinstance(n, dict)]
    news = live.get("news") if isinstance(live.get("news"), dict) else {"items": []}
    day_ago = now - dt.timedelta(hours=24)

    live["stats"] = {
        "sourcesTotal": len(tier1),
        "sourcesOk": sum(1 for r in tier1 if r.get("status") == "ok"),
        "sourcesFailing": sum(1 for r in tier1 if r.get("status") == "failing"),
        "sourcesDegraded": sum(1 for r in tier1 if r.get("status") == "degraded"),
        "sourcesPending": sum(1 for r in tier1 if r.get("status") == "pending"),
        "noticesTotal": len(notices),
        "newLast24h": sum(
            1
            for n in notices
            if not n.get("backfill") and (parse_iso(n.get("firstSeenAt")) or now) >= day_ago
        ),
        "newsItems": len(news.get("items") or []),
    }
    stamp = iso_z(now)
    live["generatedAt"] = stamp
    new_hash = live_content_hash(live)
    live["contentHash"] = new_hash
    if prev_hash and prev_hash == new_hash and prev_last_change_at:
        live["lastChangeAt"] = prev_last_change_at
    else:
        live["lastChangeAt"] = stamp
    return live


def _sort_ttl_and_cap_notices(notices: list[dict[str, Any]], now: dt.datetime) -> list[dict[str, Any]]:
    cutoff = now - dt.timedelta(days=NOTICE_TTL_DAYS)
    kept = [n for n in notices if (parse_iso(n.get("lastSeenAt")) or now) >= cutoff]

    def order_key(n: dict[str, Any]) -> tuple[str, str, str]:
        return (
            str(n.get("publishedOn") or str(n.get("firstSeenAt") or "")[:10]),
            str(n.get("firstSeenAt") or ""),
            str(n.get("id") or ""),
        )

    kept.sort(key=order_key, reverse=True)
    per_source: dict[str, int] = {}
    capped: list[dict[str, Any]] = []
    for n in kept:
        sid = str(n.get("sourceId") or "")
        count = per_source.get(sid, 0)
        if count >= MAX_NOTICES_PER_SOURCE:
            continue
        per_source[sid] = count + 1
        capped.append(n)
    return capped[:MAX_NOTICES_TOTAL]


def merge_enrichment_into_live(
    latest_live: dict[str, Any],
    enriched_live: dict[str, Any],
    now: dt.datetime,
) -> dict[str, Any]:
    """Merge only doc* enrichment fields from ``enriched_live`` into ``latest_live``.

    Never alters notice membership, source statuses, or news.
    """
    merged = copy.deepcopy(latest_live)
    our_by_id = {
        str(n["id"]): n
        for n in (enriched_live.get("notices") or [])
        if isinstance(n, dict) and n.get("id")
    }
    for notice in merged.get("notices") or []:
        if not isinstance(notice, dict):
            continue
        nid = str(notice.get("id") or "")
        if nid not in our_by_id:
            continue
        ours = our_by_id[nid]
        _merge_enrichment_fields(notice, ours, notice, combine_dates=True)
    merged["generatedAt"] = iso_z(now)
    problems = validate_live(merged)
    if problems:
        raise ValueError(f"Merged enriched live failed validation: {'; '.join(problems[:5])}")
    encode_snapshot(merged)
    return merged


def merge_live(
    base: dict[str, Any] | None,
    ours: dict[str, Any],
    latest: dict[str, Any],
    now: dt.datetime,
    *,
    mode: str = "full",
) -> dict[str, Any]:
    """Union-safe optimistic-lock conflict merge for ``live.json``."""
    _ = base  # reserved for future 3-way conflict diagnostics
    if mode == "enrich":
        return merge_enrichment_into_live(latest, ours, now)

    merged = copy.deepcopy(latest)
    by_id: dict[str, dict[str, Any]] = {}
    by_source_url: dict[tuple[str, str], str] = {}

    for n in latest.get("notices") or []:
        if not isinstance(n, dict) or not n.get("id"):
            continue
        nid = str(n["id"])
        rec = copy.deepcopy(n)
        by_id[nid] = rec
        if rec.get("sourceId") and rec.get("url"):
            by_source_url[(str(rec["sourceId"]), canonicalize_url(str(rec["url"])))] = nid

    for n in ours.get("notices") or []:
        if not isinstance(n, dict) or not n.get("id"):
            continue
        nid = str(n["id"])
        sec_key = (str(n.get("sourceId") or ""), canonicalize_url(str(n.get("url") or "")))
        if nid in by_id:
            by_id[nid] = _merge_two_notices(by_id[nid], n, mode=mode)
        elif sec_key[0] and sec_key[1] and sec_key in by_source_url:
            existing_id = by_source_url[sec_key]
            existing = by_id[existing_id]
            combined = _merge_two_notices(existing, n, mode=mode)
            by_id[existing_id] = combined
        else:
            rec = copy.deepcopy(n)
            by_id[nid] = rec
            if sec_key[0] and sec_key[1]:
                by_source_url[sec_key] = nid

    merged["notices"] = _sort_ttl_and_cap_notices(list(by_id.values()), now)
    merged["sources"] = _merge_sources(latest.get("sources") or [], ours.get("sources") or [])
    merged["news"] = _merge_news(latest.get("news"), ours.get("news"), mode=mode)

    recompute_live_stats_and_hash(
        merged,
        now,
        prev_hash=latest.get("contentHash"),
        prev_last_change_at=latest.get("lastChangeAt"),
    )
    problems = validate_live(merged)
    if problems:
        raise ValueError(f"Merged live failed validation: {'; '.join(problems[:5])}")
    encode_snapshot(merged)
    return merged
