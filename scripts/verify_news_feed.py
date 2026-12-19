#!/usr/bin/env python3
"""
JobDedo Daily News Feed & Triple-Check Verification Pipeline (Zero Paid APIs)
1. Discovers latest exam headlines (Admit Card, Result, Notification, Answer Key)
   from direct official endpoints (SSC Notice API, UPSC RSS) plus Adda247 & Testbook
   (including Next.js __NEXT_DATA__ extraction and boilerplate stripping).
2. Cross-checks each headline against Google News RSS using exam-specific tokens,
   rejecting circular source citations, stale articles, mismatched exam codes, and
   speculative/rumor headlines.
3. Probes the conducting body's official .gov.in / .nic.in / .ac.in / official domain
   and checks whether the official portal/feed corroborates the notice.
4. Audits official URLs across Android's primary catalog_v2.json and Website's
   board.json & notices.json (handling both list and dict schemas).
5. Preserves the last known good feed if upstream discovery fails (never wipes items
   to [] on outage) and writes dual-compatible JSON to:
   - android-app/app/src/main/assets/news_feed.json (primary)
   - website/src/data/news-feed.json (secondary)
"""

from __future__ import annotations

import datetime as dt
import email.utils
import gzip
import hashlib
import html
from html.parser import HTMLParser
import json
import pathlib
import re
import ssl
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import concurrent.futures
import xml.etree.ElementTree as ET
import zlib
from typing import Any

try:
    from bs4 import BeautifulSoup  # type: ignore
except ImportError:
    BeautifulSoup = None

ROOT = pathlib.Path(__file__).resolve().parents[1]
WEB_DATA_DIR = (ROOT / "website" / "src" / "data") if (ROOT / "website" / "src" / "data").is_dir() else (ROOT / "src" / "data")
ANDROID_OUT = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "news_feed.json"
ANDROID_CATALOG = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "catalog_v2.json"
WEB_OUT = WEB_DATA_DIR / "news-feed.json"
BOARD_JSON = WEB_DATA_DIR / "board.json"
NOTICES_JSON = WEB_DATA_DIR / "notices.json"

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from pipeline.common import USER_AGENT as UA  # noqa: E402  (honest, identifiable bot UA)
from pipeline.fetcher import Fetcher  # noqa: E402

GOV_TLS_FALLBACK_SUFFIXES = (".gov.in", ".nic.in", ".ac.in", ".res.in", ".org.in", ".edu.in")

MAX_RESPONSE_BYTES = 4_000_000  # 4 MB (avoids silently truncating modern portals)
MAX_GOOGLE_AGE_DAYS = 45

