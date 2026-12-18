import datetime as dt

import pytest

from pipeline.dates import extract_dates, first_date, in_window

D = dt.date
TODAY = D(2026, 12, 15)


def one(text):
    found = extract_dates(text)
    assert len(found) == 1, (text, found)
    return found[0]


@pytest.mark.parametrize(
    "text,expected",
    [
        ("14/12/2026", D(2026, 12, 14)),
        ("14-12-2026", D(2026, 12, 14)),
        ("14.12.2026", D(2026, 12, 14)),
        ("04-05-2026", D(2026, 5, 4)),  # day-first: 4 May, never April 5
        ("04/05/2026", D(2026, 5, 4)),
        ("1/2/2027", D(2027, 2, 1)),
        ("14th Dec 2026", D(2026, 12, 14)),
        ("14 December 2026", D(2026, 12, 14)),
        ("1st January, 2027", D(2027, 1, 1)),
        ("22nd Feb 2027", D(2027, 2, 22)),
        ("3rd March 2027", D(2027, 3, 3)),
        ("14-Dec-2026", D(2026, 12, 14)),
        ("14 DEC 2026", D(2026, 12, 14)),
        ("Dec 14, 2026", D(2026, 12, 14)),
        ("December 14 2026", D(2026, 12, 14)),
        ("Sept 9, 2026", D(2026, 9, 9)),
        ("2026-12-14", D(2026, 12, 14)),
        ("१४/१२/२०२६", D(2026, 12, 14)),  # Devanagari digits
        ("14 Dec 2026 (Monday)", D(2026, 12, 14)),
        ("Last date to apply: 15.01.2027", D(2027, 1, 15)),
        ("29/02/2028", D(2028, 2, 29)),  # valid leap day
    ],
)
def test_single_dates(text, expected):
    f = one(text)
    assert f.start == expected and f.precision == "day"


@pytest.mark.parametrize(
    "text",
    [
        "31/02/2026",  # invalid day
        "29/02/2027",  # not a leap year
        "12/13/2026",  # month 13: proves there is no mm/dd fallback
        "00/12/2026",
        "32/01/2026",
        "01/01/26",  # two-digit year is never guessed
        "To be announced",
        "will be notified shortly",
        "version 2026.12.14.1",
        "Advt. No. 12/2026",
        "Call 011-23385271",
        "",
    ],
)
def test_nothing_is_invented(text):
    assert extract_dates(text) == []


def test_range_same_month():
    f = one("Exam from 14-18 December 2026")
    assert (f.start, f.end, f.precision) == (D(2026, 12, 14), D(2026, 12, 18), "range")


def test_range_with_ordinals_and_to():
    f = one("14th to 18th Dec, 2026")
    assert (f.start, f.end) == (D(2026, 12, 14), D(2026, 12, 18))


def test_range_crossing_months_in_same_year():
    f = one("28 Nov - 2 Dec 2026")
    assert (f.start, f.end) == (D(2026, 11, 28), D(2026, 12, 2))


def test_range_crossing_the_new_year():
    f = one("28 Dec - 2 Jan 2027")
    assert (f.start, f.end) == (D(2026, 12, 28), D(2027, 1, 2))


def test_two_full_dates_range():
    f = one("28 December 2026 to 2 January 2027")
    assert (f.start, f.end) == (D(2026, 12, 28), D(2027, 1, 2))


def test_reversed_range_is_rejected():
    assert extract_dates("18-14 December 2026") == []


def test_month_only_is_month_precision_never_a_day():
    f = one("February 2027")
    assert f.precision == "month" and f.month == (2027, 2) and f.start is None


def test_tentative_is_flagged():
    assert one("Exam expected in February 2027").tentative is True
    assert one("Exam on 14/12/2026").tentative is False
    assert one("Tentative date: 14/12/2026").tentative is True


def test_multiple_dates_keep_order():
    found = extract_dates("Apply 01/12/2026 to 20/12/2026; exam on 15 Feb 2027")
    assert [f.start for f in found] == [D(2026, 12, 1), D(2026, 12, 20), D(2027, 2, 15)]


def test_extended_deadline_lists_both_dates():
    found = extract_dates("Last date: 15.01.2027 (extended from 05.01.2027)")
    assert [f.start for f in found] == [D(2027, 1, 15), D(2027, 1, 5)]


def test_year_alone_is_not_a_date():
    assert extract_dates("Recruitment 2026 notification") == []


def test_month_name_inside_words_is_ignored():
    assert extract_dates("Marching band 2026 and Mayor 2026") == []


def test_in_window_boundaries():
    assert in_window(one("14/12/2026"), TODAY)
    assert not in_window(one("10/01/2025"), TODAY)  # more than 400 days old
    assert in_window(one("01/12/2025"), TODAY)
    assert not in_window(one("14/12/2030"), TODAY)  # more than 800 days ahead
    assert in_window(one("February 2027"), TODAY)


def test_first_date_skips_out_of_window_values():
    f = first_date("Reissued from 10/01/2025; exam 20/01/2027", TODAY)
    assert f is not None and f.start == D(2027, 1, 20)
    assert first_date("no date here", TODAY) is None
