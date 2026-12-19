"""Validation, content hashing and file rendering for the published data set.

The published files (in the ``data`` branch, served by GitHub Pages):

* ``live.json``      - everything the website needs: news, latest official notices, source health
* ``news-feed.json`` - the news payload alone (the schema the Android app already reads)
* ``status.json``    - tiny health summary
* ``feed.xml``       - Atom feed (subscribe in any feed reader; no account, no database)
* ``index.html``     - human-readable landing page
"""
from __future__ import annotations

import datetime as dt
import html
import re
import xml.sax.saxutils as xml_escape
from typing import Any

from .common import canonical_json, parse_iso, sha256_hex
from .notices import KINDS

SCHEMA_VERSION = 1
MAX_LIVE_BYTES = 1_500_000
MAX_CURATED_BYTES = 1_800_000
SOURCE_STATES = {"ok", "failing", "degraded", "pending", "discovery", "paused"}
NEWS_STATUSES = {"TRIPLE_VERIFIED", "DOUBLE_VERIFIED"}
_DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
_ISO_Z_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$")
PAGES_URL_DEFAULT = "https://thezomibiefapper.github.io/JobDedo/"

DOC_STAGES = {"application_start", "application_end", "exam", "admit_card", "result", "answer_key"}
DOC_CONFIDENCE = {"official", "reported", "expected"}
_NOTICE_STR_FIELDS = ("id", "sourceId", "sourceName", "title", "url", "kind", "firstSeenAt", "lastSeenAt", "integrity", "linkKind")


def content_hash(live: dict[str, Any]) -> str:
    """Hash of what users can see. Timestamps that change every run are deliberately excluded."""
    notices = [(n.get("id"), n.get("title"), n.get("url"), n.get("kind"), n.get("publishedOn")) for n in live.get("notices", [])]
    sources = [(s.get("id"), s.get("status")) for s in live.get("sources", [])]
    news = (live.get("news") or {}).get("contentHash")
    return sha256_hex(canonical_json({"n": notices, "s": sources, "news": news}))[:16]


def validate_live(live: Any) -> list[str]:
    """Structural validation. Returns a list of problems (empty list = valid)."""
    problems: list[str] = []
    if not isinstance(live, dict):
        return ["live is not an object"]
    if live.get("schemaVersion") != SCHEMA_VERSION:
        problems.append(f"schemaVersion must be {SCHEMA_VERSION}")
    for key in ("generatedAt", "lastChangeAt"):
        if not isinstance(live.get(key), str) or not _ISO_Z_RE.match(live[key]):
            problems.append(f"{key} must be an ISO UTC timestamp")
    if not isinstance(live.get("contentHash"), str):
        problems.append("contentHash missing")
    news = live.get("news")
    if not isinstance(news, dict) or not isinstance(news.get("items"), list):
        problems.append("news.items missing")
    else:
        seen: set[str] = set()
        for index, item in enumerate(news["items"]):
            where = f"news.items[{index}]"
            if not isinstance(item, dict):
                problems.append(f"{where} is not an object")
                continue
            for key in ("id", "title", "category", "conductingBody", "officialUrl", "verificationStatus"):
                if not isinstance(item.get(key), str) or not item.get(key):
                    problems.append(f"{where}.{key} missing")
            if item.get("verificationStatus") not in NEWS_STATUSES:
                problems.append(f"{where}.verificationStatus invalid")
            if isinstance(item.get("officialUrl"), str) and not item["officialUrl"].startswith(("https://", "http://")):
                problems.append(f"{where}.officialUrl must be http(s)")
            if item.get("id") in seen:
                problems.append(f"{where}.id duplicated")
            seen.add(item.get("id"))
    notices = live.get("notices")
    if not isinstance(notices, list):
        problems.append("notices must be a list")
    else:
        seen_ids: set[str] = set()
        for index, n in enumerate(notices):
            where = f"notices[{index}]"
            if not isinstance(n, dict):
                problems.append(f"{where} is not an object")
                continue
            for key in _NOTICE_STR_FIELDS:
                if not isinstance(n.get(key), str) or not n.get(key):
                    problems.append(f"{where}.{key} missing")
            if n.get("kind") not in KINDS:
                problems.append(f"{where}.kind invalid")
            if isinstance(n.get("url"), str) and not n["url"].startswith(("https://", "http://")):
                problems.append(f"{where}.url must be http(s)")
            if n.get("publishedOn") is not None and not (isinstance(n["publishedOn"], str) and _DATE_RE.match(n["publishedOn"]) and _valid_day(n["publishedOn"])):
                problems.append(f"{where}.publishedOn invalid")
            if not isinstance(n.get("dates", []), list):
                problems.append(f"{where}.dates must be a list")
            doc_dates = n.get("docDates", [])
            if not isinstance(doc_dates, list) or len(doc_dates) > 12:
                problems.append(f"{where}.docDates must be a short list")
            else:
                for d in doc_dates:
                    if not (isinstance(d, dict) and d.get("stage") in DOC_STAGES and d.get("confidence") in DOC_CONFIDENCE
                            and isinstance(d.get("date"), str) and _DATE_RE.match(d["date"]) and _valid_day(d["date"])):
                        problems.append(f"{where}.docDates has an invalid entry")
                        break
            if n.get("id") in seen_ids:
                problems.append(f"{where}.id duplicated")
            seen_ids.add(n.get("id"))
    sources = live.get("sources")
    if not isinstance(sources, list) or not sources:
        problems.append("sources must be a non-empty list")
    else:
        for index, s in enumerate(sources):
            where = f"sources[{index}]"
            if not isinstance(s, dict) or not isinstance(s.get("id"), str):
                problems.append(f"{where} invalid")
                continue
            if s.get("status") not in SOURCE_STATES:
                problems.append(f"{where}.status invalid")
    if not isinstance(live.get("stats"), dict):
        problems.append("stats missing")
    return problems[:40]


