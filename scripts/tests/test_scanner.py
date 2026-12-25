import datetime as dt
import json
import pathlib

import pytest

from pipeline.common import iso_z
from pipeline.fetcher import FetchResult
from pipeline import scanner as sc

FIX = pathlib.Path(__file__).parent / "fixtures"
REPO = pathlib.Path(__file__).resolve().parents[2]
NOW = dt.datetime(2026, 12, 15, 4, 0, tzinfo=dt.timezone.utc)  # 09:30 IST


def src(**kw):
    row = dict(id="exampsc", name="Example PSC", url="https://www.example.gov.in/whats-new", homepage="https://www.example.gov.in/",
               tier=1, parser="html-list", cadence="6h", enabled=True)
    row.update(kw)
    return sc.load_registry([row])[0]


class FakeFetcher:
    def __init__(self, pages=None):
        self.pages = pages or {}
        self.calls = []

    def fetch(self, url, **kw):
        self.calls.append((url, kw))
        page = self.pages.get(url)
        if callable(page):
            page = page()
        if page is None:
            return FetchResult(ok=False, url=url, failure_kind="network", error="no such page")
        return page


def ok_page(url, text, **kw):
    return FetchResult(ok=True, url=url, status=200, text=text, bytes_read=len(text), **kw)


TABLE = (FIX / "gov_table.html").read_text()
MENU = (FIX / "menu_only.html").read_text()


def run(source, fetcher, prev=None, now=NOW):
    return sc.scan_source(source, fetcher, prev, now)


# ------------------------------------------------------------------ happy path
def test_scan_creates_notices_with_metadata():
    s = src()
    out = run(s, FakeFetcher({s.url: ok_page(s.url, TABLE)}))
    assert out.status["status"] == "ok" and out.status["consecutiveFailures"] == 0
    assert out.report["result"] == "ok"
    by_title = {n["title"]: n for n in out.notices}
    ccse = by_title["Notification for Combined Competitive Examination 2027 (Advt. No. 03/2026)"]
    assert ccse["kind"] == "notification" and ccse["publishedOn"] == "2026-12-12" and ccse["integrity"] == "verified-tls"
    assert by_title["Admit Card for Stenographer Skill Test 2026"]["kind"] == "admit_card"
    assert by_title["Admit Card for Stenographer Skill Test 2026"]["publishedOn"] == "2026-12-10"
    assert not any("2019" in t for t in by_title)  # stale
    assert not any("facebook" in n["url"] for n in out.notices)
    assert out.status["itemsSeen"] == len(out.notices) and out.status["itemsHistory"] == [len(out.notices)]


def test_dates_inside_titles_become_event_dates_not_publish_dates():
    s = src()
    page = "<html><body><ul><li><a href='/p/a.pdf'>Walk-in interview for Staff Nurse posts on 20/12/2026</a> 14/12/2026</li></ul></body></html>"
    out = run(s, FakeFetcher({s.url: ok_page(s.url, page * 2)}))
    n = out.notices[0]
    assert n["publishedOn"] == "2026-12-14"
    assert n["dates"][0]["start"] == "2026-12-20" and n["dates"][0]["precision"] == "day"


def test_visible_upto_expiry_date_never_becomes_published_on():
    s = src()
    page = (
        "<html><body><ul>"
        "<li><a href='/p/r1.pdf'>16 Dec 2026 RESULT OF ADVT. NO. D-1/E-1/2026 MEDICAL EDUCATION</a> Visible upto : 15/12/2026</li>"
        "<li><a href='/p/r2.pdf'>16 Dec 2026 RESULT OF ADVT. NO. D-2/E-1/2026 PLANNING DEPT</a> Visible upto : 16/12/2026</li>"
        "</ul></body></html>"
    )
    out = run(s, FakeFetcher({s.url: ok_page(s.url, page)}))
    assert len(out.notices) == 2
    assert all(n["publishedOn"] is None for n in out.notices)
    assert all(not n["title"].startswith("16 Dec 2026") for n in out.notices)


def test_relaxed_tls_is_labelled():
    s = src()
    out = run(s, FakeFetcher({s.url: ok_page(s.url, TABLE, tls_relaxed=True)}))
    assert out.status["tlsRelaxed"] is True
    assert {n["integrity"] for n in out.notices} == {"relaxed-tls"}


