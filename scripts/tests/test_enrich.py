import datetime as dt

import pytest

from pdfmaker import make_pdf
from pipeline.common import iso_z
from pipeline.enrich import DOC_VERSION, MAX_ATTEMPTS, enrich_notices, pending_documents
from pipeline.fetcher import FetchResult
from pipeline.scanner import load_registry

NOW = dt.datetime(2026, 12, 15, 4, 0, tzinfo=dt.timezone.utc)
SRC = load_registry([dict(id="upsc", name="UPSC", url="https://upsc.gov.in/rss", homepage="https://upsc.gov.in/", tier=1,
                          parser="html-list", cadence="6h", enabled=True)])
SOURCES = {s.id: s for s in SRC}


def notice(i, **kw):
    base = dict(id=f"n{i}", sourceId="upsc", title=f"Notification of Recruitment {i} advertisement 2026", url=f"https://upsc.gov.in/d{i}.pdf",
                linkKind="notice", kind="notification", integrity="verified-tls", firstSeenAt=iso_z(NOW), lastSeenAt=iso_z(NOW), backfill=False)
    base.update(kw)
    return base


class DocFetcher:
    def __init__(self, docs=None):
        self.docs, self.calls = docs or {}, []

    def fetch(self, url, **kw):
        self.calls.append((url, kw))
        doc = self.docs.get(url)
        if doc is None:
            return FetchResult(ok=False, url=url, failure_kind="http_4xx", status=404, error="HTTP 404")
        if isinstance(doc, FetchResult):
            return doc
        body, ctype = doc
        return FetchResult(ok=True, url=url, status=200, content=body, text=body.decode("utf-8", "replace") if "html" in ctype else "",
                           headers={"Content-Type": ctype})


def pdf(*lines):
    return make_pdf(list(lines)), "application/pdf"


def test_dates_are_read_from_the_pdf_with_stage_cues_and_noise_is_dropped():
    n = notice(1)
    f = DocFetcher({n["url"]: pdf("UPSC Civil Services Examination 2027 Notification", "Last date for submission of online application: 20.01.2027",
                                  "The examination will be held on 22.05.2027", "Last date for payment of fee: 19.01.2027",
                                  "Age as on 01.08.2027 shall be counted", "Total 979 vacancies")}) 
    stats = enrich_notices([n], SOURCES, f, NOW)
    assert stats["read"] == 1 and stats["dated"] == 1
    got = {(d["stage"], d["date"]) for d in n["docDates"]}
    assert ("application_end", "2027-01-20") in got and ("exam", "2027-05-22") in got
    assert all(d["date"] not in ("2027-01-19", "2027-08-01") for d in n["docDates"])  # fee deadline / age cut-off excluded
    assert all(d["confidence"] == "official" and d["note"].startswith("From the notice text") for d in n["docDates"])
    assert n["docInfo"]["vacancies"] == "979 Posts" and n["docChecked"] == iso_z(NOW) and n["docAttempts"] == 1


def test_html_notice_pages_work_too():
    n = notice(2, url="https://upsc.gov.in/notice/2")
    html = b"<html><body><nav>Home</nav><p>Last date to apply online: 15/01/2027. Examination will be held on 14/03/2027.</p></body></html>"
    enrich_notices([n], SOURCES, DocFetcher({n["url"]: (html, "text/html")}), NOW)
    assert {d["stage"] for d in n["docDates"]} == {"application_end", "exam"}


def test_conflicting_single_valued_dates_are_dropped_not_guessed():
    n = notice(3)
    f = DocFetcher({n["url"]: pdf("Last date to apply online: 10.01.2027", "Last date to apply online: 25.01.2027")})
    enrich_notices([n], SOURCES, f, NOW)
    assert n["docDates"] == [] and n["docAmbiguous"] == 1


def test_corrigendum_cue_is_flagged():
    n = notice(4, kind="corrigendum")
    f = DocFetcher({n["url"]: pdf("Corrigendum: the last date to apply online is extended up to 30.01.2027")})
    enrich_notices([n], SOURCES, f, NOW)
    assert n["docInfo"]["revision"] is True