# Official Indian conducting body registry (strictly official portals; specific patterns first)
OFFICIAL_BODIES: list[tuple[re.Pattern[str], str, str, str]] = [
    # Specific national exams before umbrella bodies
    (re.compile(r"\bCTET\b", re.I), "CBSE CTET", "ctet.nic.in", "https://ctet.nic.in"),
    (re.compile(r"\bCBSE\b", re.I), "CBSE", "cbse.gov.in", "https://www.cbse.gov.in"),
    (re.compile(r"\bUGC\s*NET\b|\bCSIR\s*NET\b", re.I), "NTA UGC NET", "ugcnet.nta.nic.in", "https://ugcnet.nta.nic.in"),
    (re.compile(r"\bJEE\s*Main\b", re.I), "NTA JEE Main", "jeemain.nta.nic.in", "https://jeemain.nta.nic.in"),
    (re.compile(r"\bNEET\s*UG\b|\bNEET\b", re.I), "NTA NEET", "neet.nta.nic.in", "https://neet.nta.nic.in"),
    (re.compile(r"\bCUET\b", re.I), "NTA CUET", "exams.nta.ac.in", "https://exams.nta.ac.in"),
    (re.compile(r"\bNTA\b", re.I), "NTA", "nta.ac.in", "https://www.nta.ac.in"),
    (re.compile(r"\bGATE\s*2027\b", re.I), "GATE 2027 Official", "gate2027.iitd.ac.in", "https://gate2027.iitd.ac.in"),
    (re.compile(r"\bGATE\b", re.I), "GATE Official", "gate.iisc.ac.in", "https://gate.iisc.ac.in"),
    # Central & Union bodies
    (re.compile(r"\bUPSC\b|\bNDA\s*&\s*NA\b|\bCDS\s*(?:I|II|1|2|20\d{2})\b", re.I), "UPSC", "upsc.gov.in", "https://upsc.gov.in"),
    (re.compile(r"\bSSC\b", re.I), "SSC", "ssc.gov.in", "https://ssc.gov.in"),
    (re.compile(r"\bRRB\b|\bRRC\b|\bRailway\b|\bRPF\b", re.I), "Railway Recruitment Board", "rrbapply.gov.in", "https://www.rrbapply.gov.in"),
    # Banking, Insurance & Financial Regulators
    (re.compile(r"\bIBPS\b", re.I), "IBPS", "ibps.in", "https://www.ibps.in"),
    (re.compile(r"\bSBI\b", re.I), "SBI", "sbi.bank.in", "https://sbi.bank.in/web/careers/current-openings"),
    (re.compile(r"\bRBI\b", re.I), "RBI", "rbi.org.in", "https://opportunities.rbi.org.in"),
    (re.compile(r"\bNABARD\b", re.I), "NABARD", "nabard.org", "https://www.nabard.org"),
    (re.compile(r"\bSEBI\b", re.I), "SEBI", "sebi.gov.in", "https://www.sebi.gov.in"),
    (re.compile(r"\bIRDAI\b", re.I), "IRDAI", "irdai.gov.in", "https://irdai.gov.in"),
    (re.compile(r"\bSIDBI\b", re.I), "SIDBI", "sidbi.in", "https://www.sidbi.in"),
    (re.compile(r"\bLIC\b", re.I), "LIC India", "licindia.in", "https://licindia.in/careers"),
    (re.compile(r"\bNIACL\b", re.I), "NIACL", "newindia.co.in", "https://www.newindia.co.in/portal/readMore/Recruitments"),
    (re.compile(r"\bNICL\b", re.I), "NICL", "nationalinsurance.nic.co.in", "https://nationalinsurance.nic.co.in"),
    (re.compile(r"\bUIIC\b", re.I), "UIIC", "uiic.co.in", "https://uiic.co.in"),
    (re.compile(r"\bEPFO\b", re.I), "EPFO", "epfindia.gov.in", "https://www.epfindia.gov.in"),
    (re.compile(r"\bESIC\b", re.I), "ESIC", "esic.gov.in", "https://www.esic.gov.in"),
    # Defence & Paramilitary
    (re.compile(r"\bAgniveer\b|\bIndian\s+Army\b", re.I), "Indian Army", "joinindianarmy.nic.in", "https://joinindianarmy.nic.in"),
    (re.compile(r"\bIndian\s+Navy\b", re.I), "Indian Navy", "joinindiannavy.gov.in", "https://www.joinindiannavy.gov.in"),
    (re.compile(r"\bAFCAT\b|\bIAF\b|\bIndian\s+Air\s+Force\b|\bAir\s+Force\b", re.I), "Indian Air Force", "afcat.cdac.in", "https://afcat.cdac.in"),
    (re.compile(r"\bIndian\s+Coast\s+Guard\b|\bICG\b", re.I), "Indian Coast Guard", "joinindiancoastguard.cdac.in", "https://joinindiancoastguard.cdac.in"),
    (re.compile(r"\bBSF\b", re.I), "BSF", "rectt.bsf.gov.in", "https://rectt.bsf.gov.in"),
    (re.compile(r"\bCRPF\b", re.I), "CRPF", "rect.crpf.gov.in", "https://rect.crpf.gov.in"),
    (re.compile(r"\bCISF\b", re.I), "CISF", "cisfrectt.cisf.gov.in", "https://cisfrectt.cisf.gov.in"),
    (re.compile(r"\bITBP\b", re.I), "ITBP", "recruitment.itbpolice.nic.in", "https://recruitment.itbpolice.nic.in"),
    # Science, Space, Engineering & PSUs
    (re.compile(r"\bISRO\b", re.I), "ISRO", "isro.gov.in", "https://www.isro.gov.in/Careers.html"),
    (re.compile(r"\bDRDO\b", re.I), "DRDO", "drdo.gov.in", "https://www.drdo.gov.in"),
    (re.compile(r"\bBARC\b", re.I), "BARC", "barc.gov.in", "https://www.barc.gov.in"),
    (re.compile(r"\bONGC\b", re.I), "ONGC", "ongcindia.com", "https://ongcindia.com"),
    (re.compile(r"\bIOCL\b", re.I), "IOCL", "iocl.com", "https://iocl.com"),
    (re.compile(r"\bBHEL\b", re.I), "BHEL", "careers.bhel.in", "https://careers.bhel.in"),
    (re.compile(r"\bNTPC\s+Limited\b|\bNTPC\s+EET\b|\bNTPC\s+Recruitment\b", re.I), "NTPC", "careers.ntpc.co.in", "https://careers.ntpc.co.in"),
    (re.compile(r"\bHAL\b", re.I), "HAL", "hal-india.co.in", "https://hal-india.co.in"),
    (re.compile(r"\bBEL\b", re.I), "BEL", "bel-india.in", "https://bel-india.in"),
    (re.compile(r"\bGAIL\b", re.I), "GAIL", "gailonline.com", "https://gailonline.com"),
    (re.compile(r"\bPGCIL\b|\bPowergrid\b", re.I), "POWERGRID", "powergrid.in", "https://www.powergrid.in"),
    (re.compile(r"\bSAIL\b", re.I), "SAIL", "sailcareers.com", "https://sailcareers.com"),
    (re.compile(r"\bAAI\b", re.I), "AAI", "aai.aero", "https://www.aai.aero/en/careers/recruitment"),
    (re.compile(r"\bIndia\s+Post\b|\bGDS\b", re.I), "India Post", "indiapostgdsonline.gov.in", "https://indiapostgdsonline.gov.in"),
    # Teaching, Medical & Judiciary
    (re.compile(r"\bKVS\b", re.I), "Kendriya Vidyalaya Sangathan", "kvsangathan.nic.in", "https://kvsangathan.nic.in"),
    (re.compile(r"\bNVS\b", re.I), "Navodaya Vidyalaya Samiti", "navodaya.gov.in", "https://navodaya.gov.in"),
    (re.compile(r"\bDSSSB\b", re.I), "DSSSB", "dsssb.delhi.gov.in", "https://dsssb.delhi.gov.in"),
    (re.compile(r"\bEMRS\b", re.I), "EMRS (NESTS)", "nests.tribal.gov.in", "https://nests.tribal.gov.in"),
    (re.compile(r"\bAIIMS\b|\bNORCET\b", re.I), "AIIMS", "aiimsexams.ac.in", "https://www.aiimsexams.ac.in"),
    (re.compile(r"\bNBEMS\b|\bNEET\s*PG\b|\bFMGE\b", re.I), "NBEMS", "natboard.edu.in", "https://natboard.edu.in"),
    (re.compile(r"\bSupreme\s+Court\b|\bSCI\b", re.I), "Supreme Court of India", "sci.gov.in", "https://www.sci.gov.in"),
    (re.compile(r"\bIGNOU\b", re.I), "IGNOU", "ignou.ac.in", "https://www.ignou.ac.in"),
    # State PSCs & State Selection Boards
    (re.compile(r"\bUPPSC\b", re.I), "UPPSC", "uppsc.up.nic.in", "https://uppsc.up.nic.in"),
    (re.compile(r"\bUPSSSC\b", re.I), "UPSSSC", "upsssc.gov.in", "https://upsssc.gov.in"),
    (re.compile(r"\bBPSC\b", re.I), "BPSC", "bpsc.bih.nic.in", "https://www.bpsc.bih.nic.in"),
    (re.compile(r"\bBSSC\b", re.I), "BSSC", "bssc.bihar.gov.in", "https://bssc.bihar.gov.in"),
    (re.compile(r"\bMPPSC\b", re.I), "MPPSC", "mppsc.mp.gov.in", "https://mppsc.mp.gov.in"),
    (re.compile(r"\bMPESB\b", re.I), "MPESB", "esb.mp.gov.in", "https://esb.mp.gov.in"),
    (re.compile(r"\bRPSC\b", re.I), "RPSC", "rpsc.rajasthan.gov.in", "https://rpsc.rajasthan.gov.in"),
    (re.compile(r"\bRSSB\b|\bRSMSSB\b", re.I), "Rajasthan RSSB", "rssb.rajasthan.gov.in", "https://rssb.rajasthan.gov.in"),
    (re.compile(r"\bWBPSC\b", re.I), "WBPSC", "psc.wb.gov.in", "https://psc.wb.gov.in"),
    (re.compile(r"\bMPSC\b", re.I), "MPSC", "mpsc.gov.in", "https://mpsc.gov.in"),
    (re.compile(r"\bTNPSC\b", re.I), "TNPSC", "tnpsc.gov.in", "https://www.tnpsc.gov.in"),
    (re.compile(r"\bKPSC\b|\bKarnataka\s+PSC\b", re.I), "KPSC", "kpsc.kar.nic.in", "https://kpsc.kar.nic.in"),
    (re.compile(r"\bKerala\s+PSC\b", re.I), "Kerala PSC", "keralapsc.gov.in", "https://www.keralapsc.gov.in"),
    (re.compile(r"\bAPPSC\b", re.I), "APPSC", "psc.ap.gov.in", "https://psc.ap.gov.in"),
    (re.compile(r"\bTGPSC\b|\bTSPSC\b", re.I), "TGPSC", "tspsc.gov.in", "https://www.tspsc.gov.in"),
    (re.compile(r"\bGPSC\b", re.I), "GPSC", "gpsc.gujarat.gov.in", "https://gpsc.gujarat.gov.in"),
    (re.compile(r"\bHPSC\b", re.I), "HPSC", "hpsc.gov.in", "https://hpsc.gov.in"),
    (re.compile(r"\bHSSC\b", re.I), "HSSC", "hssc.gov.in", "https://hssc.gov.in"),
    (re.compile(r"\bOPSC\b", re.I), "OPSC", "opsc.gov.in", "https://www.opsc.gov.in"),
    (re.compile(r"\bOSSC\b", re.I), "OSSC", "ossc.gov.in", "https://www.ossc.gov.in"),
    (re.compile(r"\bPPSC\b", re.I), "PPSC", "ppsc.gov.in", "https://ppsc.gov.in"),
    (re.compile(r"\bUKPSC\b", re.I), "UKPSC", "psc.uk.gov.in", "https://psc.uk.gov.in"),
    (re.compile(r"\bJPSC\b", re.I), "JPSC", "jpsc.gov.in", "https://www.jpsc.gov.in"),
    (re.compile(r"\bJSSC\b", re.I), "JSSC", "jssc.nic.in", "https://jssc.nic.in"),
    (re.compile(r"\bCGPSC\b", re.I), "CGPSC", "psc.cg.gov.in", "https://psc.cg.gov.in"),
    (re.compile(r"\bJKPSC\b", re.I), "JKPSC", "jkpsc.nic.in", "https://jkpsc.nic.in"),
    (re.compile(r"\bJKSSB\b", re.I), "JKSSB", "jkssb.nic.in", "https://jkssb.nic.in"),
    (re.compile(r"\bHPPSC\b", re.I), "HPPSC", "hppsc.hp.gov.in", "https://www.hppsc.hp.gov.in"),
    (re.compile(r"\bAPSC\b", re.I), "Assam PSC", "apsc.nic.in", "https://apsc.nic.in"),
]