def test_off_site_and_lookalike_links_are_dropped():
    s = src()
    page = ("<ul><li><a href='https://example.gov.in.evil.com/x.pdf'>Notification for Recruitment of Clerks 2026 advertisement</a></li>"
            "<li><a href='https://other.org/y.pdf'>Notification for Recruitment of Peons 2026 advertisement</a></li>"
            "<li><a href='/ok.pdf'>Notification for Recruitment of Drivers 2026 advertisement</a></li></ul>")
    out = run(s, FakeFetcher({s.url: ok_page(s.url, page)}))
    assert [n["url"] for n in out.notices] == ["https://www.example.gov.in/ok.pdf"]


def test_conditional_headers_are_sent_only_after_a_successful_scan():
    s = src()
    f = FakeFetcher({s.url: ok_page(s.url, TABLE, etag='"v1"', last_modified="Mon, 14 Dec 2026 00:00:00 GMT")})
    first = run(s, f)
    assert "etag" not in f.calls[0][1] or f.calls[0][1]["etag"] is None
    run(s, f, first.status)
    assert f.calls[1][1]["etag"] == '"v1"' and f.calls[1][1]["last_modified"].startswith("Mon, 14 Dec")


# ------------------------------------------------------------------- unchanged
def test_identical_content_is_unchanged_and_refreshes_last_seen_only():
    s = src()
    f = FakeFetcher({s.url: ok_page(s.url, TABLE)})
    first = run(s, f)
    store = sc.merge_notices([], [first], NOW, first_scan_sources={s.id})
    later = NOW + dt.timedelta(hours=6)
    second = run(s, f, first.status, later)
    assert second.unchanged and second.notices == []
    merged = sc.merge_notices(store, [second], later)
    assert len(merged) == len(store)
    for before, after in zip(sorted(store, key=lambda n: n["id"]), sorted(merged, key=lambda n: n["id"])):
        assert after["firstSeenAt"] == before["firstSeenAt"]
        assert after["lastSeenAt"] == iso_z(later)


def test_304_not_modified_is_unchanged():
    s = src()
    first = run(s, FakeFetcher({s.url: ok_page(s.url, TABLE, etag='"v1"')}))
    f2 = FakeFetcher({s.url: FetchResult(ok=True, url=s.url, status=304, not_modified=True, etag='"v1"')})
    second = run(s, f2, first.status, NOW + dt.timedelta(hours=6))
    assert second.unchanged and second.status["consecutiveFailures"] == 0


# ---------------------------------------------------------------------- failures
def test_failure_never_touches_published_notices_and_backs_off():
    s = src()
    good = run(s, FakeFetcher({s.url: ok_page(s.url, TABLE)}))
    store = sc.merge_notices([], [good], NOW, {s.id})
    bad = FakeFetcher({s.url: FetchResult(ok=False, url=s.url, failure_kind="timeout", error="timed out")})
    status = good.status
    states = []
    for i in range(1, 4):
        out = run(s, bad, status, NOW + dt.timedelta(hours=i))
        assert out.notices is None
        assert sc.merge_notices(store, [out], NOW + dt.timedelta(hours=i)) == sc.merge_notices(store, [], NOW + dt.timedelta(hours=i))
        status = out.status
        states.append(status["status"])
    assert states == ["failing", "failing", "degraded"]
    assert status["lastFailureKind"] == "timeout" and status["consecutiveFailures"] == 3
    assert status["lastSuccessAt"] == good.status["lastSuccessAt"]  # last good time is preserved
    healed = run(s, FakeFetcher({s.url: ok_page(s.url, TABLE + "<!--changed-->")}), status, NOW + dt.timedelta(hours=9))
    assert healed.status["status"] == "ok" and healed.status["consecutiveFailures"] == 0


def test_layout_change_is_detected_as_parse_zero():
    s = src()
    prev = sc.blank_status(s)
    prev.update(lastSuccessAt=iso_z(NOW), itemsHistory=[8, 9, 8], contentHash="old")
    out = run(s, FakeFetcher({s.url: ok_page(s.url, MENU)}), prev, NOW + dt.timedelta(hours=6))
    assert out.notices is None and out.status["lastFailureKind"] == "parse_zero"


