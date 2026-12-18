from datetime import date

import pytest

from pipeline.detail import analyze, pdf_text
from pdfmaker import make_pdf

TODAY = date(2026, 12, 15)
KW = dict(tier=1, strict_tls=True, official_domain=True, today=TODAY)


def pdf(*lines): return pdf_text(make_pdf(list(lines)))


def test_real_pdf_roundtrip_through_sandboxed_subprocess():
    t = pdf("UPSC CDS (I) 2027 Notification", "Last date for submission of online application: 20.01.2027")
    assert "20.01.2027" in t and "CDS" in t


@pytest.mark.parametrize("data", [b"", b"%PDF-1.4 garbage", b"\x00" * 5000, b"%PDF-1.7\n1 0 obj\n<< /Length 99999999 >>\nstream\n"])
def test_garbage_and_hostile_pdfs_return_empty_never_crash(data):
    assert pdf_text(data) == ""


def test_official_dates_from_body_with_stage_cues():
    text = "Number of vacancies: 457 posts. Advt. No. 03/2027-CDS-I\nLast date for submission of online application: 20.01.2027\nThe examination will be held on 18.04.2027.\n"
    info = analyze(text, "pdf", **KW)
    assert info.ok and {(d.stage, d.date, d.confidence) for d in info.dates} == {("application_end", "2027-01-20", "official"), ("exam", "2027-04-18", "official")}
    assert info.vacancies == "457 Posts" and info.advt_no == "03/2027-CDS-I"


def test_fee_deadline_is_not_the_application_deadline():
    text = "Last date for submission of online application: 20.01.2027\nLast date for payment of fee: 22.01.2027\nExam on 18.04.2027"
    info = analyze(text, "pdf", **KW)
    assert [d.date for d in info.dates if d.stage == "application_end"] == ["2027-01-20"]


def test_conflicting_single_valued_dates_are_dropped_not_guessed():
    text = "Last date to apply: 20.01.2027. Last date to apply is 27.01.2027 for candidates abroad."
    info = analyze(text, "pdf", **KW)
    assert not [d for d in info.dates if d.stage == "application_end"] and info.ambiguous


def test_extension_keeps_only_the_new_date_and_flags_change():
    info = analyze("Corrigendum: the last date to apply is extended from 20.01.2027 to 27.01.2027", "pdf", **KW)
    assert info.change_cue and [d.date for d in info.dates] == ["2027-01-27"]


def test_age_cutoff_and_birth_dates_are_not_event_dates():
    info = analyze("Age as on 01.01.2027 must be 21 to 30. Exam on 18.04.2027", "pdf", **KW)
    assert [d.stage for d in info.dates] == ["exam"]


def test_confidence_downgrades_without_strict_tls_or_official_domain_or_tentative():
    t = "Last date to apply: 20.01.2027"
    assert analyze(t, "html", **{**KW, "strict_tls": False}).dates[0].confidence == "reported"
    assert analyze(t, "html", **{**KW, "official_domain": False}).dates[0].confidence == "reported"
    assert analyze(t, "html", **{**KW, "tier": 2}).dates[0].confidence == "reported"
    assert analyze("Last date to apply: 20.01.2027 (tentative)", "html", **KW).dates[0].confidence == "expected"


def test_impossible_order_drops_everything():
    info = analyze("Last date to apply: 20.05.2027. Examination on 18.04.2027", "pdf", **KW)
    assert info.dates == [] and info.ambiguous


def test_dates_outside_window_ignored_and_empty_text_reported():
    assert analyze("Last date to apply: 20.01.2019", "pdf", **KW).dates == []
    assert not analyze("   ", "pdf", **KW).ok


@pytest.mark.parametrize("text", [
    "INSPECTOR OF DRUGS (SCREENING) EXAM-2025 DATED-16/12/2026",
    "UPPSC Exam Calendar 2026 Visible upto : 31/12/2026",
    "Memo No.590 dated 18-02-2026 Press Release",
    "Combined Civil Services Main Examination Uploaded date:-09-07-2026",
    "Press Release dtd.14-02-2026 regarding Examination",
])
def test_document_metadata_dates_are_not_event_dates(text):
    info = analyze(text, "html", **KW)
    assert info.dates == []


def test_listing_or_calendar_page_dates_are_all_dropped():
    lines = [f"Notice {i} Examination Date {d:02d}.06.2027" for i, d in enumerate(range(1, 16), start=1)]
    info = analyze("\n".join(lines), "html", **KW)
    assert info.dates == []
    assert any("listing or calendar" in a for a in info.ambiguous)


def test_old_listing_page_dates_are_dropped_even_with_one_future_date():
    lines = [f"Download Hall Ticket {d:02d}.03.2024" for d in range(1, 14)]
    lines.append("Download Hall Ticket 25.03.2027 GROUP I-C")
    info = analyze("\n".join(lines), "html", **KW)
    assert info.dates == []
    assert any("listing or calendar" in a for a in info.ambiguous)
