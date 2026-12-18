"""Detail pass: read a notice's OWN page / PDF so dates can be justified from the document itself (plan 9.4/9.6).

A date read from the body of a tier-1, official-domain, strict-TLS document is 'official'. Anything ambiguous is dropped
(never guessed). PDF parsing runs in a resource-limited subprocess because PDFs are untrusted input.
"""
from __future__ import annotations

import re
import subprocess
import sys
import html as _html_mod
from dataclasses import dataclass, field
from datetime import date

try:
    from bs4 import BeautifulSoup  # type: ignore
except ImportError:  # pragma: no cover
    BeautifulSoup = None  # type: ignore

from .docdates import check_order, date_confidence, extract_dates, in_window, infer_stage
from .fetcher import FetchResult

MAX_TEXT = 200_000
PDF_PAGES = 14
PDF_TIMEOUT = 20
TRUSTED_STAGES = {"application_start", "application_end", "exam", "admit_card", "result", "answer_key"}
MULTI_OK = {"exam"}  # CBT exams legitimately span several days
FEE_CUE = re.compile(r"\b(fee|fees|payment|challan|refund|demand draft|dd\b)", re.I)
AS_ON_CUE = re.compile(r"\b(age|as on|as of|date of birth|dob|cut-?off date|relaxation)\b", re.I)
# A document/reference date ("notice dated 16/12/2026", "Visible upto: 18/12/2026") is never an event date.
REFERENCE_DATE_CUE = re.compile(
    r"\b(?:dated|dtd|uploaded\s+(?:date|on)|visible\s+up\s*to|last\s+updated|updated\s+on|issued\s+on|"
    r"w\.e\.f|with\s+effect\s+from|memo\s+no|letter\s+no|press\s+release|vide)\b",
    re.I,
)
# A single notice has a handful of dates; a listing/calendar page has dozens and must not be attributed to one notice.
MAX_DOCUMENT_DATES = 12

_PDF_SCRIPT = r"""
import sys, io, re, zlib, resource
resource.setrlimit(resource.RLIMIT_AS, (768 * 1024 * 1024, 768 * 1024 * 1024))
resource.setrlimit(resource.RLIMIT_CPU, (%(cpu)d, %(cpu)d))
data = sys.stdin.buffer.read()

def _fallback_extract(raw_bytes: bytes, max_pages: int, max_chars: int) -> str:
    def _decode_pdf_str(b: bytes) -> str:
        b = (b.replace(b"\\(", b"(").replace(b"\\)", b")")
              .replace(b"\\\\", b"\\").replace(b"\\n", b"\n")
              .replace(b"\\r", b" ").replace(b"\\t", b" "))
        if b.startswith(b"\xfe\xff"):
            return b[2:].decode("utf-16-be", errors="ignore")
        return b.decode("latin-1", errors="ignore")

    out = []
    total = 0
    streams = 0
    for m in re.finditer(rb"stream\r?\n(.*?)\r?\n?endstream", raw_bytes, re.S):
        streams += 1
        if streams > max_pages * 12:
            break
        chunk = m.group(1)
        try:
            dec = zlib.decompress(chunk)
        except Exception:
            dec = chunk
        if b"BT" not in dec and b"Tj" not in dec and b"TJ" not in dec:
            continue
        lines = []
        for blk in re.finditer(rb"BT\b(.*?)\bET", dec, re.S):
            body = blk.group(1)
            # Tokenize TJ arrays [...]TJ and literal strings (...)Tj
            buf = []
            for tok in re.finditer(rb"\[(.*?)\]\s*TJ|\(([^()\\]*(?:\\.[^()\\]*)*)\)\s*Tj|Td|TD|T\*", body, re.S):
                arr, lit = tok.group(1), tok.group(2)
                if arr is not None:
                    piece = []
                    for sub in re.finditer(rb"\(([^()\\]*(?:\\.[^()\\]*)*)\)|(-?\d+(?:\.\d+)?)", arr, re.S):
                        if sub.group(1) is not None:
                            piece.append(_decode_pdf_str(sub.group(1)))
                        elif float(sub.group(2)) <= -140:
                            piece.append(" ")
                    buf.append("".join(piece))
                elif lit is not None:
                    buf.append(_decode_pdf_str(lit))
                else:
                    buf.append(" ")
            line = re.sub(r"[ \t]+", " ", "".join(buf)).strip()
            if line:
                lines.append(line)
        if lines:
            joined = "\n".join(lines)
            out.append(joined)
            total += len(joined)
            if total >= max_chars:
                break
    return "\n".join(out)[:max_chars]

try:
    from pypdf import PdfReader
    try:
        r = PdfReader(io.BytesIO(data), strict=False)
        if r.is_encrypted:
            sys.exit(3)
        out = []
        for i, page in enumerate(r.pages):
            if i >= %(pages)d:
                break
            out.append(page.extract_text() or "")
        sys.stdout.write("\n".join(out)[:%(maxtext)d])
    except Exception:
        sys.exit(4)
except ImportError:
    sys.stdout.write(_fallback_extract(data, %(pages)d, %(maxtext)d))
""" % {"cpu": PDF_TIMEOUT, "pages": PDF_PAGES, "maxtext": MAX_TEXT}


