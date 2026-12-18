"""Document date extraction with stage cues (ported from the Cloudflare-backend patch; plan 9.4). Conservative by design (R-3):
when a date cannot be justified it is dropped and the item is flagged for review; nothing is guessed.

India is DAY-FIRST. There is deliberately no mm/dd fallback.
"""
from __future__ import annotations

import re
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone

IST = timezone(timedelta(hours=5, minutes=30))
_DEV = str.maketrans("०१२३४५६७८९", "0123456789")
_MONTHS = {"jan": 1, "feb": 2, "mar": 3, "apr": 4, "may": 5, "jun": 6, "jul": 7, "aug": 8, "sep": 9, "oct": 10, "nov": 11, "dec": 12}

MON = r"(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
ORD = r"(?:st|nd|rd|th)?"
SEP = r"\s*(?:-|–|—|to)\s*"
_F = re.I

P_LIST = re.compile(rf"\b(?P<days>\d{{1,2}}{ORD}(?:\s*(?:,|&|and)\s*\d{{1,2}}{ORD})+)\s*(?:of\s+)?(?P<m>{MON})\b\.?,?\s*(?P<y>\d{{4}})\b", _F)
P_RANGE = re.compile(rf"\b(?P<d1>\d{{1,2}}){ORD}\s*(?:(?P<m1>{MON})\b\.?,?\s*)?{SEP}(?P<d2>\d{{1,2}}){ORD}\s*(?:of\s+)?(?P<m2>{MON})\b\.?,?\s*(?P<y>\d{{4}})\b", _F)
P_DMY_NAME = re.compile(rf"\b(?P<d>\d{{1,2}}){ORD}[\s,.-]*(?:of\s+)?(?P<m>{MON})\b\.?[\s,.-]*(?P<y>\d{{4}})\b", _F)
P_MDY_NAME = re.compile(rf"\b(?P<m>{MON})\b\.?\s+(?P<d>\d{{1,2}}){ORD},?\s+(?P<y>\d{{4}})\b", _F)
P_NUM = re.compile(r"(?<!\d)(?P<d>\d{1,2})[/\-.](?P<m>\d{1,2})[/\-.](?P<y>\d{4}|\d{2})(?!\d)")
P_MONTH_YEAR = re.compile(rf"\b(?P<m>{MON})\b\.?,?\s+(?P<y>\d{{4}})\b", _F)

TBA = re.compile(r"\bto be (?:announced|notified|declared|intimated|decided)\b|\btba\b|\bwill be (?:announced|notified|intimated)\b", _F)
TENTATIVE = re.compile(r"\b(?:tentative(?:ly)?|likely|expected|probable|proposed|approximate(?:ly)?)\b", _F)
SUPERSEDED_CUE = re.compile(r"(?:extended from|postponed from|rescheduled from|revised from|earlier|previously|instead of|in place of|was)\W{0,12}$", _F)

STAGE_RULES: list[tuple[str, re.Pattern[str]]] = [
    ("application_end", re.compile(r"last (?:date|day)|closing date|closes?\b|deadline|end date|apply (?:online )?(?:by|till|until)|last date to apply", _F)),
    ("application_start", re.compile(r"start(?:s|ing)? (?:of )?(?:online )?(?:application|registration)|apply(?:ing)? from|registration (?:begins?|starts?|opens?)|application (?:begins?|starts?|opens?)|opens? on|commencement of", _F)),
    ("admit_card", re.compile(r"admit card|hall ticket|e-?admit", _F)),
    ("answer_key", re.compile(r"answer key", _F)),
    ("result", re.compile(r"\bresults?\b|merit list|final selection", _F)),
    ("interview", re.compile(r"interview|personality test|document verification", _F)),
    ("exam", re.compile(r"\bexam(?:ination)?s?\b|\btest\b|\bcbt\b|prelims?|\bmains?\b|\bon\b", _F)),
    ("notification", re.compile(r"notification|notice|advertisement|\badvt\b", _F)),
]


@dataclass(frozen=True)
class ParsedDate:
    date: str  # ISO day (or first of month when precision == "month")
    end: str | None
    precision: str  # "day" | "month"
    tentative: bool
    span: tuple[int, int]
    superseded: bool = False


@dataclass
class Extraction:
    dates: list[ParsedDate]
    tba: bool
    rejected: list[str]

    @property
    def live(self) -> list[ParsedDate]:
        return [d for d in self.dates if not d.superseded]


def _month(s: str) -> int:
    return _MONTHS[s.lower()[:3]]


def _mk(y: int, m: int, d: int) -> date | None:
    try:
        return date(y, m, d)
    except ValueError:
        return None


