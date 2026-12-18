import datetime as dt
import pathlib
import random

import pytest

from pipeline.notices import (
    canonical_url, classify_kind, clean_title, is_candidate_title, is_stale_year, notice_id, same_site,
)
from pipeline.parsers import parse_feed, parse_for, parse_html_list, parse_json_notices

FIX = pathlib.Path(__file__).parent / "fixtures"
TODAY = dt.date(2026, 12, 15)


def read(name):
    return (FIX / name).read_text(encoding="utf-8")


def candidates(items):
    return [i for i in items if is_candidate_title(i.title, TODAY)]


# ------------------------------------------------------------------ HTML table page
def test_table_page_extracts_real_notices_and_ignores_menus():
    items = parse_html_list(read("gov_table.html"), "https://www.example.gov.in/whats-new")
    good = candidates(items)
    titles = {i.title for i in good}
    assert "Notification for Combined Competitive Examination 2027 (Advt. No. 03/2026)" in titles
    assert "Admit Card for Stenographer Skill Test 2026" in titles
    assert "Result of Junior Engineer Examination 2026" in titles  # [NEW] stripped
    assert any(t.startswith("Corrigendum to Advertisement No. 02/2026") for t in titles) is False  # javascript: link has no URL
    for banned in ("About Us", "Contact Us", "RTI", "Login", "Recruitment Notices", "Sitemap", "Privacy Policy"):
        assert banned not in titles


def test_table_page_drops_stale_archive_and_social_links_after_filtering():
    items = parse_html_list(read("gov_table.html"), "https://www.example.gov.in/whats-new")
    allowed = {"example.gov.in"}
    good = [i for i in candidates(items) if same_site(i.url, allowed)]
    joined = " | ".join(i.title for i in good)
    assert "2019" not in joined
    assert not any("facebook" in i.url for i in good)


def test_table_page_urls_are_canonical_and_deduplicated():
    items = parse_html_list(read("gov_table.html"), "https://www.example.gov.in/whats-new")
    urls = [i.url for i in items]
    assert "https://www.example.gov.in/files/ccse-2027.pdf" in urls  # utm_source stripped, relative resolved
    assert urls.count("https://www.example.gov.in/files/ccse-2027.pdf") == 1  # listed twice in the HTML
    assert not any(u.startswith(("javascript:", "tel:", "mailto:")) for u in urls)
    assert not any("evil" in u for u in urls)  # link inside <script> text is not a link


def test_download_links_take_their_title_from_the_row_and_keep_date_context():
    items = parse_html_list(read("gov_table.html"), "https://www.example.gov.in/whats-new")
    row = next(i for i in items if i.url.endswith("/steno-admit.pdf"))
    assert row.title == "Admit Card for Stenographer Skill Test 2026"
    assert "10/12/2025" not in row.context and "10/12/2026" in row.context


# --------------------------------------------------------------------- HTML list page
def test_list_page_variants():
    items = candidates(parse_html_list(read("gov_list.html"), "https://exam.example.gov.in/"))
    titles = [i.title for i in items]
    assert "Notice of Written Examination for Recruitment of Scientific Assistant 2026" in titles
    assert any(t.startswith("Document Verification schedule for Assistant Engineer posts") for t in titles)
    assert "Provisional Answer Key of Preliminary Examination 2026" in titles
    assert not any("Syllabus" in t or "About" in t or "Contact" in t for t in titles)
    dv = next(i for i in items if "Document Verification" in i.title)
    assert "11/12/2026" in dv.context and "11/12/2026" not in dv.title


def test_menu_only_page_yields_no_candidates():
    items = parse_html_list(read("menu_only.html"), "https://example.gov.in/")
    assert candidates(items) == []


# ---------------------------------------------------------------------------- feeds
def test_upsc_style_feed_uses_description_when_title_is_generic():
    items = parse_feed(read("upsc_rss.xml"), "https://upsc.gov.in/rss-feed/")
    assert [i.title for i in items][:2] == [
        "Notification of Civil Services Examination, 2027",
        "e-Admit Card for Civil Services (Preliminary) Examination, 2026",
    ]
    assert items[0].published == dt.datetime(2026, 12, 14, 5, 30, tzinfo=dt.timezone.utc)
    assert items[1].published == dt.datetime(2026, 12, 11, 4, 30, tzinfo=dt.timezone.utc)  # +0530 converted
    assert candidates(items[2:]) == []  # "Press Release" is not a notice


def test_atom_feed_is_parsed_with_alternate_link():
    items = parse_feed(read("atom.xml"), "https://board.example.gov.in/")
    assert len(items) == 1
    assert items[0].url == "https://board.example.gov.in/results/2026"
    assert items[0].published == dt.datetime(2026, 12, 13, 8, 15, tzinfo=dt.timezone.utc)


def test_entity_expansion_attack_is_refused():
    assert parse_feed(read("evil_entity.xml"), "https://example.gov.in/") == []


# ------------------------------------------------------------------------------ JSON
def test_json_api_rows_with_and_without_links():
    items = parse_json_notices(read("ssc_api.json"), "https://ssc.gov.in/", "https://ssc.gov.in/")
    kinds = {i.title: i.link_kind for i in items}
    assert kinds["Notice regarding Rescheduling of Combined Graduate Level Examination 2026 Tier-II"] == "portal"
    assert kinds["Admit Card for Junior Hindi Translator Paper-I Examination 2026"] == "notice"
    jht = next(i for i in items if "Translator" in i.title)
    assert jht.url == "https://ssc.gov.in/files/jht-admit.pdf"
    assert items[0].published == dt.datetime(2026, 12, 12, tzinfo=dt.timezone.utc)