CATEGORY_PATTERNS: list[tuple[re.Pattern[str], str]] = [
    (re.compile(r"admit\s*card|hall\s*ticket|call\s*letter|city\s*intimation", re.I), "Admit Card"),
    (re.compile(r"\bresult\b|merit\s*list|score\s*card|cutoff|cut\s*-?\s*off", re.I), "Result"),
    (re.compile(r"answer\s*key|response\s*sheet", re.I), "Answer Key"),
    (re.compile(r"notification|recruitment|vacancy|vacancies|apply\s*online|exam\s*date|corrigendum|advt", re.I), "Notification"),
]

# Keywords that indicate actual exam news
POSITIVE_HEADLINE_RE = re.compile(
    r"admit\s*card|hall\s*ticket|call\s*letter|city\s*intimation|result|answer\s*key|response\s*sheet|"
    r"notification|recruitment|exam\s*date|vacanc(?:y|ies)|merit\s*list|score\s*card|cut\s*-?\s*off|corrigendum",
    re.I,
)

# Speculative, evergreen SEO, or boilerplate links that should never be treated as verified updates
REJECT_HEADLINE_RE = re.compile(
    r"login|sign\s*up|privacy|terms|youtube|telegram|whatsapp|download\s*app|mock\s*test|coaching|course|"
    r"buy\s*now|previous\s*year|question\s*paper|syllabus|salary|books|strategy|preparation|how\s+to|"
    r"expected\s+cut\s*-?\s*off|expected\s+date|\bsoon\b|\bshortly\b|\bawaited\b|likely\s+to|"
    r"to\s+be\s+released|no\s+official\s+update|rumour|rumor|free\s+pdf|best\s+books|eligibility\s+criteria|"
    r"exam\s+pattern|selection\s+process|job\s+profile|work\s+profile|contact\s+us|about\s+us|sitemap|"
    r"can'?t\s+miss|critical\s+.*details|previous\s+editions|how\s+long\s+did|take\s+to\s+declare|"
    r"from\s+\d+\s+to\s+\d+\s+days|dress\s+code",
    re.I,
)

# Non-news / social video platforms that must never count as independent corroboration
DISALLOWED_DISCOVERY_SOURCES_RE = re.compile(
    r"youtube|instagram|facebook|telegram|whatsapp|reddit|quora|twitter|x\.com",
    re.I,
)

# Category-specific terms required when claiming the official portal snippet matches a headline
CATEGORY_SNIPPET_RE: dict[str, re.Pattern[str]] = {
    "Admit Card": re.compile(r"admit\s*card|hall\s*ticket|call\s*letter|city\s*intimation", re.I),
    "Result": re.compile(r"\bresult\b|merit\s*list|score\s*card|shortlist|select(?:ion)?\s*panel|allotment", re.I),
    "Answer Key": re.compile(r"answer\s*key|response\s*sheet", re.I),
    "Notification": re.compile(r"notification|recruitment|vacanc(?:y|ies)|advt|apply\s*online|corrigendum", re.I),
}

# Single-exam conducting bodies where (body, category, month-cycle, year) identifies one event
SINGLE_EXAM_BODIES = {
    "cbse ctet",
    "nta ugc net",
    "nta jee main",
    "nta neet",
    "gate official",
    "gate 2027 official",
}

MONTH_TOKEN_RE = re.compile(
    r"\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\b",
    re.I,
)
MONTH_CANON = {
    "jan": "jan", "january": "jan", "feb": "feb", "february": "feb", "mar": "mar", "march": "mar",
    "apr": "apr", "april": "apr", "may": "may", "jun": "jun", "june": "jun",
    "jul": "jul", "july": "jul", "aug": "aug", "august": "aug", "sep": "sep", "sept": "sep", "september": "sep",
    "oct": "oct", "october": "oct", "nov": "nov", "november": "nov", "dec": "dec", "december": "dec",
}

# Negative phrases in Google News titles that mean "NOT officially released yet"
NEGATIVE_EVIDENCE_RE = re.compile(
    r"no\s+official\s+update|\bawaited\b|\bsoon\b|\bshortly\b|expected|likely\s+to|rumour|rumor|when\s+will",
    re.I,
)

# Distinguishing exam/post tokens: if candidate and Google News cite conflicting codes, reject!
CONFLICT_EXAM_GROUPS: list[set[str]] = [
    {"cgl", "chsl", "cpo", "mts", "gd", "je", "steno", "stenographer", "selection"},
    {"ntpc", "groupd", "technician", "alp", "rpf", "paramedical", "ministerial"},
    {"po", "clerk", "so", "sco", "cbo", "apprentice", "assistant", "attendant", "rajbhasha"},
    {"prelims", "mains", "interview"},
    {"gradea", "gradeb", "assistant", "attendant"},
    {"cse", "nda", "cds", "capf", "ese", "cms", "iss", "ies", "epfo"},
    {"jee", "neet", "cuet", "ugcnet", "csirnet", "gate"},
]

GENERIC_STOPWORDS = {
    "the", "and", "for", "with", "from", "out", "link", "direct", "download", "check", "here",
    "official", "portal", "website", "pdf", "date", "dates", "exam", "exams", "examination", "online",
    "apply", "today", "last", "tier", "phase", "stage", "paper", "card", "admit", "hall",
    "ticket", "call", "letter", "result", "results", "notification", "recruitment", "vacancy",
    "vacancies", "answer", "key", "score", "scorecard", "merit", "list", "post", "posts",
    "category", "wise", "marks", "roll", "number", "india", "indian", "board", "commission",
    "active", "available", "released", "declared", "steps", "guidelines", "competitive",
    "details", "status", "at", "in", "on", "of", "to", "by", "nic", "gov", "com", "org",
    "2024", "2025", "2026", "2027", "2028",
}

YEAR_RE = re.compile(r"\b(20\d{2})\b")


def is_gov_tls_fallback_allowed(url: str) -> bool:
    host = urllib.parse.urlparse(url).hostname or ""
    host = host.lower()
    return any(host.endswith(suf) for suf in GOV_TLS_FALLBACK_SUFFIXES)


_PAGE_FETCHER: Fetcher | None = None
_PROBE_FETCHER: Fetcher | None = None
_DANGEROUS_XML_RE = re.compile(r"<!ENTITY", re.I)


def _tls_fallback_ok(host: str) -> bool:
    return any(host.endswith(suffix) for suffix in GOV_TLS_FALLBACK_SUFFIXES)


def _indian_host(host: str) -> bool:
    return host.endswith(".in") or host.endswith(".gov") or host.endswith(".org")


def _fetchers() -> tuple[Fetcher, Fetcher]:
    """Shared, size-capped, SSRF-aware fetchers (see pipeline/fetcher.py for the guarantees)."""
    global _PAGE_FETCHER, _PROBE_FETCHER
    if _PAGE_FETCHER is None or _PROBE_FETCHER is None:
        _PAGE_FETCHER = Fetcher(timeout=12, max_bytes=MAX_RESPONSE_BYTES, per_host_gap=1.5, retries=1,
                                respect_robots=False, tls_fallback=_tls_fallback_ok)
        # Liveness probes follow official domain changes (e.g. sbi.co.in -> sbi.bank.in).
        _PROBE_FETCHER = Fetcher(timeout=8, max_bytes=1_500_000, per_host_gap=0.5, retries=0,
                                 respect_robots=False, tls_fallback=_tls_fallback_ok, cross_domain_ok=_indian_host)
    return _PAGE_FETCHER, _PROBE_FETCHER


def _safe_fromstring(text: str):
    """XML parse that refuses entity declarations (billion-laughs style attacks)."""
    if _DANGEROUS_XML_RE.search(text or ""):
        raise ValueError("XML entity declarations are not allowed")
    return ET.fromstring((text or "").lstrip("\ufeff \t\r\n"))