def pdf_text(data: bytes, timeout: int = PDF_TIMEOUT + 5) -> str:
    try:
        p = subprocess.run([sys.executable, "-I", "-c", _PDF_SCRIPT], input=data, capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        return ""
    return p.stdout.decode("utf-8", errors="replace") if p.returncode == 0 else ""


def body_text(res: FetchResult) -> tuple[str, str]:
    """-> (text, kind) where kind is 'pdf' | 'html' | 'none'."""
    ctype = (res.headers.get("Content-Type") or res.headers.get("content-type") or "").lower()
    if res.content[:5] == b"%PDF-" or "pdf" in ctype:
        return pdf_text(res.content), "pdf"
    if res.text:
        if BeautifulSoup is not None:
            soup = BeautifulSoup(res.text, "html.parser")
            for t in soup(["script", "style", "noscript", "template", "nav", "header", "footer"]):
                t.decompose()
            return re.sub(r"[ \t\u00a0]+", " ", soup.get_text("\n"))[:MAX_TEXT], "html"
        cleaned = re.sub(r"<(script|style|noscript|template|nav|header|footer)\b[^>]*>[\s\S]*?</\1>", " ", res.text, flags=re.I)
        cleaned = re.sub(r"<[^>]+>", "\n", cleaned)
        return re.sub(r"[ \t\u00a0]+", " ", _html_mod.unescape(cleaned))[:MAX_TEXT], "html"
    return "", "none"


@dataclass
class DetailDate:
    stage: str
    date: str
    confidence: str
    note: str


@dataclass
class DetailInfo:
    ok: bool = False
    kind: str = "none"
    dates: list[DetailDate] = field(default_factory=list)
    ambiguous: list[str] = field(default_factory=list)
    vacancies: str | None = None
    advt_no: str | None = None
    change_cue: bool = False  # the document says it revises / extends / postpones something
    error: str | None = None


CHANGE_CUE = re.compile(r"\b(extended|extension of|postponed|rescheduled|revised|corrigendum|addendum|re-?opened)\b", re.I)
VAC = re.compile(r"\b(\d{1,3}(?:,\d{3})+|\d{1,6})\s*(?:\(\w[\w\s-]*\)\s*)?(?:vacanc(?:y|ies)|posts?)\b", re.I)
ADVT = re.compile(r"\b(?:advt|advertisement|notification|recruitment)\.?\s*(?:no\.?|number)\s*[:.\-]?\s*([A-Z0-9][A-Z0-9/\-.]{3,30})", re.I)


def _single(rx: re.Pattern[str], text: str, fmt) -> str | None:
    vals = {m.group(1).strip().rstrip(".") for m in rx.finditer(text[:20_000])}
    return fmt(next(iter(vals))) if len(vals) == 1 else None


def analyze(text: str, kind: str, *, tier: int, strict_tls: bool, official_domain: bool, today: date) -> DetailInfo:
    info = DetailInfo(ok=bool(text.strip()), kind=kind)
    if not info.ok:
        info.error = "no extractable text (scanned image PDF or empty page)"
        return info
    info.change_cue = bool(CHANGE_CUE.search(text[:4000]))
    info.vacancies = _single(VAC, text, lambda v: f"{v} Posts")
    info.advt_no = _single(ADVT, text, lambda v: v)
    ex = extract_dates(text)
    all_day_dates = [pd for pd in ex.live if pd.precision == "day"]
    if len(all_day_dates) > MAX_DOCUMENT_DATES:
        # Index/listing/calendar pages mix many notices or exams (including old years); any date taken from them
        # would be misattributed to one notice.
        info.ambiguous.append(f"listing or calendar page ({len(all_day_dates)} dates); all dates dropped")
        return info
    by_stage: dict[str, dict[str, DetailDate]] = {}
    for pd in all_day_dates:
        if not in_window(pd.date, today):
            continue
        stage = infer_stage(text, pd.span)
        if stage not in TRUSTED_STAGES:
            continue
        near = re.split(r"[.;\n]\s", text[max(0, pd.span[0] - 60): pd.span[0]])[-1]  # only the clause this date sits in
        if REFERENCE_DATE_CUE.search(near):
            continue  # "dated 16/12/2026", "Visible upto: ..." = document metadata, not an event date
        if FEE_CUE.search(near) and stage in ("application_end", "application_start"):
            continue  # "last date for fee payment" is not the application deadline
        if AS_ON_CUE.search(near) and stage in ("exam", "result"):
            continue  # "age as on ..." / cut-off dates are not event dates
        conf = date_confidence(tier=tier, strict_tls=strict_tls, official_domain=official_domain, found_in="body", tentative=pd.tentative)
        note = re.sub(r"\s+", " ", text[max(0, pd.span[0] - 60): pd.span[1] + 10]).strip()[:200]
        by_stage.setdefault(stage, {})[pd.date] = DetailDate(stage, pd.date, conf, f"From the notice text: \u201c...{note}\u201d")
        if pd.end:  # a range is two dated facts: first and last day
            by_stage[stage][pd.end] = DetailDate(stage, pd.end, conf, f"From the notice text: \u201c...{note}\u201d")
    for stage, ds in by_stage.items():
        if len(ds) > 1 and stage not in MULTI_OK:
            info.ambiguous.append(f"{stage}: {sorted(ds)}")  # conflicting dates for a single-valued stage: publish none
            continue
        info.dates.extend(sorted(ds.values(), key=lambda d: d.date)[:8])
    if info.dates and not check_order([(d.stage, d.date) for d in info.dates]):
        info.ambiguous.append("stage order violated; all dates dropped")
        info.dates = []
    return info
