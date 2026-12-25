"""Turning raw links/feed entries into clean notice candidates.

Everything here is pure (no network, no clock) so it can be tested exhaustively.
"""
from __future__ import annotations

import datetime as dt
import re
import unicodedata
import urllib.parse

from .common import short_hash
from .fetcher import registrable_domain

KINDS = ("notification", "admit_card", "result", "answer_key", "corrigendum", "other")

_ACTION_RE = re.compile(
    r"admit\s*card|hall\s*ticket|call\s*letter|city\s*intimation|e-?admit|"
    r"result|answer\s*key|response\s*sheet|score\s*card|merit\s*list|cut\s*-?\s*off|"
    r"notification|recruitment|vacanc(?:y|ies)|advertisement|\badvt\b|advt\.?\s*no|"
    r"corrigendum|addendum|exam(?:ination)?\s*(?:date|schedule|calendar|time\s*table)|time\s*table|"
    r"walk\s*-?\s*in|interview\s*schedule|document\s*verification|apply\s*online|"
    r"online\s*application|last\s*date|notice\b|engagement|empanelment|deputation|"
    r"examination|\bexam\b|short\s*notice|revised|rescheduled|postponed|extended",
    re.I,
)

# Menu / boilerplate / evergreen / non-notice links that must never become "updates".
_REJECT_RE = re.compile(
    r"log\s*in|sign\s*(?:in|up)|register\b|privacy|terms\b|disclaimer|sitemap|contact\s*us|about\s*us|"
    r"\bfaq\b|feedback|\brti\b|screen\s*reader|accessibility|skip\s*to|visitor|help\s*desk|"
    r"youtube|facebook|twitter|instagram|telegram|whatsapp|linkedin|download\s*app|play\s*store|"
    r"mock\s*test|coaching|syllabus|question\s*paper|previous\s*year|salary|best\s*books|"
    r"how\s+to|preparation|strategy|eligibility\s*criteria|exam\s*pattern|selection\s*process|"
    r"citizen\s*charter|annual\s*report|tender|right\s*to\s*information|"
    r"rumou?r|no\s+official\s+update|\bawaited\b|\bshortly\b|likely\s+to|to\s+be\s+released|"
    r"free\s*pdf|view\s*all|read\s*more|click\s*here\s*to|more\s*\.\.\.",
    re.I,
)
_GENERIC_ANCHOR_RE = re.compile(
    r"^(?:download|view|click\s*here|here|pdf|english|hindi|read\s*more|details?|link|open|new|"
    r"details?\s*\(?pdf\)?|view\s*pdf|download\s*pdf|\d+(?:\.\d+)?\s*(?:kb|mb)|\[?\s*pdf\s*\]?)$",
    re.I,
)
_YEAR_RE = re.compile(r"\b(20\d{2})\b")
_NOISE_SUFFIX_RE = re.compile(r"\s*[\[(]\s*(?:pdf|new|hot|size)[^\])]*[\])]\s*$|\s*\b(?:new|hot)\s*!*\s*$", re.I)
_NOISE_PREFIX_RE = re.compile(r"^\s*[\[(]?\s*(?:new|hot)\s*[\])!:\-]*\s+", re.I)
_LEADING_DATE_PREFIX_RE = re.compile(
    r"^\s*\d{1,2}\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\.?\s+20\d{2}\s*[-–—:|]?\s*",
    re.I,
)
_TRACKING_PARAMS = {"fbclid", "gclid", "mc_cid", "mc_eid", "igshid", "ref", "ref_src", "source"}


def clean_title(raw: str) -> str:
    text = unicodedata.normalize("NFKC", raw or "")
    text = re.sub(r"\s+", " ", text).strip(" \t\r\n-–—|:·•")
    for _ in range(3):  # strip repeated noise like "... (PDF 1.2 MB) NEW"
        before = text
        text = _NOISE_SUFFIX_RE.sub("", text).strip(" -–—|:·•")
        text = _NOISE_PREFIX_RE.sub("", text)
        if text == before:
            break
    stripped = _LEADING_DATE_PREFIX_RE.sub("", text).strip(" -–—|:·•")
    if len(stripped) >= 14:
        text = stripped
    return text[:220].strip()


def is_generic_anchor(text: str) -> bool:
    return bool(_GENERIC_ANCHOR_RE.match((text or "").strip())) or len((text or "").strip()) < 4


def is_stale_year(title: str, today: dt.date) -> bool:
    """A title that only mentions years before last year (e.g. "Result 2019") is archive noise."""
    years = [int(y) for y in _YEAR_RE.findall(title)]
    return bool(years) and max(years) < today.year - 1


def is_candidate_title(title: str, today: dt.date) -> bool:
    if not title or len(title) < 14 or len(title) > 220:
        return False
    if "{{" in title or "}}" in title or "{%" in title or "%}" in title:
        return False
    if len(title.split()) < 3:
        return False
    if _REJECT_RE.search(title):
        return False
    if not _ACTION_RE.search(title):
        return False
    if is_stale_year(title, today):
        return False
    letters = [c for c in title if c.isalpha()]
    if letters and sum(1 for c in letters if c.isupper()) / len(letters) > 0.92 and len(title.split()) < 5:
        return False  # SHOUTING menu entries
    return True


def classify_kind(title: str) -> str:
    low = title.lower()
    if re.search(r"admit\s*card|hall\s*ticket|call\s*letter|city\s*intimation|e-?admit", low):
        return "admit_card"
    if re.search(r"answer\s*key|response\s*sheet", low):
        return "answer_key"
    if re.search(r"corrigendum|addendum", low):
        return "corrigendum"
    if re.search(r"\bresult|merit\s*list|score\s*card|cut\s*-?\s*off|final\s*selection|selected\s*candidates", low):
        return "result"
    if re.search(r"recruitment|notification|vacanc|advertisement|\badvt|apply\s*online|online\s*application|walk\s*-?\s*in|engagement|deputation|empanelment", low):
        return "notification"
    return "other"


def canonical_url(url: str, base: str | None = None) -> str | None:
    """Normalise a link; None when it is not a plain http(s) URL."""
    try:
        joined = urllib.parse.urljoin(base, url.strip()) if base else url.strip()
        parsed = urllib.parse.urlparse(joined)
    except ValueError:
        return None
    if parsed.scheme.lower() not in ("http", "https") or not parsed.hostname:
        return None
    if parsed.username or parsed.password:
        return None
    host = parsed.hostname.lower()
    port = parsed.port
    netloc = host if port in (None, 80, 443) else f"{host}:{port}"
    query_pairs = [
        (k, v) for k, v in urllib.parse.parse_qsl(parsed.query, keep_blank_values=True)
        if not k.lower().startswith("utm_") and k.lower() not in _TRACKING_PARAMS
    ]
    query_pairs.sort()
    path = re.sub(r"/{2,}", "/", parsed.path or "/")
    if len(path) > 1 and path.endswith("/"):
        path = path[:-1]
    path = urllib.parse.quote(urllib.parse.unquote(path), safe="/%:@!$&'()*+,;=-._~")
    return urllib.parse.urlunparse((parsed.scheme.lower(), netloc, path, "", urllib.parse.urlencode(query_pairs), ""))


def same_site(url: str, allowed_domains: set[str]) -> bool:
    host = (urllib.parse.urlparse(url).hostname or "").lower()
    return bool(host) and registrable_domain(host) in allowed_domains


def notice_id(source_id: str, url: str, title: str, link_kind: str) -> str:
    key = f"{source_id}|{url}" if link_kind == "notice" else f"{source_id}|{title.lower()}"
    return short_hash(key, 14)
