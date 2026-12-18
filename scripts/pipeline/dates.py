"""Date extraction for Indian notices.

Rules (see JOBDEDO_BACKEND_PLAN.md section 9.4):

1. India is DAY-FIRST: 04/05/2026 is 4 May 2026. We never fall back to month-first.
2. Month names, abbreviations, ordinals and Devanagari/Arabic-Indic digits are understood.
3. Ranges ("14-18 Dec 2026", "28 Dec 2026 to 2 Jan 2027") give a start and an end date.
4. Two-digit years are NEVER guessed — such strings simply do not match.
5. Month-only text ("February 2027") is month precision, never shown as an exact day.
6. Calendar-invalid dates (31/02/2026, 29/02/2027) are dropped, never "corrected".
7. Sanity window: older than 400 days or later than 800 days from today is rejected by ``in_window``.
"""
from __future__ import annotations

import dataclasses
import datetime as dt
import re

_DIGIT_MAP = {ord(c): str(i) for i, c in enumerate("०१२३४५६७८९")}
_DIGIT_MAP.update({ord(c): str(i) for i, c in enumerate("٠١٢٣٤٥٦٧٨٩")})

_MONTHS = {
    "jan": 1, "january": 1, "feb": 2, "february": 2, "mar": 3, "march": 3, "apr": 4, "april": 4,
    "may": 5, "jun": 6, "june": 6, "jul": 7, "july": 7, "aug": 8, "august": 8,
    "sep": 9, "sept": 9, "september": 9, "oct": 10, "october": 10, "nov": 11, "november": 11,
    "dec": 12, "december": 12,
}
_MONTH_RE = r"(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
_SEP = r"\s*(?:-|–|—|to|till|until)\s*"
_TENTATIVE_RE = re.compile(r"tentative|likely|expected|probable|proposed|tbc|subject to change", re.I)

WINDOW_PAST_DAYS = 400
WINDOW_FUTURE_DAYS = 800


@dataclasses.dataclass(frozen=True)
class FoundDate:
    start: dt.date | None
    end: dt.date | None = None
    month: tuple[int, int] | None = None  # (year, month) when only a month is known
    text: str = ""
    tentative: bool = False
    position: int = 0

    @property
    def precision(self) -> str:
        if self.month is not None:
            return "month"
        return "range" if self.end and self.end != self.start else "day"

    def anchor(self) -> dt.date | None:
        """A single date usable for ordering/windowing (month-only -> the 1st)."""
        if self.start:
            return self.start
        if self.month:
            return dt.date(self.month[0], self.month[1], 1)
        return None


def _safe_date(year: int, month: int, day: int) -> dt.date | None:
    try:
        return dt.date(year, month, day)
    except ValueError:
        return None


def _normalise(text: str) -> str:
    text = text.translate(_DIGIT_MAP)
    text = re.sub(r"(?<=\d)(?:st|nd|rd|th)\b", "", text, flags=re.I)
    text = re.sub(r"\s+", " ", text)
    return text


def _month_no(token: str) -> int:
    return _MONTHS[token.lower()]