def fetch_text(url: str, timeout: int = 12, accept: str = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
               respect_robots: bool = False) -> tuple[str, bool]:
    """Fetch a URL (bounded, polite). Returns (text, tls_warning); raises RuntimeError on failure.

    robots.txt is honoured for scraped HTML pages (respect_robots=True). Official feeds/APIs and
    Google News RSS are machine endpoints intended for programmatic access, so they skip it.
    """
    page_fetcher, _ = _fetchers()
    res = page_fetcher.fetch(url, accept=accept, timeout=timeout, check_robots=respect_robots)
    if not res.ok:
        raise RuntimeError(f"{res.failure_kind}: {res.error}")
    return res.text, res.tls_relaxed


def probe_url(url: str, timeout: int = 8) -> dict[str, Any]:
    """Liveness probe. Returns status metadata rather than raising."""
    _, probe_fetcher = _fetchers()
    res = probe_fetcher.fetch(url, timeout=timeout)
    return {
        "live": bool(res.ok),
        "status": res.status,
        "tlsWarning": bool(res.tls_relaxed),
        "error": "" if res.ok else (res.error or res.failure_kind or "Unreachable"),
        "snippet": res.text[:250_000] if res.ok else "",
    }


def classify_category(title: str) -> str:
    for pat, label in CATEGORY_PATTERNS:
        if pat.search(title):
            return label
    return "Exam Update"


def category_to_android_kind(category: str) -> str:
    return "job" if category == "Notification" else "exam"


def match_official_body(title: str) -> tuple[str, str, str] | None:
    for pat, body, domain, url in OFFICIAL_BODIES:
        if pat.search(title):
            return body, domain, url
    return None


def is_stale_year_headline(title: str, current_year: int) -> bool:
    years = [int(y) for y in YEAR_RE.findall(title)]
    if not years:
        return False
    return max(years) < current_year


def normalize_exam_tokens(text: str) -> set[str]:
    lowered = text.lower()
    lowered = re.sub(r"\bgroup\s+d\b", "groupd", lowered)
    lowered = re.sub(r"\bgrade\s+a\b", "gradea", lowered)
    lowered = re.sub(r"\bgrade\s+b\b", "gradeb", lowered)
    lowered = re.sub(r"\bugc\s+net\b", "ugcnet", lowered)
    lowered = re.sub(r"\bcsir\s+net\b", "csirnet", lowered)
    tokens = set(re.findall(r"[a-z0-9]{2,}", lowered))
    return tokens - GENERIC_STOPWORDS


def has_conflicting_exam_code(cand_tokens: set[str], ev_tokens: set[str]) -> bool:
    for group in CONFLICT_EXAM_GROUPS:
        c_codes = cand_tokens & group
        e_codes = ev_tokens & group
        if c_codes and e_codes and not (c_codes & e_codes):
            return True
    return False


def build_specific_google_query(title: str, body: str, category: str) -> str:
    # Strip trailing clickbait after commas / pipes / @domain
    base = re.split(r"[,|@–—]", title)[0].strip()
    base = re.sub(r"\b(out|download|direct|link|check|here|pdf)\b", " ", base, flags=re.I)
    words = [w for w in re.findall(r"[A-Za-z0-9&+-]+", base) if len(w) >= 2]
    compact = " ".join(words[:7])
    if body.lower().split()[0] not in compact.lower():
        compact = f"{body} {compact}".strip()
    if category.lower().split()[0] not in compact.lower() and category != "Exam Update":
        compact = f"{compact} {category}".strip()
    return compact


class _FallbackLinkParser(HTMLParser):
    """Stdlib fallback link & __NEXT_DATA__ extractor when BeautifulSoup4 is not installed."""

    SKIP_TAGS = {"nav", "header", "footer", "aside", "script", "style", "noscript"}

    def __init__(self) -> None:
        super().__init__()
        self.skip_depth = 0
        self.in_next_data = False
        self.next_data_chunks: list[str] = []
        self.in_a = False
        self.cur_href = ""
        self.cur_text: list[str] = []
        self.links: list[tuple[str, str]] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        t = tag.lower()
        attr_map = dict(attrs)
        if t == "script" and attr_map.get("id") == "__NEXT_DATA__":
            self.in_next_data = True
            self.skip_depth += 1
            return
        if t in self.SKIP_TAGS:
            self.skip_depth += 1
            return
        if self.skip_depth == 0 and t == "a" and attr_map.get("href"):
            self.in_a = True
            self.cur_href = str(attr_map.get("href") or "").strip()
            self.cur_text = []

    def handle_endtag(self, tag: str) -> None:
        t = tag.lower()
        if t == "script" and self.in_next_data:
            self.in_next_data = False
            self.skip_depth = max(0, self.skip_depth - 1)
            return
        if t in self.SKIP_TAGS:
            self.skip_depth = max(0, self.skip_depth - 1)
            return
        if t == "a" and self.in_a:
            text = " ".join("".join(self.cur_text).split())
            if text:
                self.links.append((self.cur_href, text))
            self.in_a = False
            self.cur_href = ""
            self.cur_text = []

    def handle_data(self, data: str) -> None:
        if self.in_next_data:
            self.next_data_chunks.append(data)
        elif self.in_a and self.skip_depth == 0:
            self.cur_text.append(data)


def _walk_next_data(node: Any, out: list[tuple[str, str]], depth: int = 0) -> None:
    if depth > 10 or len(out) >= 120:
        return
    if isinstance(node, dict):
        title = node.get("title") or node.get("headline") or node.get("name") or node.get("heading")
        href = node.get("url") or node.get("slug") or node.get("href") or node.get("link") or ""
        if isinstance(title, str) and 22 <= len(title.strip()) <= 140:
            out.append((str(href).strip(), " ".join(title.split())))
        for v in node.values():
            _walk_next_data(v, out, depth + 1)
    elif isinstance(node, list):
        for item in node[:150]:
            _walk_next_data(item, out, depth + 1)


def extract_headlines(html_text: str, source_name: str, current_year: int) -> list[dict[str, str]]:
    raw_pairs: list[tuple[str, str]] = []
    next_data_text = ""

    if BeautifulSoup is not None:
        soup = BeautifulSoup(html_text, "html.parser")
        next_script = soup.find("script", id="__NEXT_DATA__")
        if next_script and next_script.string:
            next_data_text = next_script.string
        # Strip boilerplate chrome before collecting links
        for tag in soup.find_all(["nav", "header", "footer", "aside", "script", "style", "noscript"]):
            tag.decompose()
        root = soup.find("main") or soup.find("article") or soup
        for tag in root.find_all("a", href=True):
            href = str(tag.get("href") or "").strip()
            text = " ".join(tag.get_text(" ", strip=True).split())
            if text:
                raw_pairs.append((href, text))
    else:
        parser = _FallbackLinkParser()
        parser.feed(html_text)
        raw_pairs.extend(parser.links)
        next_data_text = "".join(parser.next_data_chunks)

    if next_data_text:
        try:
            nd = json.loads(next_data_text)
            _walk_next_data(nd, raw_pairs)
        except Exception:
            pass

    found: list[dict[str, str]] = []
    seen_titles: set[str] = set()
    for href, text in raw_pairs:
        text = html.unescape(text).strip()
        if len(text) < 22 or len(text) > 135:
            continue
        if href.lower().startswith(("javascript:", "mailto:", "tel:")):
            continue
        if not POSITIVE_HEADLINE_RE.search(text):
            continue
        if REJECT_HEADLINE_RE.search(text):
            continue
        if is_stale_year_headline(text, current_year):
            continue
        norm = re.sub(r"[^a-z0-9]+", " ", text.lower()).strip()
        if norm in seen_titles:
            continue
        seen_titles.add(norm)
        found.append({"title": text, "source": source_name, "href": href, "officialDirect": ""})
        if len(found) >= 45:
            break
    return found


