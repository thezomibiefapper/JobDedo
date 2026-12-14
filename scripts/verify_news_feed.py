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
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import zlib
from typing import Any

try:
    from bs4 import BeautifulSoup  # type: ignore
except ImportError:
    BeautifulSoup = None

ROOT = pathlib.Path(__file__).resolve().parents[1]
ANDROID_OUT = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "news_feed.json"
ANDROID_CATALOG = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "catalog_v2.json"
WEB_OUT = ROOT / "website" / "src" / "data" / "news-feed.json"
BOARD_JSON = ROOT / "website" / "src" / "data" / "board.json"
NOTICES_JSON = ROOT / "website" / "src" / "data" / "notices.json"

UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/131.0.0.0 Safari/537.36"
)
STRICT_SSL_CTX = ssl.create_default_context()
RELAXED_GOV_SSL_CTX = ssl._create_unverified_context()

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
    r"exam\s+pattern|selection\s+process|job\s+profile|work\s+profile|contact\s+us|about\s+us|sitemap",
    re.I,
)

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
    "official", "portal", "website", "pdf", "date", "dates", "exam", "examination", "online",
    "apply", "today", "last", "tier", "phase", "stage", "paper", "card", "admit", "hall",
    "ticket", "call", "letter", "result", "results", "notification", "recruitment", "vacancy",
    "vacancies", "answer", "key", "score", "scorecard", "merit", "list", "post", "posts",
    "category", "wise", "marks", "roll", "number", "india", "indian", "board", "commission",
    "2024", "2025", "2026", "2027", "2028",
}

YEAR_RE = re.compile(r"\b(20\d{2})\b")


def is_gov_tls_fallback_allowed(url: str) -> bool:
    host = urllib.parse.urlparse(url).hostname or ""
    host = host.lower()
    return any(host.endswith(suf) for suf in GOV_TLS_FALLBACK_SUFFIXES)


def _decode_http_body(raw: bytes, content_encoding: str | None) -> str:
    enc = (content_encoding or "").lower()
    data = raw
    try:
        if "gzip" in enc or raw[:2] == b"\x1f\x8b":
            data = gzip.decompress(raw)
        elif "deflate" in enc:
            data = zlib.decompress(raw, -zlib.MAX_WBITS)
    except Exception:
        data = raw
    return data.decode("utf-8", errors="ignore")


def fetch_text(url: str, timeout: int = 12, accept: str = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8") -> tuple[str, bool]:
    """Fetch URL with gzip/deflate support. Returns (text, tls_warning)."""
    headers = {
        "User-Agent": UA,
        "Accept": accept,
        "Accept-Language": "en-IN,en-US;q=0.9,en;q=0.8",
        "Accept-Encoding": "gzip, deflate",
        "Cache-Control": "no-cache",
    }
    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout, context=STRICT_SSL_CTX) as resp:
            raw = resp.read(MAX_RESPONSE_BYTES)
            return _decode_http_body(raw, resp.headers.get("Content-Encoding")), False
    except urllib.error.URLError as exc:
        reason = getattr(exc, "reason", None)
        if isinstance(reason, ssl.SSLCertVerificationError) and is_gov_tls_fallback_allowed(url):
            with urllib.request.urlopen(req, timeout=timeout, context=RELAXED_GOV_SSL_CTX) as resp:
                raw = resp.read(MAX_RESPONSE_BYTES)
                return _decode_http_body(raw, resp.headers.get("Content-Encoding")), True
        raise