def test_scanned_or_garbage_documents_are_checked_once_and_never_retried():
    n = notice(5)
    f = DocFetcher({n["url"]: (b"%PDF-1.4 not really a pdf", "application/pdf")})
    stats = enrich_notices([n], SOURCES, f, NOW)
    assert stats["empty"] == 1 and n["docError"] == "no readable text" and n["docChecked"]
    enrich_notices([n], SOURCES, f, NOW + dt.timedelta(hours=1))
    assert len(f.calls) == 1


def test_failures_are_retried_then_abandoned():
    n = notice(6)
    f = DocFetcher({})
    for hour in range(MAX_ATTEMPTS + 2):
        enrich_notices([n], SOURCES, f, NOW + dt.timedelta(hours=hour))
    assert len(f.calls) == MAX_ATTEMPTS and n["docAttempts"] == MAX_ATTEMPTS
    assert n["docChecked"] and n["docError"] == "http_4xx" and "docDates" not in n


def test_deadline_stops_without_burning_attempts():
    n = notice(7)
    f = DocFetcher({n["url"]: FetchResult(ok=False, url=n["url"], failure_kind="deadline", error="out of time")})
    enrich_notices([n], SOURCES, f, NOW)
    assert "docAttempts" not in n and "docChecked" not in n


def test_only_eligible_notices_are_read():
    eligible = notice(1)
    skipped = [notice(2, linkKind="portal"), notice(3, integrity="relaxed-tls"), notice(4, kind="admit_card"),
               notice(5, docChecked=iso_z(NOW)), notice(6, docAttempts=MAX_ATTEMPTS), notice(7, sourceId="nope")]
    f = DocFetcher({eligible["url"]: pdf("Last date to apply online: 15.01.2027")})
    enrich_notices([eligible] + skipped, SOURCES, f, NOW)
    assert [c[0] for c in f.calls] == [eligible["url"]]


def test_limit_is_honoured_and_new_notices_go_before_backfill():
    old = [notice(i, backfill=True, firstSeenAt=iso_z(NOW - dt.timedelta(days=3))) for i in range(10, 15)]
    fresh = [notice(i, firstSeenAt=iso_z(NOW - dt.timedelta(minutes=i))) for i in range(1, 4)]
    order = [n["id"] for n in pending_documents(old + fresh)]
    assert order[:3] == ["n1", "n2", "n3"] and set(order[3:]) == {n["id"] for n in old}
    f = DocFetcher({})
    enrich_notices(old + fresh, SOURCES, f, NOW, limit=2)
    assert len(f.calls) == 2 and [c[0] for c in f.calls] == [fresh[0]["url"], fresh[1]["url"]]


def test_fetch_is_bounded_and_keeps_bytes():
    n = notice(8)
    f = DocFetcher({n["url"]: pdf("Last date to apply online: 15.01.2027")})
    enrich_notices([n], SOURCES, f, NOW)
    kw = f.calls[0][1]
    assert kw["keep_bytes"] is True and kw["max_bytes"] == 8_000_000 and kw["timeout"] == 25.0


def test_identity_fields_are_never_modified():
    n = notice(9)
    before = {k: n[k] for k in ("id", "title", "url", "sourceId", "kind")}
    enrich_notices([n], SOURCES, DocFetcher({n["url"]: pdf("Last date to apply online: 15.01.2027")}), NOW)
    assert {k: n[k] for k in before} == before


def test_legacy_dates_without_doc_version_are_cleared_and_re_read():
    n = notice(10, docChecked=iso_z(NOW), docDates=[{"stage": "exam", "date": "2026-12-16", "confidence": "official", "note": "old"}])
    f = DocFetcher({n["url"]: pdf("Last date to apply online: 15.01.2027")})
    enrich_notices([n], SOURCES, f, NOW)
    assert len(f.calls) == 1 and n["docVersion"] == DOC_VERSION
    assert {(d["stage"], d["date"]) for d in n["docDates"]} == {("application_end", "2027-01-15")}


def test_bad_document_without_stage_is_checked_and_versioned():
    n = notice(11)
    f = DocFetcher({n["url"]: pdf("INSPECTOR OF DRUGS (SCREENING) EXAM-2025 DATED-16/12/2026")})
    enrich_notices([n], SOURCES, f, NOW)
    assert n["docDates"] == [] and n["docVersion"] == DOC_VERSION and n["docChecked"] == iso_z(NOW)
