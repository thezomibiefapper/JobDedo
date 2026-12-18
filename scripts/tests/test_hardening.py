"""Regressions found while reviewing the final package (fuzzing + adversarial inputs)."""
import datetime as dt

import pytest

from pipeline import enrich as enrich_mod
from pipeline.common import iso_z
from pipeline.enrich import MAX_ATTEMPTS, enrich_notices
from pipeline.outputs import check_gates, validate_live
from test_enrich import NOW, SOURCES, DocFetcher, notice, pdf


def _live(published):
    n = {"id": "a", "sourceId": "upsc", "sourceName": "UPSC", "title": "t", "url": "https://upsc.gov.in/x", "kind": "notification", "integrity": "verified-tls",
         "linkKind": "notice", "firstSeenAt": "2026-12-18T10:00:00Z", "lastSeenAt": "2026-12-18T10:00:00Z", "publishedOn": published}
    return {"schemaVersion": 1, "generatedAt": "2026-12-18T10:00:00Z", "lastChangeAt": "2026-12-18T10:00:00Z", "contentHash": "x", "stats": {},
            "news": {"items": []}, "sources": [{"id": "upsc", "status": "ok"}], "notices": [n]}


@pytest.mark.parametrize("bad", ["2026-02-30", "2026-13-01", "2026-00-10", "0000-01-01"])
def test_impossible_calendar_dates_fail_the_gate_cleanly_instead_of_crashing(bad):
    assert any("publishedOn invalid" in p for p in validate_live(_live(bad)))
    failures = check_gates(_live(bad), None, {"upsc": {"upsc.gov.in"}}, dt.date(2026, 12, 18), cold_start=True, size_bytes=1000)  # must not raise
    assert failures and failures[0].startswith("schema:")


def test_a_valid_date_still_passes():
    assert check_gates(_live("2026-12-17"), None, {"upsc": {"upsc.gov.in"}}, dt.date(2026, 12, 18), cold_start=True, size_bytes=1000) == []


def test_one_hostile_document_does_not_stall_the_rest_of_the_batch(monkeypatch):
    bad, good = notice(1), notice(2)
    real = enrich_mod.analyze

    def flaky(text, kind, **kw):
        if "BOOM" in text:
            raise RuntimeError("parser bug")
        return real(text, kind, **kw)

    monkeypatch.setattr(enrich_mod, "analyze", flaky)
    f = DocFetcher({bad["url"]: (b"BOOM", "text/html"), good["url"]: pdf("Last date for submission of online application: 20.01.2027", "The examination will be held on 22.05.2027")})
    stats = enrich_notices([bad, good], SOURCES, f, NOW)
    assert stats["failed"] == 1 and stats["read"] == 1 and stats["dated"] == 1  # the good one was still processed
    assert bad["docError"].startswith("unreadable") and bad["docAttempts"] == 1 and "docChecked" not in bad  # retried later
    assert good["docDates"]
    for _ in range(MAX_ATTEMPTS):  # and the poison pill is abandoned after MAX_ATTEMPTS, never retried forever
        enrich_notices([bad], SOURCES, f, NOW)
    assert bad["docChecked"] == iso_z(NOW)