def _valid_day(value: Any) -> bool:
    """A real calendar day (the regex alone accepts 2026-02-30)."""
    try:
        dt.date.fromisoformat(value)
        return True
    except (TypeError, ValueError):
        return False


def check_gates(new: dict, previous: dict | None, registry_domains: dict[str, set[str]], today: dt.date, *, cold_start: bool, size_bytes: int) -> list[str]:
    """Publish gates. ANY failure means: keep the previous published files and alert a human."""
    failures: list[str] = []
    failures += [f"schema: {p}" for p in validate_live(new)]
    if failures:
        return failures  # no point checking semantics of a malformed document
    if size_bytes > MAX_LIVE_BYTES:
        failures.append(f"size: live.json is {size_bytes} bytes (limit {MAX_LIVE_BYTES})")
    prev_generated = parse_iso((previous or {}).get("generatedAt"))
    if prev_generated and parse_iso(new["generatedAt"]) < prev_generated:
        failures.append("monotonic: generatedAt moved backwards")
    for n in new["notices"]:
        domains = registry_domains.get(n["sourceId"])
        if domains is None:
            failures.append(f"unknown source for notice {n['id']}: {n['sourceId']}")
            continue
        from .notices import same_site  # local import keeps module import light
        if not same_site(n["url"], domains):
            failures.append(f"url: {n['url']} is not on {sorted(domains)}")
        published = n.get("publishedOn")
        if published and _valid_day(published) and dt.date.fromisoformat(published) > today + dt.timedelta(days=1):
            failures.append(f"date: {n['id']} is published in the future ({published})")
    prev_notices = len((previous or {}).get("notices", []))
    if prev_notices >= 20 and not cold_start:
        if len(new["notices"]) < 0.6 * prev_notices:
            failures.append(f"volume: notices fell from {prev_notices} to {len(new['notices'])}")
        if len(new["notices"]) > 2.5 * prev_notices:
            failures.append(f"volume: notices jumped from {prev_notices} to {len(new['notices'])}")
    prev_news = len(((previous or {}).get("news") or {}).get("items", []))
    if prev_news >= 8 and len(new["news"]["items"]) < 0.4 * prev_news:
        failures.append(f"volume: news fell from {prev_news} to {len(new['news']['items'])}")
    return failures