def fetch_official_direct_discoveries(current_year: int) -> tuple[list[dict[str, str]], dict[str, bool]]:
    """Direct official notice feeds (SSC API + UPSC RSS) so pipeline isn't solely blog-dependent."""
    items: list[dict[str, str]] = []
    health: dict[str, bool] = {"SSC Official API": False, "UPSC Official RSS": False}

    # 1. SSC Official Notice Board JSON API
    try:
        raw, _ = fetch_text(
            "https://ssc.gov.in/api/general-website/portal/notice-boards",
            timeout=10,
            accept="application/json,text/plain,*/*",
        )
        data = json.loads(raw)
        rows = data if isinstance(data, list) else data.get("data") or data.get("records") or data.get("items") or []
        if isinstance(rows, list):
            for row in rows[:20]:
                if not isinstance(row, dict):
                    continue
                headline = str(row.get("headline") or row.get("title") or row.get("noticeTitle") or "").strip()
                if not headline or len(headline) < 18:
                    continue
                if is_stale_year_headline(headline, current_year):
                    continue
                title = headline if "ssc" in headline.lower() else f"SSC {headline}"
                items.append({
                    "title": title[:135],
                    "source": "SSC Official",
                    "href": "https://ssc.gov.in",
                    "officialDirect": "https://ssc.gov.in",
                })
            if rows:
                health["SSC Official API"] = True
    except Exception as exc:
        print(f"[warn] SSC Official API: {exc}")

    # 2. UPSC Official RSS Feed (UPSC puts the real notice name in <description> and PDF link in <link>)
    try:
        xml_text, _ = fetch_text(
            "https://upsc.gov.in/rss-feed/",
            timeout=10,
            accept="application/rss+xml,application/xml,text/xml,*/*",
        )
        root = _safe_fromstring(xml_text)
        rss_items = root.findall(".//item")
        seen_upsc: set[str] = set()
        for el in rss_items[:30]:
            raw_title = " ".join((el.findtext("title") or "").split())
            raw_desc = " ".join(re.sub(r"<[^>]+>", " ", html.unescape(el.findtext("description") or "")).split())
            link = (el.findtext("link") or "").strip()
            if not link.startswith("http"):
                continue
            # Prefer specific <description> when <title> is just the generic commission name
            if raw_desc and (not raw_title or raw_title.lower() == "union public service commission"):
                headline = raw_desc
            elif raw_title and raw_desc and raw_desc.lower() not in raw_title.lower():
                headline = f"{raw_title} — {raw_desc}"
            else:
                headline = raw_title or raw_desc
            if not headline or len(headline) < 12:
                continue
            if is_stale_year_headline(headline, current_year):
                continue
            title = headline if "upsc" in headline.lower() else f"UPSC {headline}"
            if title.lower() in seen_upsc:
                continue
            seen_upsc.add(title.lower())
            items.append({
                "title": title[:135],
                "source": "UPSC Official",
                "href": link,
                "officialDirect": link,
            })
        if seen_upsc:
            health["UPSC Official RSS"] = True
    except Exception as exc:
        print(f"[warn] UPSC Official RSS: {exc}")

    return items, health


def fetch_google_news_discovery(current_year: int) -> tuple[list[dict[str, str]], bool]:
    """
    Resilient 14-day India exam news discovery via Google News RSS.
    Captures publisher names so multi-publisher corroboration is strictly non-circular
    and survives third-party blog 403 blocks from cloud/CI IPs.
    """
    queries = [
        f'(UPSC OR SSC OR IBPS OR SBI OR RBI OR RRB OR NTA) ("admit card" OR "notification" OR "result" OR "answer key" OR "recruitment") {current_year} when:14d',
        f'(UPPSC OR BPSC OR MPSC OR RPSC OR TNPSC OR KPSC OR ISRO OR DRDO OR GATE OR CTET OR KVS OR DSSSB) ("admit card" OR "notification" OR "result" OR "recruitment") {current_year} when:14d',
    ]
    found: list[dict[str, str]] = []
    ok = False
    for q in queries:
        try:
            url = f"https://news.google.com/rss/search?q={urllib.parse.quote_plus(q)}&hl=en-IN&gl=IN&ceid=IN:en"
            xml_text, _ = fetch_text(url, timeout=10, accept="application/rss+xml,application/xml,text/xml")
            root = _safe_fromstring(xml_text)
            rss_items = root.findall(".//item")
            if rss_items:
                ok = True
            for el in rss_items[:60]:
                raw_title = " ".join((el.findtext("title") or "").split())
                publisher = (el.findtext("source") or "").strip()
                if " - " in raw_title:
                    core_title, tail_pub = raw_title.rsplit(" - ", 1)
                    if not publisher:
                        publisher = tail_pub.strip()
                else:
                    core_title = raw_title
                core_title = html.unescape(core_title).strip()
                if len(core_title) < 22 or len(core_title) > 135:
                    continue
                if not POSITIVE_HEADLINE_RE.search(core_title):
                    continue
                if REJECT_HEADLINE_RE.search(core_title) or NEGATIVE_EVIDENCE_RE.search(core_title):
                    continue
                if DISALLOWED_DISCOVERY_SOURCES_RE.search(publisher):
                    continue
                if is_stale_year_headline(core_title, current_year):
                    continue
                found.append({
                    "title": core_title,
                    "source": publisher or "Google News India",
                    "href": "",
                    "officialDirect": "",
                })
        except Exception as exc:
            print(f"[warn] Google News discovery failed: {exc}")
    return found, ok


def event_cluster_key(title: str, body: str, category: str) -> str:
    """Cluster headlines about the exact same exam + stage across independent publishers."""
    body_l = body.lower()
    body_toks = normalize_exam_tokens(body)
    toks = normalize_exam_tokens(title) - body_toks
    years = YEAR_RE.findall(title)
    year_tag = years[-1] if years else ""
    if body_l in SINGLE_EXAM_BODIES:
        # Within ITEM_TTL_DAYS (10d), a single-exam body has one active cycle per category & year.
        return f"{body_l}|{category.lower()}|single|{year_tag}"
    code_toks: list[str] = []
    for group in CONFLICT_EXAM_GROUPS:
        matched = toks & group
        # In result/answer-key headlines like "IBPS Clerk Prelims Result; Mains Exam on Dec 27",
        # keep the declared stage ("prelims") rather than splitting on the forward reference to "mains".
        if category in {"Result", "Answer Key"} and "prelims" in matched and "mains" in matched:
            matched = matched - {"mains"}
        code_toks.extend(sorted(matched))
    if code_toks:
        sig = "-".join(sorted(set(code_toks))[:4])
    else:
        sig = "-".join(sorted(toks)[:3])
    return f"{body_l}|{category.lower()}|{sig}|{year_tag}"


def _publisher_conflicts_with_discovery(evidence_title: str, publisher: str, discovered_on: list[str]) -> bool:
    """Block circular verification (e.g., Adda247 confirming Adda247 when it is the sole source)."""
    non_official = [s.lower() for s in discovered_on if "official" not in s.lower()]
    if len(non_official) != 1:
        return False
    sole = non_official[0]
    ev_tail = evidence_title.rsplit(" - ", 1)[-1].lower() if " - " in evidence_title else ""
    pub = publisher.lower()
    return sole in pub or sole in ev_tail


