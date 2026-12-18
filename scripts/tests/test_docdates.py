"""AC-3.3: >= 40 table-test cases for the date parser, incl. dd/mm ambiguity, ordinals, month names, ranges, TBA, Devanagari."""
from datetime import date

import pytest

from pipeline.docdates import check_order, date_confidence, extract_dates, in_window, infer_stage

TODAY = date(2026, 12, 15)


def live(text):
    return [(d.date, d.end, d.precision) for d in extract_dates(text).live]


@pytest.mark.parametrize("text,expected", [
    ("14/12/2026", [("2026-12-14", None, "day")]),
    ("04-05-2026", [("2026-05-04", None, "day")]),            # day-first, NOT April 5
    ("04.05.2026", [("2026-05-04", None, "day")]),
    ("1/2/2027", [("2027-02-01", None, "day")]),
    ("14th Dec 2026", [("2026-12-14", None, "day")]),
    ("14 December 2026", [("2026-12-14", None, "day")]),
    ("1st January 2027", [("2027-01-01", None, "day")]),
    ("2nd Feb, 2027", [("2027-02-02", None, "day")]),
    ("3rd of March 2027", [("2027-03-03", None, "day")]),
    ("22nd Sept 2027", [("2027-09-22", None, "day")]),
    ("Dec 14, 2026", [("2026-12-14", None, "day")]),
    ("December 14th, 2026", [("2026-12-14", None, "day")]),
    ("14–18 December 2026", [("2026-12-14", "2026-12-18", "day")]),
    ("14-18 Dec 2026", [("2026-12-14", "2026-12-18", "day")]),
    ("14th to 18th Dec, 2026", [("2026-12-14", "2026-12-18", "day")]),
    ("28 Nov to 3 Dec 2026", [("2026-11-28", "2026-12-03", "day")]),
    ("February 2027 (tentative)", [("2027-02-01", None, "month")]),
    ("Jan 2027", [("2027-01-01", None, "month")]),
    ("To be announced", []),
    ("exam date will be notified later", []),
    ("TBA", []),
    ("१४/१२/२०२६", [("2026-12-14", None, "day")]),
    ("१४ Dec २०२६", [("2026-12-14", None, "day")]),
    ("31/02/2026", []),                                        # invalid calendar date
    ("29/02/2027", []),                                        # not a leap year
    ("29/02/2028", [("2028-02-29", None, "day")]),             # leap year ok
    ("31/04/2027", []),
    ("01/01/26", []),                                          # two-digit year, no context
    ("01/01/26 for session 2026", [("2026-01-01", None, "day")]),  # four-digit context allows it
    ("12/13/2026", []),                                        # month 13: no mm/dd fallback
    ("00/12/2026", []),
    ("Last date: 15.01.2027 (extended from 05.01.2027)", [("2027-01-15", None, "day")]),
    ("Exam on 6, 7, 13, 14, 20 & 21 Feb 2027", [("2027-02-06", None, "day"), ("2027-02-07", None, "day"), ("2027-02-13", None, "day"), ("2027-02-14", None, "day"), ("2027-02-20", None, "day"), ("2027-02-21", None, "day")]),
    ("Exam on 6 and 7 March 2027", [("2027-03-06", None, "day"), ("2027-03-07", None, "day")]),
    ("Results by 19 Mar 2027", [("2027-03-19", None, "day")]),
    ("no dates here at all", []),
    ("Advt No. 12/2026 notification", []),                      # '12/2026' must not become a date
    ("Version 1.2.3 released", []),
    ("Apply from 01/01/2027 till 31/01/2027", [("2027-01-01", None, "day"), ("2027-01-31", None, "day")]),
    ("14 Dec 2026 and also 20 Dec 2026", [("2026-12-14", None, "day"), ("2026-12-20", None, "day")]),
    ("MAY 2027", [("2027-05-01", None, "month")]),
    ("Admit card from 5th May 2027", [("2027-05-05", None, "day")]),
])
def test_extract(text, expected):
    assert live(text) == expected


def test_extension_is_recorded_as_superseded():
    ex = extract_dates("Last date: 15.01.2027 (extended from 05.01.2027)")
    assert [d.date for d in ex.dates if d.superseded] == ["2027-01-05"]


def test_tba_flag():
    assert extract_dates("Exam date to be announced").tba
    assert not extract_dates("Exam on 14/12/2026").tba


def test_tentative_flag_and_month_precision():
    d = extract_dates("February 2027 (tentative)").live[0]
    assert d.tentative and d.precision == "month"
    assert not extract_dates("Exam on 14/12/2026").live[0].tentative


def test_rejections_are_reported_not_silent():
    assert extract_dates("31/02/2026").rejected == ["31/02/2026"]


@pytest.mark.parametrize("iso,ok", [("2026-12-15", True), ("2025-11-10", True), ("2025-01-10", False), ("2029-04-01", False), ("2028-12-31", True)])
def test_sanity_window(iso, ok):
    assert in_window(iso, TODAY) is ok


def test_ordering_rules():
    assert check_order([("application_start", "2027-01-01"), ("application_end", "2027-01-31"), ("exam", "2027-03-01")])
    assert not check_order([("application_start", "2027-02-01"), ("application_end", "2027-01-31")])
    assert not check_order([("application_end", "2027-04-01"), ("exam", "2027-03-01")])


@pytest.mark.parametrize("text,stage", [
    ("Last date to apply 15/01/2027", "application_end"),
    ("Closing date: 15/01/2027", "application_end"),
    ("Registration begins 01/01/2027", "application_start"),
    ("Admit card released 14/12/2026", "admit_card"),
    ("Answer key on 14/12/2026", "answer_key"),
    ("Result declared 14/12/2026", "result"),
    ("Examination will be held on 14/12/2026", "exam"),
    ("Interview scheduled 14/12/2026", "interview"),
    ("some random text 14/12/2026", None),
])
def test_stage_inference(text, stage):
    d = extract_dates(text).live[0]
    assert infer_stage(text, d.span) == stage


@pytest.mark.parametrize("kw,expected", [
    (dict(tier=1, strict_tls=True, official_domain=True, found_in="body", tentative=False), "official"),
    (dict(tier=1, strict_tls=True, official_domain=True, found_in="title", tentative=False), "reported"),   # date only in <title>
    (dict(tier=1, strict_tls=True, official_domain=True, found_in="listing", tentative=False), "reported"),
    (dict(tier=2, strict_tls=True, official_domain=True, found_in="body", tentative=False), "reported"),    # tier-2 never official
    (dict(tier=1, strict_tls=False, official_domain=True, found_in="body", tentative=False), "reported"),   # relaxed TLS capped
    (dict(tier=1, strict_tls=True, official_domain=False, found_in="body", tentative=False), "reported"),
    (dict(tier=1, strict_tls=True, official_domain=True, found_in="body", tentative=True), "expected"),
])
def test_confidence(kw, expected):
    assert date_confidence(**kw) == expected


# ---- regression: found by fuzzing (year 0000 raised ValueError out of the month-year pattern) ----



@pytest.mark.parametrize("text", ["Exam in December 0000 tentatively", "Notice dated Jan 0000", "1 :Dec 0000 \u0967\u096aLast date", "Dec 0000 and Feb 2027"])
def test_year_zero_never_raises(text):
    ex = extract_dates(text)  # must not raise
    assert all(d.date.startswith("0000") is False for d in ex.dates)


def test_year_zero_is_reported_as_rejected_and_real_dates_survive():
    ex = extract_dates("Dec 0000 and Feb 2027")
    assert "Dec 0000" in ex.rejected and [d.date for d in ex.dates] == ["2027-02-01"]