def extract_dates(text: str) -> Extraction:
    text = text.translate(_DEV)
    consumed: list[tuple[int, int]] = []
    found: list[ParsedDate] = []
    rejected: list[str] = []
    four_digit_years = {int(y) for y in re.findall(r"\b(20\d{2})\b", text)}

    def free(sp: tuple[int, int]) -> bool:
        return all(sp[1] <= a or sp[0] >= b for a, b in consumed)

    def add(sp: tuple[int, int], start: date, end: date | None = None, precision: str = "day") -> None:
        win = text[max(0, sp[0] - 40): sp[1] + 40]
        before = text[max(0, sp[0] - 30): sp[0]]
        found.append(ParsedDate(start.isoformat(), end.isoformat() if end else None, precision, bool(TENTATIVE.search(win)), sp, bool(SUPERSEDED_CUE.search(before))))
        consumed.append(sp)

    for m in P_LIST.finditer(text):
        sp = m.span()
        if not free(sp):
            continue
        mon, y = _month(m["m"]), int(m["y"])
        days = [int(x) for x in re.findall(r"\d{1,2}", m["days"])]
        ds = [_mk(y, mon, d) for d in days]
        if any(d is None for d in ds):
            rejected.append(m.group(0))
            consumed.append(sp)
            continue
        consumed.append(sp)
        for d in ds:
            win = text[max(0, sp[0] - 40): sp[1] + 40]
            found.append(ParsedDate(d.isoformat(), None, "day", bool(TENTATIVE.search(win)), sp, False))  # type: ignore[union-attr]

    for m in P_RANGE.finditer(text):
        sp = m.span()
        if not free(sp):
            continue
        y = int(m["y"])
        m2 = _month(m["m2"])
        m1 = _month(m["m1"]) if m["m1"] else m2
        a, b = _mk(y, m1, int(m["d1"])), _mk(y, m2, int(m["d2"]))
        if a is None or b is None or a > b:
            rejected.append(m.group(0))
            consumed.append(sp)
            continue
        add(sp, a, b)

    for pat in (P_DMY_NAME, P_MDY_NAME):
        for m in pat.finditer(text):
            sp = m.span()
            if not free(sp):
                continue
            d = _mk(int(m["y"]), _month(m["m"]), int(m["d"]))
            if d is None:
                rejected.append(m.group(0))
                consumed.append(sp)
                continue
            add(sp, d)

    for m in P_NUM.finditer(text):
        sp = m.span()
        if not free(sp):
            continue
        dd, mm, yy = int(m["d"]), int(m["m"]), m["y"]
        if len(yy) == 2:
            full = [y for y in four_digit_years if y % 100 == int(yy)]
            if len(full) != 1:
                rejected.append(m.group(0))  # two-digit year without an unambiguous 4-digit context
                consumed.append(sp)
                continue
            year = full[0]
        else:
            year = int(yy)
        d = _mk(year, mm, dd)  # month 13 / 31-Feb / non-leap 29-Feb => None => reject (no mm/dd fallback)
        if d is None:
            rejected.append(m.group(0))
            consumed.append(sp)
            continue
        add(sp, d)

    for m in P_MONTH_YEAR.finditer(text):
        sp = m.span()
        if not free(sp):
            continue
        first = _mk(int(m["y"]), _month(m["m"]), 1)  # "Jan 0000" must not raise: year 0 is not a valid date
        if first is None:
            rejected.append(m.group(0))
            consumed.append(sp)
            continue
        add(sp, first, None, "month")

    found.sort(key=lambda p: p.span[0])
    tba = bool(TBA.search(text))
    return Extraction(found, tba, rejected)


def in_window(iso: str, today: date) -> bool:
    """Sanity window: reject dates older than 400 days or further than 800 days from today (IST)."""
    d = date.fromisoformat(iso)
    return -400 <= (d - today).days <= 800


def ist_today(now: datetime | None = None) -> date:
    return (now or datetime.now(timezone.utc)).astimezone(IST).date()


def infer_stage(text: str, span: tuple[int, int]) -> str | None:
    """Nearest stage keyword before the date (then a short look-ahead). None => the date is NOT published."""
    before = text[max(0, span[0] - 70): span[0]]
    after = text[span[1]: span[1] + 25]
    for window in (before, after):
        best: tuple[int, str] | None = None
        for stage, rx in STAGE_RULES:
            if stage == "exam" and window is before and re.search(r"\bon\b", window) and not re.search(r"exam|test|cbt|prelim|main", window, _F):
                continue
            for mm in rx.finditer(window):
                pos = mm.end() if window is before else -mm.start()
                if best is None or pos > best[0]:
                    best = (pos, stage)
        if best:
            return best[1]
    return None


def date_confidence(*, tier: int, strict_tls: bool, official_domain: bool, found_in: str, tentative: bool) -> str:
    """'official' only if: tier-1, official domain, date found in the item's own page/text (not a listing or title), strict TLS."""
    if tentative:
        return "expected"
    if tier == 1 and strict_tls and official_domain and found_in == "body":
        return "official"
    return "reported"


def check_order(dates: list[tuple[str, str]]) -> bool:
    """application_start <= application_end <= LAST exam (where those stages exist). Latest, not earliest: multi-session notices are real."""
    by: dict[str, list[str]] = {}
    for stage, d in dates:
        by.setdefault(stage, []).append(d)
    start = min(by.get("application_start", by.get("application_begin", [])), default=None)
    end = max(by.get("application_end", []), default=None)
    exam = max(by.get("exam", []), default=None)  # multi-session notices (JEE Main) have exams before the last application close
    if start and end and start > end:
        return False
    return not (end and exam and end > exam)