def google_news_cross_check(
    title: str,
    body: str,
    category: str,
    discovered_on: list[str],
    now_ist: dt.datetime,
    query_cache: dict[str, list[dict[str, str]]],
) -> tuple[bool, str]:
    """Cross-check headline against Google News RSS with strict exam-token and non-circular matching."""
    query = build_specific_google_query(title, body, category)
    if query not in query_cache:
        entries: list[dict[str, str]] = []
        try:
            q = urllib.parse.quote_plus(query)
            rss_url = f"https://news.google.com/rss/search?q={q}&hl=en-IN&gl=IN&ceid=IN:en"
            xml_text, _ = fetch_text(rss_url, timeout=9, accept="application/rss+xml,application/xml,text/xml")
            root = _safe_fromstring(xml_text)
            for item in root.findall(".//item")[:12]:
                entries.append({
                    "title": (item.findtext("title") or "").strip(),
                    "pubDate": (item.findtext("pubDate") or "").strip(),
                    "source": (item.findtext("source") or "").strip(),
                })
        except Exception as exc:
            print(f"[warn] Google News RSS ({query}): {exc}")
        query_cache[query] = entries

    cand_tokens = normalize_exam_tokens(title)
    body_tokens = normalize_exam_tokens(body)
    specific_cand_tokens = cand_tokens - body_tokens

    for entry in query_cache[query]:
        ev_title = entry["title"]
        if not ev_title or NEGATIVE_EVIDENCE_RE.search(ev_title):
            continue
        if DISALLOWED_DISCOVERY_SOURCES_RE.search(entry["source"]):
            continue
        if _publisher_conflicts_with_discovery(ev_title, entry["source"], discovered_on):
            continue

        # Freshness check: ignore stale articles older than MAX_GOOGLE_AGE_DAYS
        pub_raw = entry["pubDate"]
        if pub_raw:
            try:
                parsed_dt = email.utils.parsedate_to_datetime(pub_raw)
                if parsed_dt.tzinfo is None:
                    parsed_dt = parsed_dt.replace(tzinfo=dt.timezone.utc)
                age_days = (now_ist.astimezone(dt.timezone.utc) - parsed_dt.astimezone(dt.timezone.utc)).days
                if age_days > MAX_GOOGLE_AGE_DAYS:
                    continue
            except Exception:
                pass

        ev_core_title = ev_title.rsplit(" - ", 1)[0] if " - " in ev_title else ev_title
        ev_tokens = normalize_exam_tokens(ev_core_title)

        # Must match the same update category (e.g. a City Intimation Slip cannot verify a Result article)
        if category != "Exam Update" and classify_category(ev_core_title) != category:
            continue
        # Must match the conducting body
        if body_tokens and not (body_tokens & ev_tokens):
            continue
        # Must NOT contradict specific exam/post/stage codes (e.g. CPO vs CHSL, PO vs Clerk)
        if has_conflicting_exam_code(cand_tokens, ev_tokens):
            continue

        # Must share distinguishing tokens beyond just the org name
        if specific_cand_tokens:
            overlap = specific_cand_tokens & ev_tokens
            ratio = len(overlap) / max(1, min(len(specific_cand_tokens), 4))
            if len(overlap) >= 1 and ratio >= 0.45:
                return True, ev_title
        else:
            if len(cand_tokens & ev_tokens) >= 2:
                return True, ev_title

    return False, ""


def portal_snippet_matches_candidate(snippet: str, title: str, body: str, category: str = "Exam Update") -> bool:
    if not snippet:
        return False
    cand_tokens = normalize_exam_tokens(title) - normalize_exam_tokens(body)
    if not cand_tokens:
        return False
    plain = re.sub(r"<[^>]+>", " ", snippet).lower()
    cat_re = CATEGORY_SNIPPET_RE.get(category)
    if cat_re is not None and not cat_re.search(plain):
        return False
    matched = [tok for tok in cand_tokens if re.search(rf"\b{re.escape(tok)}\b", plain)]
    needed = 1 if len(cand_tokens) <= 2 else 2
    return len(matched) >= needed


def collect_audit_urls() -> tuple[list[str], list[str]]:
    """Collect official URLs from Website (board.json, notices.json) and Android (catalog_v2.json)."""
    web_urls: list[str] = []
    android_urls: list[str] = []
    seen_web: set[str] = set()
    seen_android: set[str] = set()

    # 1. Website board.json (supports both top-level list and { notices: [...] })
    if BOARD_JSON.exists():
        try:
            board = json.loads(BOARD_JSON.read_text(encoding="utf-8"))
            rows = board if isinstance(board, list) else board.get("notices", [])
            if isinstance(rows, list):
                for n in rows:
                    if not isinstance(n, dict):
                        continue
                    u = str(n.get("official_url") or n.get("officialUrl") or "").strip()
                    if u.startswith("http") and u not in seen_web:
                        seen_web.add(u)
                        web_urls.append(u)
        except Exception as exc:
            print(f"[warn] board.json audit parse failed: {exc}")

    # 2. Website notices.json (dict keyed by slug)
    if NOTICES_JSON.exists():
        try:
            notices = json.loads(NOTICES_JSON.read_text(encoding="utf-8"))
            values = notices.values() if isinstance(notices, dict) else (notices if isinstance(notices, list) else [])
            for n in values:
                if not isinstance(n, dict):
                    continue
                u = str(n.get("official_url") or n.get("officialUrl") or "").strip()
                if u.startswith("http") and u not in seen_web:
                    seen_web.add(u)
                    web_urls.append(u)
        except Exception as exc:
            print(f"[warn] notices.json audit parse failed: {exc}")

    # 3. Android primary catalog_v2.json (organisations + tier-1 official sources)
    if ANDROID_CATALOG.exists():
        try:
            cat = json.loads(ANDROID_CATALOG.read_text(encoding="utf-8"))
            for org in cat.get("organisations", []):
                if not isinstance(org, dict):
                    continue
                u = str(org.get("homepage") or "").strip()
                if u.startswith("http") and u not in seen_android:
                    seen_android.add(u)
                    android_urls.append(u)
        except Exception as exc:
            print(f"[warn] catalog_v2.json audit parse failed: {exc}")

    return web_urls, android_urls


ITEM_TTL_DAYS = 10          # a verified story stays visible this long after it was last re-verified
MAX_FEED_ITEMS = 60
IST_TZ = dt.timezone(dt.timedelta(hours=5, minutes=30))