def test_sudden_collapse_is_detected():
    s = src()
    prev = sc.blank_status(s)
    prev.update(lastSuccessAt=iso_z(NOW), itemsHistory=[10, 10, 11], contentHash="old")
    page = "<ul><li><a href='/a.pdf'>Notification for Recruitment of Clerks 2026 advertisement</a></li><li><a href='/menu'>Menu thing</a></li></ul>"
    out = run(s, FakeFetcher({s.url: ok_page(s.url, page)}), prev, NOW + dt.timedelta(hours=6))
    assert out.notices is None and out.status["lastFailureKind"] == "parse_collapse"


def test_new_source_with_no_notices_is_healthy_not_failing():
    s = src()
    out = run(s, FakeFetcher({s.url: ok_page(s.url, MENU)}))
    assert out.status["status"] == "ok" and out.notices == []


def test_page_with_no_links_is_a_parse_error():
    s = src()
    out = run(s, FakeFetcher({s.url: ok_page(s.url, "<html><body>Service temporarily unavailable. Please try later.</body></html>")}))
    assert out.notices is None and out.status["lastFailureKind"] == "parse_error"


def test_one_crashing_source_does_not_stop_the_others():
    a, b = src(id="aa", url="https://a.example.gov.in/n", homepage="https://a.example.gov.in/"), src(id="bb")

    class Boom(FakeFetcher):
        def fetch(self, url, **kw):
            if "a.example" in url:
                raise RuntimeError("unexpected")
            return super().fetch(url, **kw)

    outs = sc.scan_many([a, b], Boom({b.url: ok_page(b.url, TABLE)}), {}, NOW, workers=2)
    by_id = {o.source.id: o for o in outs}
    assert by_id["aa"].status["lastFailureKind"] == "internal" and by_id["aa"].notices is None
    assert by_id["bb"].notices


# ------------------------------------------------------------------------ merging
def test_backfill_flag_only_on_a_sources_first_scan():
    s = src()
    f = FakeFetcher({s.url: ok_page(s.url, TABLE)})
    first = run(s, f)
    store = sc.merge_notices([], [first], NOW, {s.id})
    assert all(n["backfill"] for n in store)
    extra = "<ul><li><a href='/new.pdf'>Notification for Recruitment of Auditors 2026 advertisement 15/12/2026</a></li></ul>"
    f.pages[s.url] = ok_page(s.url, TABLE + extra)
    later = NOW + dt.timedelta(hours=6)
    second = run(s, f, first.status, later)
    store2 = sc.merge_notices(store, [second], later, set())
    new = [n for n in store2 if n["url"].endswith("/new.pdf")][0]
    assert new["backfill"] is False and new["firstSeenAt"] == iso_z(later)
    assert all(n["backfill"] for n in store2 if not n["url"].endswith("/new.pdf"))


def test_merge_is_idempotent():
    s = src()
    out = run(s, FakeFetcher({s.url: ok_page(s.url, TABLE)}))
    once = sc.merge_notices([], [out], NOW, {s.id})
    twice = sc.merge_notices(once, [out], NOW, set())
    assert once == twice


def test_notices_expire_after_ttl_but_not_before():
    s = src()
    out = run(s, FakeFetcher({s.url: ok_page(s.url, TABLE)}))
    store = sc.merge_notices([], [out], NOW, {s.id})
    assert sc.merge_notices(store, [], NOW + dt.timedelta(days=29))
    assert sc.merge_notices(store, [], NOW + dt.timedelta(days=31)) == []


def test_per_source_cap_keeps_newest():
    s = src()
    rows = "".join(f"<li><a href='/n{i}.pdf'>Notification for Recruitment of Post Number {i} advertisement 2026</a> {1 + i % 28}/11/2026</li>" for i in range(40))
    out = run(s, FakeFetcher({s.url: ok_page(s.url, f"<ul>{rows}</ul>")}))
    assert len(out.notices) == 40
    many = [dict(n, id=f"{n['id']}-{k}", sourceId=s.id) for k in range(3) for n in out.notices]
    for n in many:
        n["firstSeenAt"] = iso_z(NOW)
        n["lastSeenAt"] = iso_z(NOW)
    merged = sc.merge_notices(many, [], NOW)
    assert len(merged) == sc.MAX_NOTICES_PER_SOURCE