def probe_url(url: str, timeout: int = 8) -> dict[str, Any]:
    """Probe URL reachability cleanly; returns status metadata rather than swallowing errors."""
    last_error = ""
    last_status: int | None = None
    tls_warning = False

    for method in ("HEAD", "GET"):
        headers = {
            "User-Agent": UA,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Encoding": "gzip, deflate",
        }
        req = urllib.request.Request(url, method=method, headers=headers)
        for use_relaxed in (False, True):
            if use_relaxed and not is_gov_tls_fallback_allowed(url):
                continue
            ctx = RELAXED_GOV_SSL_CTX if use_relaxed else STRICT_SSL_CTX
            try:
                with urllib.request.urlopen(req, timeout=timeout, context=ctx) as resp:
                    status = int(resp.status)
                    last_status = status
                    if 200 <= status < 400:
                        snippet = ""
                        if method == "GET":
                            raw = resp.read(250_000)
                            snippet = _decode_http_body(raw, resp.headers.get("Content-Encoding"))
                        return {
                            "live": True,
                            "status": status,
                            "tlsWarning": use_relaxed,
                            "error": "",
                            "snippet": snippet,
                        }
            except urllib.error.HTTPError as exc:
                last_status = exc.code
                last_error = f"HTTP {exc.code}"
                # Some .gov.in servers reject HEAD with 403/405 but allow GET
                if method == "HEAD" and exc.code in (403, 405, 501):
                    break
                # 403 on GET may still indicate bot-shielded live portal vs dead host; record accurately
                break
            except urllib.error.URLError as exc:
                reason = getattr(exc, "reason", exc)
                if isinstance(reason, ssl.SSLCertVerificationError) and not use_relaxed and is_gov_tls_fallback_allowed(url):
                    tls_warning = True
                    continue
                last_error = str(reason)[:140]
                break
            except Exception as exc:
                last_error = str(exc)[:140]
                break

    return {
        "live": False,
        "status": last_status,
        "tlsWarning": tls_warning,
        "error": last_error or "Unreachable",
        "snippet": "",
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
        root = ET.fromstring(xml_text)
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
            root = ET.fromstring(xml_text)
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
    body_toks = normalize_exam_tokens(body)
    toks = normalize_exam_tokens(title) - body_toks
    years = YEAR_RE.findall(title)
    year_tag = years[-1] if years else ""
    code_toks: list[str] = []
    for group in CONFLICT_EXAM_GROUPS:
        code_toks.extend(sorted(toks & group))
    if code_toks:
        sig = "-".join(sorted(set(code_toks))[:4])
    else:
        sig = "-".join(sorted(toks)[:3])
    return f"{body.lower()}|{category.lower()}|{sig}|{year_tag}"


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
            root = ET.fromstring(xml_text)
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


def portal_snippet_matches_candidate(snippet: str, title: str, body: str) -> bool:
    if not snippet:
        return False
    cand_tokens = normalize_exam_tokens(title) - normalize_exam_tokens(body)
    if not cand_tokens:
        return False
    plain = re.sub(r"<[^>]+>", " ", snippet).lower()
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


def load_previous_items() -> list[dict[str, Any]]:
    for path in (ANDROID_OUT, WEB_OUT):
        if path.exists():
            try:
                prev = json.loads(path.read_text(encoding="utf-8"))
                items = prev.get("items")
                if isinstance(items, list) and items:
                    return items
            except Exception:
                continue
    return []


def main() -> None:
    now_ist = dt.datetime.now(dt.timezone(dt.timedelta(hours=5, minutes=30)))
    ist_str = now_ist.strftime("%d %b %Y, %H:%M IST")
    iso_date = now_ist.strftime("%Y-%m-%d")
    current_year = now_ist.year

    raw_items: list[dict[str, str]] = []
    warnings: list[str] = []

    # 1. Direct Official Feeds first
    official_items, source_health = fetch_official_direct_discoveries(current_year)
    raw_items.extend(official_items)

    # 2. Resilient 14-day Google News India multi-publisher discovery
    gnews_items, gnews_ok = fetch_google_news_discovery(current_year)
    source_health["Google News India RSS"] = gnews_ok
    raw_items.extend(gnews_items)

    # 3. Third-party discovery signals (Adda247 & Testbook — optional, non-fatal if blocked)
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
        try:
            page, _ = fetch_text(url, timeout=10)
            extracted = extract_headlines(page, name, current_year)
            if extracted:
                source_health[name] = True
                raw_items.extend(extracted)
        except Exception as exc:
            msg = f"{name} ({url}): {exc}"
            warnings.append(msg)
            print(f"[warn] {msg}")

    # 4. Cluster by (conductingBody, category, exam-code fingerprint) so multi-publisher reports merge cleanly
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
        slug_key = re.sub(r"[^a-z0-9]+", "-", item["title"].lower()).strip("-")[:48].strip("-")

        if ckey not in merged:
            merged[ckey] = {
                "id": slug_key,
                "title": item["title"],
                "category": category,
                "kind": category_to_android_kind(category),
                "conductingBody": body,
                "officialDomain": domain,
                "officialUrl": resolved_url,
                "official_url": resolved_url,
                "published_at": iso_date,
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

    # 5. Prioritize official-direct and multi-publisher clusters before probing
    ranked_candidates = sorted(
        merged.values(),
        key=lambda x: (0 if x.get("_officialDirect") else 1, -len(x["discoveredOn"]), x["id"]),
    )[:30]

    portal_probe_cache: dict[str, dict[str, Any]] = {}
    google_query_cache: dict[str, list[dict[str, str]]] = {}
    verified_items: list[dict[str, Any]] = []
    held_unverified = 0

    for c in ranked_candidates:
        url = c["officialUrl"]
        if url not in portal_probe_cache:
            portal_probe_cache[url] = probe_url(url, timeout=8)
        probe = portal_probe_cache[url]
        official_live = bool(probe["live"])
        official_direct = bool(c.pop("_officialDirect", False))
        clustered_evidence = str(c.pop("_corroboratingTitle", "") or "")
        official_notice_matched = official_direct or portal_snippet_matches_candidate(
            str(probe.get("snippet") or ""),
            c["title"],
            c["conductingBody"],
        )

        independent_sources = len(set(c["discoveredOn"]))
        if independent_sources >= 2 and clustered_evidence:
            google_ok, google_match = True, clustered_evidence
        else:
            google_ok, google_match = google_news_cross_check(
                title=c["title"],
                body=c["conductingBody"],
                category=c["category"],
                discovered_on=c["discoveredOn"],
                now_ist=now_ist,
                query_cache=google_query_cache,
            )

        if (official_notice_matched and google_ok) or (
            official_live and independent_sources >= 2 and google_ok
        ):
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

    # Sort deterministically: TRIPLE_VERIFIED -> officialNoticeMatched -> id
    tier_rank = {"TRIPLE_VERIFIED": 0, "DOUBLE_VERIFIED": 1}
    verified_items.sort(
        key=lambda x: (
            tier_rank.get(x["verificationStatus"], 9),
            0 if x.get("officialNoticeMatched") else 1,
            x["id"],
        )
    )

    # Non-destructive fallback: never wipe live feed on upstream outage
    preserved_previous = False
    if not verified_items:
        prev_items = load_previous_items()
        if prev_items:
            verified_items = prev_items
            preserved_previous = True
            warnings.append("Zero new verified items passed strict verification; preserved previous verified feed.")
            print("[warn] Zero verified items this run; preserving previous verified feed.")

    # 5. Audit official URLs from Website (board.json + notices.json) and Android (catalog_v2.json)
    web_audit_urls, android_audit_urls = collect_audit_urls()
    board_domains_checked = 0
    board_domains_live = 0
    android_domains_checked = 0
    android_domains_live = 0
    failed_urls: list[dict[str, Any]] = []
    tls_warnings: list[str] = []

    for u in web_audit_urls:
        board_domains_checked += 1
        if u not in portal_probe_cache:
            portal_probe_cache[u] = probe_url(u, timeout=6)
        res = portal_probe_cache[u]
        if res["live"]:
            board_domains_live += 1
            if res.get("tlsWarning"):
                tls_warnings.append(u)
        else:
            failed_urls.append({"url": u, "status": res.get("status"), "error": res.get("error", "")})

    # Sample/audit Android catalog URLs (reuse cache so shared URLs aren't hit twice)
    for u in android_audit_urls[:40]:
        android_domains_checked += 1
        if u not in portal_probe_cache:
            portal_probe_cache[u] = probe_url(u, timeout=5)
        res = portal_probe_cache[u]
        if res["live"]:
            android_domains_live += 1
            if res.get("tlsWarning") and u not in tls_warnings:
                tls_warnings.append(u)

    content_hash = hashlib.sha256(
        json.dumps(
            [(i.get("id"), i.get("verificationStatus"), i.get("officialUrl")) for i in verified_items],
            sort_keys=True,
        ).encode("utf-8")
    ).hexdigest()[:16]

    payload = {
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
            "publishedCount": len(verified_items),
            "heldUnverified": held_unverified,
        },
        "boardAudit": {
            "officialUrlsChecked": board_domains_checked,
            "officialUrlsLive": board_domains_live,
            "androidCatalogUrlsChecked": android_domains_checked,
            "androidCatalogUrlsLive": android_domains_live,
            "tlsWarningCount": len(tls_warnings),
            "failedUrls": failed_urls[:15],
        },
        "warnings": warnings[:10],
        "items": verified_items,
    }

    ANDROID_OUT.parent.mkdir(parents=True, exist_ok=True)
    WEB_OUT.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(payload, indent=2, ensure_ascii=False) + "\n"
    ANDROID_OUT.write_text(text, encoding="utf-8")
    WEB_OUT.write_text(text, encoding="utf-8")
    print(
        f"Wrote {len(verified_items)} verified items (held {held_unverified} unverified, "
        f"preserved_prev={preserved_previous}) to Android assets & {WEB_OUT.name} ({ist_str})."
    )
    print(
        f"Discovery health: {source_health} | Web board URLs live: {board_domains_live}/{board_domains_checked} | "
        f"Android catalog URLs live: {android_domains_live}/{android_domains_checked}"
    )


if __name__ == "__main__":
    main()