def _slug(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


def stable_item_id(body: str, category: str, ckey: str) -> str:
    """Identity of an *event* (not of one publisher's headline) so it survives headline changes."""
    return f"{_slug(body)[:24]}-{_slug(category)[:16]}-{hashlib.sha256(ckey.encode('utf-8')).hexdigest()[:8]}"


def _item_key(item: dict[str, Any]) -> str:
    return event_cluster_key(str(item.get("title") or ""), str(item.get("conductingBody") or ""), str(item.get("category") or "Exam Update"))


def _parse_iso(value: Any) -> dt.datetime | None:
    if not isinstance(value, str) or not value:
        return None
    try:
        parsed = dt.datetime.fromisoformat(value.strip().replace("Z", "+00:00"))
    except ValueError:
        return None
    return (parsed if parsed.tzinfo else parsed.replace(tzinfo=dt.timezone.utc)).astimezone(dt.timezone.utc)


def _parse_ist_label(value: Any) -> dt.datetime | None:
    """Legacy ``lastCheckedIst`` strings such as '14 Dec 2026, 21:28 IST'."""
    if not isinstance(value, str):
        return None
    try:
        return dt.datetime.strptime(value.replace(" IST", "").strip(), "%d %b %Y, %H:%M").replace(tzinfo=IST_TZ).astimezone(dt.timezone.utc)
    except ValueError:
        return None


def _iso_z(t: dt.datetime) -> str:
    return t.astimezone(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _usable_extra(item: dict[str, str], current_year: int) -> bool:
    title = str(item.get("title") or "").strip()
    if len(title) < 22 or len(title) > 135:
        return False
    if not POSITIVE_HEADLINE_RE.search(title) or REJECT_HEADLINE_RE.search(title) or NEGATIVE_EVIDENCE_RE.search(title):
        return False
    return not is_stale_year_headline(title, current_year)


def load_previous_payload() -> dict[str, Any]:
    for path in (WEB_OUT, ANDROID_OUT):
        if path.exists():
            try:
                prev = json.loads(path.read_text(encoding="utf-8"))
                if isinstance(prev, dict) and isinstance(prev.get("items"), list):
                    return prev
            except Exception:
                continue
    return {}


def build_payload(
    previous: dict[str, Any] | None,
    now_utc: dt.datetime | None = None,
    *,
    extra_discovery: list[dict[str, str]] | None = None,
    extra_health: dict[str, bool] | None = None,
    audit: bool = True,
    budget_s: float = 600.0,
    workers: int = 6,
) -> dict[str, Any]:
    """Run the 3-step verification and return the feed payload (no file I/O).

    Hourly-safe behaviour (this is what makes running every hour correct):

    * item identity = the *event* (conducting body + category + exam fingerprint), not a headline
    * ``firstSeenAt`` / ``published_at`` never change once an item exists
    * verified items that are not re-verified this run are carried forward for ITEM_TTL_DAYS
      (a flaky Google/portal response can no longer shrink or wipe the feed)
    * a wall-clock budget stops a slow upstream from hanging the job; deferred candidates are retried next hour
    """
    now_utc = now_utc or dt.datetime.now(dt.timezone.utc)
    now_ist = now_utc.astimezone(IST_TZ)
    ist_str = now_ist.strftime("%d %b %Y, %H:%M IST")
    current_year = now_ist.year
    deadline = time.monotonic() + budget_s
    previous = previous if isinstance(previous, dict) else {}
    prev_items = [i for i in (previous.get("items") or []) if isinstance(i, dict) and i.get("title")]
    prev_generated = _parse_iso(previous.get("generatedAt")) or _parse_ist_label(previous.get("lastCheckedIst")) or (now_utc - dt.timedelta(days=1))
    prev_by_key: dict[str, dict[str, Any]] = {}
    for prev_it in prev_items:
        k = _item_key(prev_it)
        cur = prev_by_key.get(k)
        if cur is None:
            prev_by_key[k] = prev_it
        else:
            def _rank(x: dict[str, Any]) -> tuple[int, int]:
                return (
                    0 if x.get("verificationStatus") == "TRIPLE_VERIFIED" else 1,
                    0 if x.get("officialNoticeMatched") else 1,
                )
            if _rank(prev_it) < _rank(cur):
                prev_by_key[k] = prev_it

    raw_items: list[dict[str, str]] = []
    warnings: list[str] = []

    # 1. Direct official feeds first
    official_items, source_health = fetch_official_direct_discoveries(current_year)
    raw_items.extend(official_items)

    # 2. 14-day Google News India multi-publisher discovery
    gnews_items, gnews_ok = fetch_google_news_discovery(current_year)
    source_health["Google News India RSS"] = gnews_ok
    raw_items.extend(gnews_items)

    # 3. Third-party discovery signals (optional, non-fatal). robots.txt is honoured for these HTML pages.
    discovery_sources = [
        ("Adda247", "https://www.adda247.com/jobs/"),
        ("Adda247", "https://www.adda247.com/jobs/admit-card/"),
        ("Adda247", "https://www.adda247.com/jobs/result/"),
        ("Testbook", "https://testbook.com/admit-card"),
        ("Testbook", "https://testbook.com/result"),
    ]
    source_health["Adda247"] = False
    source_health["Testbook"] = False
    for name, url in discovery_sources:
        if time.monotonic() > deadline:
            warnings.append("Time budget reached during discovery; remaining pages deferred to the next run.")
            break
        try:
            page, _ = fetch_text(url, timeout=10, respect_robots=True)
            extracted = extract_headlines(page, name, current_year)
            if extracted:
                source_health[name] = True
                raw_items.extend(extracted)
        except Exception as exc:
            msg = f"{name} ({url}): {exc}"
            warnings.append(msg)
            print(f"[warn] {msg}")

    # 3b. Extra aggregator feeds from the registry (discovery signals only; still need corroboration)
    for extra in (extra_discovery or []):
        if _usable_extra(extra, current_year):
            raw_items.append({"title": str(extra["title"]).strip(), "source": str(extra.get("source") or "Aggregator"),
                              "href": "", "officialDirect": ""})
    for name, ok in (extra_health or {}).items():
        source_health[name] = bool(ok)

    # 4. Cluster by (conductingBody, category, exam-code fingerprint)
    merged: dict[str, dict[str, Any]] = {}
    for item in raw_items:
        body_info = match_official_body(item["title"])
        if not body_info:
            continue
        body, domain, official_url = body_info
        direct_url = item.get("officialDirect") or ""
        resolved_url = direct_url if direct_url.startswith("http") else official_url
        category = classify_category(item["title"])
        ckey = event_cluster_key(item["title"], body, category)

        if ckey not in merged:
            merged[ckey] = {
                "id": stable_item_id(body, category, ckey),
                "_ckey": ckey,
                "title": item["title"],
                "category": category,
                "kind": category_to_android_kind(category),
                "conductingBody": body,
                "officialDomain": domain,
                "officialUrl": resolved_url,
                "official_url": resolved_url,
                "discoveredOn": [item["source"]],
                "_officialDirect": bool(direct_url),
                "_corroboratingTitle": "",
            }
        else:
            entry = merged[ckey]
            if item["source"] not in entry["discoveredOn"]:
                entry["discoveredOn"].append(item["source"])
                if not entry["_corroboratingTitle"]:
                    entry["_corroboratingTitle"] = f"{item['title']} - {item['source']}"
            if direct_url:
                entry["_officialDirect"] = True
                entry["officialUrl"] = direct_url
                entry["official_url"] = direct_url
                entry["title"] = item["title"]

    # 5. Prioritise official-direct and multi-publisher clusters before probing
    ranked_candidates = sorted(
        merged.values(),
        key=lambda x: (0 if x.get("_officialDirect") else 1, -len(x["discoveredOn"]), x["id"]),
    )[:30]

    # Probe every distinct official URL in parallel (one request per host at a time is enforced by the fetcher)
    portal_probe_cache: dict[str, dict[str, Any]] = {}
    probe_urls = list(dict.fromkeys(c["officialUrl"] for c in ranked_candidates))
    if probe_urls:
        with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, workers)) as pool:
            for url, result in zip(probe_urls, pool.map(lambda u: probe_url(u, timeout=8), probe_urls)):
                portal_probe_cache[url] = result

    google_query_cache: dict[str, list[dict[str, str]]] = {}
    verified_items: list[dict[str, Any]] = []
    held_unverified = 0
    deferred = 0

    for c in ranked_candidates:
        if time.monotonic() > deadline:
            deferred += 1
            held_unverified += 1
            continue
        url = c["officialUrl"]
        probe = portal_probe_cache.get(url) or probe_url(url, timeout=8)
        official_live = bool(probe["live"])
        official_direct = bool(c.pop("_officialDirect", False))
        clustered_evidence = str(c.pop("_corroboratingTitle", "") or "")
        official_notice_matched = official_direct or portal_snippet_matches_candidate(
            str(probe.get("snippet") or ""), c["title"], c["conductingBody"], c["category"],
        )

        clean_sources = [s for s in set(c["discoveredOn"]) if not DISALLOWED_DISCOVERY_SOURCES_RE.search(s)]
        independent_sources = len(clean_sources)
        if independent_sources >= 2 and clustered_evidence:
            google_ok, google_match = True, clustered_evidence
        else:
            google_ok, google_match = google_news_cross_check(
                title=c["title"], body=c["conductingBody"], category=c["category"],
                discovered_on=clean_sources or c["discoveredOn"], now_ist=now_ist, query_cache=google_query_cache,
            )

        if (official_notice_matched and google_ok) or (official_live and independent_sources >= 2 and google_ok):
            tier = "TRIPLE_VERIFIED"
        elif (
            (official_direct and official_live)
            or (official_live and google_ok)
            or (official_live and independent_sources >= 2)
        ):
            tier = "DOUBLE_VERIFIED"
        else:
            tier = "UNVERIFIED_HELD"

        if tier == "UNVERIFIED_HELD":
            held_unverified += 1
            continue

        c["discoveredOn"] = c["discoveredOn"][:4]
        c["googleCrossChecked"] = google_ok
        c["googleEvidenceTitle"] = google_match[:120] if google_match else ""
        c["officialPortalLive"] = official_live
        c["officialNoticeMatched"] = official_notice_matched
        c["officialTlsWarning"] = bool(probe.get("tlsWarning"))
        c["verificationStatus"] = tier
        c["checkedAt"] = ist_str
        c["summary"] = (
            f"{c['conductingBody']} · {c['category']} ({tier.replace('_', ' ').title()}). "
            f"Verify directly on {c['officialDomain']}."
        )
        verified_items.append(c)

    if deferred:
        warnings.append(f"Time budget reached: {deferred} candidate(s) deferred to the next run.")

    # 6. Merge with the previous feed so identity/dates are stable and outages never shrink it
    stamp = _iso_z(now_utc)
    final: list[dict[str, Any]] = []
    new_keys: set[str] = set()
    for c in verified_items:
        key = c.pop("_ckey")
        new_keys.add(key)
        prev = prev_by_key.get(key)
        if prev and prev.get("id"):
            c["id"] = prev["id"]
        first = _parse_iso(prev.get("firstSeenAt")) if prev else None
        if first is None and prev:
            first = _parse_iso(str(prev.get("published_at") or "") + "T00:00:00+05:30")
        first = first or now_utc
        c["firstSeenAt"] = _iso_z(first)
        c["published_at"] = first.astimezone(IST_TZ).strftime("%Y-%m-%d")
        c["lastVerifiedAt"] = stamp
        c["carried"] = False
        final.append(c)

    carried = 0
    ttl = dt.timedelta(days=ITEM_TTL_DAYS)
    for key, prev in prev_by_key.items():
        if key in new_keys or prev.get("verificationStatus") == "UNVERIFIED_HELD":
            continue
        prev_title = str(prev.get("title") or "")
        if REJECT_HEADLINE_RE.search(prev_title):
            continue
        prev_sources = [str(s) for s in (prev.get("discoveredOn") or [])]
        if prev_sources and all(DISALLOWED_DISCOVERY_SOURCES_RE.search(s) for s in prev_sources):
            continue
        last_verified = _parse_iso(prev.get("lastVerifiedAt")) or prev_generated
        if now_utc - last_verified > ttl:
            continue
        kept = dict(prev)
        kept["carried"] = True
        kept["lastVerifiedAt"] = _iso_z(last_verified)
        first = _parse_iso(prev.get("firstSeenAt")) or _parse_iso(str(prev.get("published_at") or "") + "T00:00:00+05:30") or last_verified
        kept["firstSeenAt"] = _iso_z(first)
        kept.setdefault("published_at", first.astimezone(IST_TZ).strftime("%Y-%m-%d"))
        final.append(kept)
        carried += 1

    tier_rank = {"TRIPLE_VERIFIED": 0, "DOUBLE_VERIFIED": 1}
    final.sort(key=lambda x: (
        -(_parse_iso(x.get("firstSeenAt")) or now_utc).timestamp() // 86400,  # newest day first
        tier_rank.get(x.get("verificationStatus"), 9),
        0 if x.get("officialNoticeMatched") else 1,
        str(x.get("id")),
    ))
    final = final[:MAX_FEED_ITEMS]
    preserved_previous = bool(carried) and not verified_items
    if preserved_previous:
        warnings.append("No story passed strict verification this run; showing previously verified stories.")

    # 7. Audit official URLs (reused for up to 6 h between full audits: ~50 extra probes per run is wasteful)
    prev_audit = previous.get("boardAudit") if isinstance(previous.get("boardAudit"), dict) else None
    audit_at = _parse_iso(prev_audit.get("auditedAt")) if prev_audit else None
    need_audit = audit or prev_audit is None or audit_at is None or (now_utc - audit_at) >= dt.timedelta(hours=6)
    if need_audit and time.monotonic() < deadline:
        web_audit_urls, android_audit_urls = collect_audit_urls()
        android_audit_urls = android_audit_urls[:40]
        todo = [u for u in dict.fromkeys(web_audit_urls + android_audit_urls) if u not in portal_probe_cache]
        if todo:
            with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, workers)) as pool:
                for u, result in zip(todo, pool.map(lambda x: probe_url(x, timeout=6), todo)):
                    portal_probe_cache[u] = result
        failed_urls: list[dict[str, Any]] = []
        tls_warnings: list[str] = []
        board_live = 0
        for u in web_audit_urls:
            res = portal_probe_cache[u]
            if res["live"]:
                board_live += 1
                if res.get("tlsWarning"):
                    tls_warnings.append(u)
            else:
                failed_urls.append({"url": u, "status": res.get("status"), "error": res.get("error", "")})
        android_live = 0
        for u in android_audit_urls:
            res = portal_probe_cache[u]
            if res["live"]:
                android_live += 1
                if res.get("tlsWarning") and u not in tls_warnings:
                    tls_warnings.append(u)
        board_audit = {
            "auditedAt": stamp,
            "officialUrlsChecked": len(web_audit_urls),
            "officialUrlsLive": board_live,
            "androidCatalogUrlsChecked": len(android_audit_urls),
            "androidCatalogUrlsLive": android_live,
            "tlsWarningCount": len(tls_warnings),
            "failedUrls": failed_urls[:15],
        }
    else:
        board_audit = prev_audit or {"auditedAt": None, "officialUrlsChecked": 0, "officialUrlsLive": 0,
                                     "androidCatalogUrlsChecked": 0, "androidCatalogUrlsLive": 0,
                                     "tlsWarningCount": 0, "failedUrls": []}

    content_hash = hashlib.sha256(
        json.dumps([(i.get("id"), i.get("verificationStatus"), i.get("officialUrl")) for i in final], sort_keys=True).encode("utf-8")
    ).hexdigest()[:16]

    return {
        "schemaVersion": 2,
        "generatedAt": stamp,
        "lastCheckedIst": ist_str,
        "contentHash": content_hash,
        "preservedPreviousFeed": preserved_previous,
        "protocol": (
            "Strict 3-Step Verification: Official feeds (UPSC/SSC) + 14-day Google News India RSS + "
            "Adda247/Testbook discovery -> Non-circular exam-token corroboration -> Official portal & notice check"
        ),
        "disclaimer": (
            "Third-party sources are used only as discovery signals. JobDedo rejects speculative or "
            "circular matches, verifies headlines against independent Google News and official domains, "
            "and links strictly to the conducting body's official portal. Always confirm final dates on "
            "the official website."
        ),
        "discoveryHealth": source_health,
        "verificationStats": {
            "candidatesEvaluated": len(ranked_candidates),
            "publishedCount": len(final),
            "newlyVerified": len(verified_items),
            "carriedForward": carried,
            "heldUnverified": held_unverified,
        },
        "boardAudit": board_audit,
        "warnings": warnings[:10],
        "items": final,
    }


def main() -> None:
    """Standalone entry point (kept for local use). CI uses scripts/refresh_data.py instead."""
    previous = load_previous_payload()
    payload = build_payload(previous)
    ANDROID_OUT.parent.mkdir(parents=True, exist_ok=True)
    WEB_OUT.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(payload, indent=2, ensure_ascii=False) + "\n"
    ANDROID_OUT.write_text(text, encoding="utf-8")
    WEB_OUT.write_text(text, encoding="utf-8")
    stats = payload["verificationStats"]
    print(f"Wrote {stats['publishedCount']} items ({stats['newlyVerified']} new/re-verified, {stats['carriedForward']} carried, "
          f"{stats['heldUnverified']} held) -> {WEB_OUT.name} ({payload['lastCheckedIst']}).")
    print(f"Discovery health: {payload['discoveryHealth']}")


if __name__ == "__main__":
    main()