# ------------------------------------------------------------------ due / ordering
def test_due_logic():
    s = src()
    st = sc.blank_status(s)
    assert sc.is_due(s, st, NOW)  # never attempted
    st["lastAttemptAt"] = iso_z(NOW - dt.timedelta(minutes=10))
    assert not sc.is_due(s, st, NOW)
    st["lastAttemptAt"] = iso_z(NOW - dt.timedelta(hours=5, minutes=56))
    assert sc.is_due(s, st, NOW)  # tolerance so an hourly runner never skips a slot
    st["lastAttemptAt"] = iso_z(NOW - dt.timedelta(hours=5, minutes=40))
    assert not sc.is_due(s, st, NOW)
    assert sc.is_due(s, st, NOW, force=True)


@pytest.mark.parametrize("failures,minutes_ago,due", [(1, 30, False), (1, 52, True), (3, 100, False), (3, 172, True), (7, 300, False), (7, 352, True)])
def test_failing_sources_back_off(failures, minutes_ago, due):
    s = src()
    st = sc.blank_status(s)
    st.update(lastAttemptAt=iso_z(NOW - dt.timedelta(minutes=minutes_ago)), consecutiveFailures=failures)
    assert sc.is_due(s, st, NOW) is due


def test_fast_cadence_sources_are_due_every_hourly_run():
    s = src(cadence="30m")
    st = sc.blank_status(s)
    st["lastAttemptAt"] = iso_z(NOW - dt.timedelta(minutes=58))
    assert sc.is_due(s, st, NOW)


def test_disabled_and_discovery_sources_are_never_scanned():
    assert not sc.is_due(src(enabled=False), sc.blank_status(src()), NOW)
    assert not sc.is_due(src(tier=2), sc.blank_status(src()), NOW)
    assert sc.derive_state(src(enabled=False), {}) == "paused"
    assert sc.derive_state(src(tier=2), {}) == "discovery"


def test_select_due_spreads_a_cold_start_and_honours_only():
    sources = [src(id=f"s{i:02d}", url=f"https://s{i}.example.gov.in/n", homepage=f"https://s{i}.example.gov.in/") for i in range(30)]
    picked = sc.select_due(sources, {}, NOW, limit=25)
    assert len(picked) == 25
    statuses = {s.id: dict(sc.blank_status(s), lastAttemptAt=iso_z(NOW)) for s in picked}
    rest = sc.select_due(sources, statuses, NOW + dt.timedelta(minutes=1), limit=25)
    assert {s.id for s in rest} == {s.id for s in sources} - {s.id for s in picked}  # the other 5 go next
    assert [s.id for s in sc.select_due(sources, statuses, NOW, only={"s03"})] == ["s03"]


# ------------------------------------------------------------------------ registry
def test_the_real_registry_loads_cleanly():
    src_path = REPO / "website/src/data/sources.json" if (REPO / "website/src/data/sources.json").is_file() else REPO / "src/data/sources.json"
    rows = json.loads(src_path.read_text())
    reg = sc.load_registry(rows)
    assert len(reg) == len(rows)
    assert sum(1 for s in reg if s.tier == 1 and s.enabled) >= 40


@pytest.mark.parametrize(
    "patch",
    [dict(id="Bad ID"), dict(url="http://x.gov.in/a"), dict(parser="selenium"), dict(cadence="5m"), dict(tier="high"), dict(url="")],
)
def test_registry_rejects_bad_entries(patch):
    row = dict(id="ok1", name="x", url="https://x.gov.in/a", homepage="https://x.gov.in", tier=1, parser="html-list", cadence="6h", enabled=True)
    row.update(patch)
    with pytest.raises(sc.RegistryError):
        sc.load_registry([row])


def test_registry_rejects_duplicates_and_empty():
    row = dict(id="dup", name="x", url="https://x.gov.in/a", homepage="https://x.gov.in", tier=1, parser="html-list", cadence="6h", enabled=True)
    with pytest.raises(sc.RegistryError):
        sc.load_registry([row, dict(row)])
    with pytest.raises(sc.RegistryError):
        sc.load_registry([])