def validate_curated(curated: Any) -> list[str]:
    """Structural validation for curated.json. Empty list = valid."""
    problems: list[str] = []
    if not isinstance(curated, dict):
        return ["curated is not an object"]
    if curated.get("schemaVersion") != SCHEMA_VERSION:
        problems.append(f"schemaVersion must be {SCHEMA_VERSION}")
    for key in ("generatedAt", "lastChangeAt"):
        if not isinstance(curated.get(key), str) or not _ISO_Z_RE.match(curated[key]):
            problems.append(f"{key} must be an ISO UTC timestamp")
    if not isinstance(curated.get("contentHash"), str) or not curated.get("contentHash"):
        problems.append("contentHash missing")
    notices = curated.get("notices")
    if not isinstance(notices, dict):
        problems.append("notices must be an object")
    else:
        for slug, n in notices.items():
            if not isinstance(n, dict) or not isinstance(n.get("title"), str) or not n.get("title"):
                problems.append(f"notices[{slug}] invalid")
                break
            url = n.get("official_url")
            if isinstance(url, str) and url and not url.startswith(("https://", "http://")):
                problems.append(f"notices[{slug}].official_url must be http(s)")
                break
            for d in n.get("dates") or []:
                if not isinstance(d, dict) or not isinstance(d.get("date"), str) or not (_DATE_RE.match(d["date"]) and _valid_day(d["date"])):
                    problems.append(f"notices[{slug}].dates has an invalid calendar date")
                    break
    board = curated.get("board")
    if not isinstance(board, list):
        problems.append("board must be a list")
    else:
        for idx, row in enumerate(board):
            if not isinstance(row, dict) or not isinstance(row.get("slug"), str):
                problems.append(f"board[{idx}] invalid")
                break
            d = row.get("date")
            if not isinstance(d, str) or not (_DATE_RE.match(d) and _valid_day(d)):
                problems.append(f"board[{idx}].date invalid")
                break
            if row.get("daysLeft", 0) != 0:
                problems.append(f"board[{idx}].daysLeft must be 0 (computed in browser)")
                break
    for key in ("events", "recent", "unclassified", "archived"):
        if not isinstance(curated.get(key), list):
            problems.append(f"{key} must be a list")
    return problems[:40]


def check_curated_gates(new: dict, previous: dict | None, *, size_bytes: int, min_ratio: float = 0.7) -> list[str]:
    """Publish gates for curated.json. Holds publish if item count drops below 70% of previous."""
    failures: list[str] = []
    failures += [f"schema: {p}" for p in validate_curated(new)]
    if failures:
        return failures
    if size_bytes > MAX_CURATED_BYTES:
        failures.append(f"size: curated.json is {size_bytes} bytes (limit {MAX_CURATED_BYTES})")
    if isinstance(previous, dict) and not validate_curated(previous):
        prev_board = len(previous.get("board") or [])
        new_board = len(new.get("board") or [])
        if prev_board >= 5 and new_board < min_ratio * prev_board:
            failures.append(f"volume: curated board fell from {prev_board} to {new_board} (<{int(min_ratio*100)}%)")
        prev_notices = len(previous.get("notices") or {})
        new_notices = len(new.get("notices") or {})
        if prev_notices >= 5 and new_notices < min_ratio * prev_notices:
            failures.append(f"volume: curated notices fell from {prev_notices} to {new_notices} (<{int(min_ratio*100)}%)")
    return failures


# ----------------------------------------------------------------------------- rendering
def _e(text: Any) -> str:
    return xml_escape.escape(str(text), {'"': "&quot;"})