# -------------------------------------------------------------------------- robustness
@pytest.mark.parametrize("parser", ["rss", "html-list", "ssc-api", "json-api"])
def test_adapters_never_raise_on_garbage(parser):
    rng = random.Random(7)
    samples = [
        "", " ", "\x00\x01\x02", "<", "<a", "<a href=", "{", "[", "null", "[1,2,3]", '{"data": 5}',
        "<html>" * 5000, "<rss><channel><item></item></channel></rss>", "<rss", "\ufeff<rss/>",
        "".join(chr(rng.randint(1, 0x2FF)) for _ in range(5000)),
        "<table>" + "<tr><td><a href='/x'>Download</a></td></tr>" * 3000 + "</table>",
    ]
    for text in samples:
        out = parse_for(parser, text, "https://example.gov.in/", "https://example.gov.in/")
        assert isinstance(out, list)


# ------------------------------------------------------------------------- notices.py
@pytest.mark.parametrize(
    "title,ok",
    [
        ("Notification for Combined Competitive Examination 2027", True),
        ("Admit Card for Stenographer Skill Test 2026", True),
        ("Provisional Answer Key of Preliminary Examination 2026", True),
        ("Corrigendum to Advertisement No. 02/2026", True),
        ("Result of Junior Engineer Examination 2026", True),
        ("Walk-in interview for Senior Resident posts on 20/12/2026", True),
        ("Home", False),
        ("Recruitment", False),
        ("Recruitment Notices", False),
        ("Contact Us for Recruitment queries", False),
        ("RTI Online Portal login for recruitment", False),
        ("Syllabus and Exam Pattern for Recruitment Preparation", False),
        ("Result 2019 Combined Graduate Level Examination", False),  # stale year
        ("Follow us on Telegram for Result and Admit Card updates", False),
        ("Expected result date likely to be announced soon", False),
        ("RECRUITMENT RESULT NOTICE", False),  # SHOUTING menu entry
        ("x" * 300, False),
        ("", False),
    ],
)
def test_candidate_title_filter(title, ok):
    assert is_candidate_title(title, TODAY) is ok


@pytest.mark.parametrize(
    "title,kind",
    [
        ("Admit Card for CGL 2026", "admit_card"),
        ("Hall Ticket download", "admit_card"),
        ("e-Admit Card released", "admit_card"),
        ("Provisional Answer Key", "answer_key"),
        ("Response Sheet and Answer Key", "answer_key"),
        ("Corrigendum to Advt. 02/2026", "corrigendum"),
        ("Final Result and Merit List", "result"),
        ("Cut-off marks of Tier-I", "result"),
        ("Recruitment of Assistant Engineers", "notification"),
        ("Notification for Civil Services Examination", "notification"),
        ("Walk-in interview for Staff Nurse", "notification"),
        ("Exam Schedule for December 2026", "other"),
    ],
)
def test_classify_kind(title, kind):
    assert classify_kind(title) == kind


@pytest.mark.parametrize(
    "url,expected",
    [
        ("https://Example.GOV.in/a/b/?utm_source=x&b=2&a=1#frag", "https://example.gov.in/a/b?a=1&b=2"),
        ("https://example.gov.in:443/x", "https://example.gov.in/x"),
        ("HTTP://example.gov.in//a//b/", "http://example.gov.in/a/b"),
        ("https://example.gov.in/", "https://example.gov.in/"),
        ("https://example.gov.in/files/a b.pdf", "https://example.gov.in/files/a%20b.pdf"),
    ],
)
def test_canonical_url(url, expected):
    assert canonical_url(url) == expected


@pytest.mark.parametrize("url", ["javascript:alert(1)", "ftp://x.gov.in/a", "mailto:a@b.in", "https://user:pw@x.gov.in/", "data:text/html,hi", "https:///nohost"])
def test_canonical_url_rejects_non_http_and_credentials(url):
    assert canonical_url(url) is None


def test_relative_urls_resolve_against_base():
    assert canonical_url("../files/x.pdf", "https://example.gov.in/a/b/page.html") == "https://example.gov.in/a/files/x.pdf"


def test_clean_title_strips_noise():
    assert clean_title("  Result of JE Exam 2026  [NEW] ") == "Result of JE Exam 2026"
    assert clean_title("NEW! Notification of Recruitment 2026 (PDF 1.2 MB)") == "Notification of Recruitment 2026"
    assert clean_title("A\u00a0B   C") == "A B C"


def test_stale_year_logic_keeps_last_year_for_january_runs():
    assert is_stale_year("Result 2019", TODAY) is True
    assert is_stale_year("Result 2025", TODAY) is False  # last year is still relevant in Dec/Jan
    assert is_stale_year("Result", TODAY) is False


def test_same_site_uses_registrable_domain():
    allowed = {"upsc.gov.in"}
    assert same_site("https://www.upsc.gov.in/x", allowed)
    assert not same_site("https://upsc.gov.in.evil.com/x", allowed)
    assert not same_site("https://evil.com/upsc.gov.in", allowed)


def test_notice_ids_are_stable_and_distinct():
    a = notice_id("ssc", "https://ssc.gov.in/a.pdf", "T", "notice")
    assert a == notice_id("ssc", "https://ssc.gov.in/a.pdf", "Other title", "notice")  # URL identifies it
    assert a != notice_id("upsc", "https://ssc.gov.in/a.pdf", "T", "notice")
    p1 = notice_id("ssc", "https://ssc.gov.in/", "Title one", "portal")
    p2 = notice_id("ssc", "https://ssc.gov.in/", "Title two", "portal")
    assert p1 != p2  # portal links share a URL, so the title must distinguish them