def extract_dates(text: str) -> list[FoundDate]:
    """Return every valid date/range/month found in ``text`` in order of appearance."""
    if not text:
        return []
    work = _normalise(text)
    found: list[FoundDate] = []

    def blank(match: re.Match) -> None:
        nonlocal work
        work = work[: match.start()] + "\x00" * (match.end() - match.start()) + work[match.end():]

    def add(match: re.Match, start, end=None, month=None) -> None:
        context = work[max(0, match.start() - 30): match.end() + 30]
        found.append(
            FoundDate(start=start, end=end, month=month, text=match.group(0).strip(),
                      tentative=bool(_TENTATIVE_RE.search(context)), position=match.start())
        )
        blank(match)

    # a) "14 Dec 2026 to 2 Jan 2027" (two full dates)
    pat_full_range = re.compile(rf"(?<!\d)(\d{{1,2}})\s*(?:of\s+)?{_MONTH_RE}[,.]?\s+(\d{{4}}){_SEP}(\d{{1,2}})\s*(?:of\s+)?{_MONTH_RE}[,.]?\s+(\d{{4}})(?!\d)", re.I)
    for m in list(pat_full_range.finditer(work)):
        a = _safe_date(int(m.group(3)), _month_no(m.group(2)), int(m.group(1)))
        b = _safe_date(int(m.group(6)), _month_no(m.group(5)), int(m.group(4)))
        if a and b and a <= b:
            add(m, a, b)
        else:
            blank(m)  # malformed range: drop it entirely instead of salvaging half of it
    # b) "28 Dec - 2 Jan 2027" (month change, year only at the end)
    pat_cross_month = re.compile(rf"(?<!\d)(\d{{1,2}})\s*{_MONTH_RE}{_SEP}(\d{{1,2}})\s*{_MONTH_RE}[,.]?\s+(\d{{4}})(?!\d)", re.I)
    for m in list(pat_cross_month.finditer(work)):
        end_year = int(m.group(5))
        end = _safe_date(end_year, _month_no(m.group(4)), int(m.group(3)))
        start_year = end_year - 1 if _month_no(m.group(2)) > _month_no(m.group(4)) else end_year
        start = _safe_date(start_year, _month_no(m.group(2)), int(m.group(1)))
        if start and end and start <= end:
            add(m, start, end)
        else:
            blank(m)
    # c) "14-18 Dec 2026", "14th to 18th December, 2026"
    pat_day_range = re.compile(rf"(?<![\d/.])(\d{{1,2}}){_SEP}(\d{{1,2}})\s*(?:of\s+)?{_MONTH_RE}[,.]?\s+(\d{{4}})(?!\d)", re.I)
    for m in list(pat_day_range.finditer(work)):
        month, year = _month_no(m.group(3)), int(m.group(4))
        a, b = _safe_date(year, month, int(m.group(1))), _safe_date(year, month, int(m.group(2)))
        if a and b and a <= b:
            add(m, a, b)
        else:
            blank(m)
    # d) "14 Dec 2026", "14-Dec-2026", "14th December, 2026"
    pat_dmy = re.compile(rf"(?<![\d/.])(\d{{1,2}})\s*[-/.]?\s*(?:of\s+)?{_MONTH_RE}[-/.,]?\s*(\d{{4}})(?!\d)", re.I)
    for m in list(pat_dmy.finditer(work)):
        d = _safe_date(int(m.group(3)), _month_no(m.group(2)), int(m.group(1)))
        if d:
            add(m, d)
    # e) "Dec 14, 2026"
    pat_mdy = re.compile(rf"(?<![A-Za-z]){_MONTH_RE}\.?\s+(\d{{1,2}})\s*,?\s+(\d{{4}})(?!\d)", re.I)
    for m in list(pat_mdy.finditer(work)):
        d = _safe_date(int(m.group(3)), _month_no(m.group(1)), int(m.group(2)))
        if d:
            add(m, d)
    # f) ISO 2026-12-14
    pat_iso = re.compile(r"(?<![\d/.-])(\d{4})-(\d{2})-(\d{2})(?![\d-])")
    for m in list(pat_iso.finditer(work)):
        d = _safe_date(int(m.group(1)), int(m.group(2)), int(m.group(3)))
        if d:
            add(m, d)
    # g) numeric DAY-FIRST: 14/12/2026, 14-12-2026, 14.12.2026
    pat_num = re.compile(r"(?<![\d/.-])(\d{1,2})([/\-.])(\d{1,2})\2(\d{4})(?![\d/])")
    for m in list(pat_num.finditer(work)):
        d = _safe_date(int(m.group(4)), int(m.group(3)), int(m.group(1)))
        if d:
            add(m, d)
    # h) month + year only: "February 2027"
    pat_my = re.compile(rf"(?<![A-Za-z\d]){_MONTH_RE}[,.]?\s+(\d{{4}})(?!\d)", re.I)
    for m in list(pat_my.finditer(work)):
        add(m, None, None, (int(m.group(2)), _month_no(m.group(1))))

    found.sort(key=lambda f: f.position)
    return found


def in_window(found: FoundDate, today: dt.date) -> bool:
    anchor = found.anchor()
    if anchor is None:
        return False
    return today - dt.timedelta(days=WINDOW_PAST_DAYS) <= anchor <= today + dt.timedelta(days=WINDOW_FUTURE_DAYS)


def first_date(text: str, today: dt.date) -> FoundDate | None:
    for item in extract_dates(text):
        if in_window(item, today):
            return item
    return None