def render_atom(live: dict[str, Any], base_url: str = PAGES_URL_DEFAULT, limit: int = 60) -> str:
    entries: list[tuple[str, str]] = []
    for item in (live.get("news") or {}).get("items", []):
        entries.append((item.get("firstSeenAt") or live["generatedAt"], (
            "<entry>"
            f"<id>tag:jobdedo.app,2026:news:{_e(item['id'])}</id>"
            f"<title>{_e(item['title'])}</title>"
            f"<link rel=\"alternate\" href=\"{_e(item['officialUrl'])}\"/>"
            f"<updated>{_e(item.get('lastVerifiedAt') or live['generatedAt'])}</updated>"
            f"<category term=\"{_e(item['category'])}\"/>"
            f"<summary>{_e(item.get('summary') or item['conductingBody'])}</summary>"
            "</entry>")))
    for n in live.get("notices", []):
        entries.append((n["firstSeenAt"], (
            "<entry>"
            f"<id>tag:jobdedo.app,2026:notice:{_e(n['id'])}</id>"
            f"<title>{_e(n['sourceName'])}: {_e(n['title'])}</title>"
            f"<link rel=\"alternate\" href=\"{_e(n['url'])}\"/>"
            f"<updated>{_e(n['lastSeenAt'])}</updated>"
            f"<published>{_e(n['firstSeenAt'])}</published>"
            f"<category term=\"{_e(n['kind'])}\"/>"
            f"<summary>Official notice listed on {_e(n['sourceName'])}. Always confirm dates on the official site.</summary>"
            "</entry>")))
    entries.sort(key=lambda pair: pair[0], reverse=True)
    body = "".join(xml for _, xml in entries[:limit])
    return (
        "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
        "<feed xmlns=\"http://www.w3.org/2005/Atom\">"
        "<title>JobDedo - official exam and job updates</title>"
        f"<link rel=\"self\" href=\"{_e(base_url)}feed.xml\"/>"
        f"<link rel=\"alternate\" href=\"{_e(base_url)}\"/>"
        f"<id>tag:jobdedo.app,2026:feed</id>"
        f"<updated>{_e(live['generatedAt'])}</updated>"
        f"{body}</feed>\n"
    )


def render_index_html(live: dict[str, Any], base_url: str = PAGES_URL_DEFAULT) -> str:
    stats = live.get("stats", {})
    return (
        "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
        "<title>JobDedo data</title>"
        "<style>body{font:16px/1.5 system-ui,sans-serif;max-width:40rem;margin:2rem auto;padding:0 1rem;color:#1c1917}"
        "code{background:#f5f5f4;padding:.1rem .3rem;border-radius:.25rem}</style></head><body>"
        "<h1>JobDedo data feed</h1>"
        "<p>Machine-readable, automatically refreshed data behind JobDedo. No ads, no accounts, no tracking.</p>"
        f"<p>Last checked: <strong>{html.escape(live['generatedAt'])}</strong> (UTC). "
        f"Last content change: {html.escape(live['lastChangeAt'])}.</p>"
        f"<p>{html.escape(str(stats.get('noticesTotal', 0)))} official notices, "
        f"{html.escape(str(stats.get('newsItems', 0)))} verified news items, "
        f"{html.escape(str(stats.get('sourcesOk', 0)))} of {html.escape(str(stats.get('sourcesTotal', 0)))} official sources healthy.</p>"
        "<ul><li><a href=\"live.json\"><code>live.json</code></a> everything the sources &amp; news feed use</li>"
        "<li><a href=\"curated.json\"><code>curated.json</code></a> curated Calendar, Exam, Board &amp; Recent layer</li>"
        "<li><a href=\"news-feed.json\"><code>news-feed.json</code></a> verified news</li>"
        "<li><a href=\"android-feed.json\"><code>android-feed.json</code></a> optional read-only mobile snapshot</li>"
        "<li><a href=\"feed.xml\"><code>feed.xml</code></a> Atom feed for any feed reader</li>"
        "<li><a href=\"status.json\"><code>status.json</code></a> health summary</li></ul>"
        "<p>Always confirm dates on the official website linked from each item.</p>"
        "</body></html>\n"
    )


def build_status(live: dict[str, Any], problems: list[str]) -> dict[str, Any]:
    stats = live["stats"]
    return {
        "generatedAt": live["generatedAt"],
        "lastChangeAt": live["lastChangeAt"],
        "ok": not problems,
        "problems": problems[:10],
        "sourcesOk": stats.get("sourcesOk", 0),
        "sourcesTotal": stats.get("sourcesTotal", 0),
        "noticesTotal": stats.get("noticesTotal", 0),
        "newsItems": stats.get("newsItems", 0),
    }
