import datetime as dt
import json
import pathlib
import shutil
import xml.etree.ElementTree as ET

import pytest

from pipeline.common import iso_z
from pipeline.fetcher import FetchResult
from pipeline import outputs as out
from pipeline import runner as rn
from pipeline.scanner import load_registry

REPO = pathlib.Path(__file__).resolve().parents[2]
NOW = dt.datetime(2026, 12, 15, 4, 0, tzinfo=dt.timezone.utc)
HOUR = dt.timedelta(hours=1)


SRC_DATA = REPO / "website/src/data" if (REPO / "website/src/data").is_dir() else REPO / "src/data"
REGISTRY_ROWS = json.loads((SRC_DATA / "sources.json").read_text())
PARSER_BY_URL = {row["url"]: row["parser"] for row in REGISTRY_ROWS}
TIER2_URLS = {row["url"] for row in REGISTRY_ROWS if row["tier"] != 1}


class SiteFetcher:
    """Serves believable content (HTML list / RSS / JSON) for every tier-1 URL and records what was requested."""

    def __init__(self, fail_all=False, per_site=3, salt=""):
        self.calls, self.fail_all, self.per_site, self.salt = [], fail_all, per_site, salt

    def fetch(self, url, **kw):
        self.calls.append(url)
        if self.fail_all:
            return FetchResult(ok=False, url=url, failure_kind="network", error="runner has no network")
        if url in TIER2_URLS:
            return FetchResult(ok=False, url=url, failure_kind="http_4xx", status=403, error="HTTP 403")
        host = url.split("/")[2]
        org = host.split(".")[0].upper()
        titles = [f"Notification for Recruitment of Post Number {i} at {org} advertisement 2026" for i in range(self.per_site)]
        parser = PARSER_BY_URL.get(url, "html-list")
        if parser == "rss":
            text = "<rss><channel>" + "".join(
                f"<item><title>{t}</title><link>https://{host}/n/{i}-{self.salt}.pdf</link><pubDate>Mon, 14 Dec 2026 05:30:00 GMT</pubDate></item>"
                for i, t in enumerate(titles)) + "</channel></rss>"
        elif parser in ("ssc-api", "json-api"):
            text = json.dumps({"data": [{"headline": t, "pdfUrl": f"/n/{i}-{self.salt}.pdf"} for i, t in enumerate(titles)]})
        else:
            rows = "".join(f"<li><a href='/n/{i}-{self.salt}.pdf'>{t}</a> {1 + i}/12/2026</li>" for i, t in enumerate(titles))
            text = f"<html><body><h1>Notices</h1><ul>{rows}</ul></body></html>"
        return FetchResult(ok=True, url=url, status=200, text=text, bytes_read=len(text))


def fake_news(previous, now, **kw):
    items = [{"id": "upsc-notification-abc", "title": "UPSC Notification of Civil Services Examination, 2027", "category": "Notification",
              "conductingBody": "UPSC", "officialUrl": "https://upsc.gov.in/x.pdf", "verificationStatus": "DOUBLE_VERIFIED",
              "firstSeenAt": iso_z(now), "lastVerifiedAt": iso_z(now), "summary": "UPSC & <friends>"}]
    return {"schemaVersion": 2, "generatedAt": iso_z(now), "lastCheckedIst": "x", "contentHash": "news-hash-1", "items": items,
            "discoveryHealth": {}, "verificationStats": {"publishedCount": 1, "newlyVerified": 1, "carriedForward": 0, "heldUnverified": 0}, "warnings": []}


@pytest.fixture()
def env(tmp_path):
    repo = tmp_path / "repo"
    (repo / "website/src/data").mkdir(parents=True)
    shutil.copy(SRC_DATA / "sources.json", repo / "website/src/data/sources.json")
    return repo, tmp_path / "data"


def run(env, now=NOW, fetcher=None, news=fake_news, **opts):
    repo, data = env
    opts.setdefault("doc_limit", 0)
    return rn.run_refresh(repo, data, now, rn.RunOptions(**opts), fetcher=fetcher or SiteFetcher(), news_builder=news)


def load(data, name="live.json"):
    return json.loads((data / name).read_text(encoding="utf-8"))


def test_cold_start_spreads_over_runs_and_publishes_valid_files(env):
    repo, data = env
    r1 = run(env)
    assert r1.exit_code == 0 and r1.wrote
    live1 = load(data)
    assert out.validate_live(live1) == []
    assert live1["stats"]["sourcesOk"] == 25 and live1["stats"]["sourcesPending"] > 0
    n1 = live1["stats"]["noticesTotal"]
    r2 = run(env, NOW + HOUR)
    live2 = load(data)
    assert r2.exit_code == 0 and live2["stats"]["sourcesOk"] > 25 and live2["stats"]["noticesTotal"] > n1
    assert all(n["backfill"] for n in live2["notices"])  # first-ever scans are not "new today"
    r3 = run(env, NOW + 2 * HOUR)
    assert load(data)["stats"]["sourcesPending"] == 0 and r3.exit_code == 0
    for name in ("news-feed.json", "android-feed.json", "status.json", "feed.xml", "index.html", ".nojekyll"):
        assert (data / name).exists(), name


def test_hourly_rerun_does_not_rescan_sources_that_are_not_due(env):
    run(env)
    run(env, NOW + HOUR)
    run(env, NOW + 2 * HOUR)
    f = SiteFetcher()
    r = run(env, NOW + 3 * HOUR, fetcher=f)
    scanned = [u for u in f.calls if "robots" not in u]
    tier1_fast = [s for s in load_registry(json.loads((SRC_DATA / "sources.json").read_text())) if s.tier == 1 and s.enabled and s.cadence in ("30m", "1h")]
    assert len(scanned) <= len(tier1_fast) + 8  # only the 30m/1h sources (plus tier-2 feed fetches) are touched
    assert r.exit_code == 0


def test_unchanged_content_keeps_last_change_time_and_content_hash(env):
    repo, data = env
    for i in range(3):
        run(env, NOW + i * HOUR)
    a = load(data)
    run(env, NOW + 3 * HOUR)
    b = load(data)
    assert a["contentHash"] == b["contentHash"] and a["lastChangeAt"] == b["lastChangeAt"]
    assert b["generatedAt"] == iso_z(NOW + 3 * HOUR) and a["generatedAt"] != b["generatedAt"]  # "last checked" keeps moving


def test_new_notice_changes_hash_and_is_reported_as_new(env):
    repo, data = env
    for i in range(3):
        run(env, NOW + i * HOUR, fetcher=SiteFetcher(salt="a"))
    before = load(data)
    r = run(env, NOW + 7 * HOUR, fetcher=SiteFetcher(salt="b", per_site=4), force=True, max_sources=100)
    after = load(data)
    assert after["contentHash"] != before["contentHash"] and after["lastChangeAt"] == iso_z(NOW + 7 * HOUR)
    assert after["stats"]["newLast24h"] > 0 and r.report["newNotices"]


def test_published_feed_is_wellformed_and_escapes_markup(env):
    repo, data = env
    run(env)
    root = ET.parse(data / "feed.xml").getroot()  # raises if the XML is broken
    ns = {"a": "http://www.w3.org/2005/Atom"}
    titles = [e.findtext("a:title", namespaces=ns) for e in root.findall("a:entry", ns)]
    assert any("UPSC Notification" in (t or "") for t in titles)
    summaries = [e.findtext("a:summary", namespaces=ns) for e in root.findall("a:entry", ns)]
    assert "UPSC & <friends>" in summaries  # round-trips: escaped on the wire, intact when parsed
    html_text = (data / "index.html").read_text()
    assert "<script" not in html_text


def test_gate_hold_keeps_previous_files_untouched(env):
    repo, data = env
    for i in range(3):
        run(env, NOW + i * HOUR)
    snapshot = {p.name: p.read_bytes() for p in data.iterdir() if p.is_file()}
    live = load(data)
    assert len(live["notices"]) >= 20
    # Make every stored notice look ancient so the merge would drop them all -> volume gate must trip.
    for n in live["notices"]:
        n["lastSeenAt"] = "2026-01-01T00:00:00Z"
    (data / "live.json").write_text(json.dumps(live))
    r = run(env, NOW + 3 * HOUR, skip_sources=True, skip_news=True)
    assert r.exit_code == 2 and not r.wrote
    assert any("volume" in f for f in r.report["gateFailures"])
    after = {p.name: p.read_bytes() for p in data.iterdir() if p.is_file() and p.name != "live.json"}
    assert after == {k: v for k, v in snapshot.items() if k != "live.json"}  # nothing else was touched


def test_network_incident_does_not_blame_the_sources(env):
    repo, data = env
    for i in range(3):
        run(env, NOW + i * HOUR)
    before = {s["id"]: s for s in load(data)["sources"]}
    r = run(env, NOW + 7 * HOUR, fetcher=SiteFetcher(fail_all=True), force=True, max_sources=100)
    assert r.exit_code == 3 and r.wrote
    assert any("network incident" in p or "runner/network" in p for p in r.report["problems"])
    after = {s["id"]: s for s in load(data)["sources"]}
    for sid, row in before.items():
        assert after[sid]["status"] == row["status"] and after[sid]["consecutiveFailures"] == row["consecutiveFailures"]
    assert load(data)["stats"]["noticesTotal"] == len(load(data)["notices"]) > 0  # notices untouched


def test_news_crash_is_reported_but_notices_still_update(env):
    repo, data = env

    def boom(*a, **k):
        raise RuntimeError("google exploded")

    r = run(env, news=boom)
    assert r.exit_code == 3 and r.wrote
    assert any("news step crashed" in p for p in r.report["problems"])
    assert load(data)["stats"]["noticesTotal"] > 0


def test_invalid_registry_is_a_fatal_error(env):
    repo, data = env
    (repo / "website/src/data/sources.json").write_text(json.dumps([{"id": "Bad Id"}]))
    r = run(env)
    assert r.exit_code == 1 and "registry invalid" in r.report["fatal"] and not data.exists()


def test_dry_run_writes_nothing(env):
    repo, data = env
    r = run(env, mode="dry-run")
    assert r.exit_code == 0 and not r.wrote and not data.exists()
    assert r.report["stats"]["noticesTotal"] > 0


def test_corrupt_previous_file_starts_fresh_with_a_warning(env):
    repo, data = env
    data.mkdir()
    (data / "live.json").write_text("{not json")
    r = run(env)
    assert r.exit_code in (0, 3) and r.wrote and out.validate_live(load(data)) == []
    (data / "live.json").write_text(json.dumps({"schemaVersion": 1}))
    r2 = run(env, NOW + HOUR)
    assert any("failed validation" in p for p in r2.report["problems"]) and r2.wrote


def test_only_and_force_target_specific_sources(env):
    f = SiteFetcher()
    r = run(env, fetcher=f, only={"upsc", "ssc"}, skip_news=True)
    scanned = [x["id"] for x in r.report["sources"]]
    assert sorted(scanned) == ["ssc", "upsc"] or set(scanned) <= {"upsc", "ssc"}


# ------------------------------------------------------------------------------ gates
def test_gate_rejects_off_domain_urls_future_dates_and_malformed_documents():
    base = {"schemaVersion": 1, "generatedAt": "2026-12-15T04:00:00Z", "lastChangeAt": "2026-12-15T04:00:00Z", "contentHash": "x",
            "stats": {}, "news": {"items": []}, "sources": [{"id": "s", "status": "ok"}],
            "notices": [{"id": "1", "sourceId": "s", "sourceName": "S", "title": "Notification of Recruitment 2026", "url": "https://evil.com/x",
                         "kind": "notification", "firstSeenAt": "2026-12-15T04:00:00Z", "lastSeenAt": "2026-12-15T04:00:00Z",
                         "integrity": "verified-tls", "linkKind": "notice", "publishedOn": "2026-12-30", "dates": []}]}
    f = out.check_gates(base, None, {"s": {"example.gov.in"}}, dt.date(2026, 12, 15), cold_start=True, size_bytes=1000)
    assert any(x.startswith("url:") for x in f) and any(x.startswith("date:") for x in f)
    assert out.check_gates({"nope": 1}, None, {}, dt.date(2026, 12, 15), cold_start=True, size_bytes=10)[0].startswith("schema")
    big = out.check_gates(base, None, {"s": {"evil.com"}}, dt.date(2026, 12, 15), cold_start=True, size_bytes=out.MAX_LIVE_BYTES + 1)
    assert any(x.startswith("size:") for x in big)
    back = out.check_gates(dict(base, generatedAt="2026-12-14T00:00:00Z"), dict(base), {"s": {"evil.com"}}, dt.date(2026, 12, 15), cold_start=True, size_bytes=10)
    assert any("monotonic" in x for x in back)


# ---------------------------------------------------------------------------- snapshot
def test_snapshot_writes_targets_once_and_respects_rate_limits(env):
    repo, data = env
    run(env)
    never = lambda root, rel: None  # noqa: E731 - "never committed before"
    first = rn.run_snapshot(repo, data, NOW, commit_time=never)
    assert rn.ANDROID_REL in first["android"] and rn.ANDROID_FEED_REL in first["android"] and rn.WEB_FALLBACK_REL in first["web"]
    assert "website/src/data/generated/curated.fallback.json" in first["web"]
    android = json.loads((repo / rn.ANDROID_REL).read_text())
    assert android["items"][0]["id"] == "upsc-notification-abc"
    android_feed = json.loads((repo / rn.ANDROID_FEED_REL).read_text())
    assert android_feed["schemaVersion"] == 1
    assert any(it["item_type"] == "official_notice" for it in android_feed["items"])
    fb = json.loads((repo / rn.WEB_FALLBACK_REL).read_text())
    assert len(fb["notices"]) <= 60 and fb["contentHash"] == load(data)["contentHash"]
    again = rn.run_snapshot(repo, data, NOW, commit_time=never)
    assert again["android"] == [] and again["web"] == []  # unchanged -> nothing to commit

    run(env, NOW + 2 * HOUR, fetcher=SiteFetcher(salt="zz"), force=True, max_sources=100,
        news=lambda p, n, **k: dict(fake_news(p, n), contentHash="news-hash-2"))
    recent = lambda root, rel: NOW + HOUR  # noqa: E731 - file was committed 1 hour ago
    limited = rn.run_snapshot(repo, data, NOW + 2 * HOUR, commit_time=recent)
    assert limited["android"] == [] and limited["web"] == [] and len(limited["skipped"]) == 4
    forced = rn.run_snapshot(repo, data, NOW + 2 * HOUR, commit_time=recent, force=True)
    assert forced["android"] and forced["web"]
    later = rn.run_snapshot(repo, data, NOW + 20 * HOUR, commit_time=lambda root, rel: NOW)
    assert later["android"] == [] and later["web"] == []  # already forced to the current content


def test_snapshot_refuses_invalid_input(env):
    repo, data = env
    data.mkdir()
    (data / "live.json").write_text("{}")
    res = rn.run_snapshot(repo, data, NOW)
    assert "error" in res and not (repo / rn.ANDROID_REL).exists()


def test_report_markdown_renders_all_sections(env):
    r = run(env)
    md = rn.render_report_md(r.report)
    assert "official sources healthy" in md and "Sources scanned this run" in md
    assert "FATAL" in rn.render_report_md({"fatal": "x", "startedAt": "t"})


def test_document_pass_adds_official_dates_to_published_notices(env):
    from pdfmaker import make_pdf

    class DocSite(SiteFetcher):
        def fetch(self, url, **kw):
            if kw.get("keep_bytes"):
                self.calls.append(url)
                body = make_pdf(["Last date to apply online: 15.01.2027", "The examination will be held on 20.02.2027"])
                return FetchResult(ok=True, url=url, status=200, content=body, headers={"Content-Type": "application/pdf"})
            return super().fetch(url, **kw)

    repo, data = env
    f = DocSite()
    r = run(env, fetcher=f, doc_limit=5)
    live = load(data)
    assert out.validate_live(live) == [] and r.report["documents"]["dated"] == 5
    dated = [n for n in live["notices"] if n.get("docDates")]
    assert len(dated) == 5 and {d["stage"] for d in dated[0]["docDates"]} == {"application_end", "exam"}
    r2 = run(env, NOW + HOUR, fetcher=f, doc_limit=5)
    assert len([n for n in load(data)["notices"] if n.get("docChecked")]) == 10  # next batch, nothing read twice
    assert "documents read" in rn.render_report_md(r2.report)


def test_a_crashing_document_pass_is_reported_but_publishing_continues(env, monkeypatch):
    repo, data = env
    monkeypatch.setattr(rn, "enrich_notices", lambda *a, **k: (_ for _ in ()).throw(RuntimeError("pdf bomb")))
    r = run(env, doc_limit=5)
    assert r.exit_code == 3 and r.wrote and any("document pass crashed" in p for p in r.report["problems"])


def test_invalid_doc_dates_fail_validation():
    base = {"id": "1", "sourceId": "s", "sourceName": "S", "title": "t", "url": "https://x.gov.in/a", "kind": "other",
            "firstSeenAt": "2026-12-15T04:00:00Z", "lastSeenAt": "2026-12-15T04:00:00Z", "integrity": "verified-tls", "linkKind": "notice"}
    live = {"schemaVersion": 1, "generatedAt": "2026-12-15T04:00:00Z", "lastChangeAt": "2026-12-15T04:00:00Z", "contentHash": "x",
            "stats": {}, "news": {"items": []}, "sources": [{"id": "s", "status": "ok"}]}
    for bad in ([{"stage": "bogus", "date": "2027-01-01", "confidence": "official"}], [{"stage": "exam", "date": "01/01/2027", "confidence": "official"}], "x"):
        assert any("docDates" in p for p in out.validate_live(dict(live, notices=[dict(base, docDates=bad)])))
    assert out.validate_live(dict(live, notices=[dict(base, docDates=[{"stage": "exam", "date": "2027-01-01", "confidence": "official"}])])) == []


def test_total_outage_surfacing_as_unreachable_robots_is_also_an_incident(env):
    class NoRobots(SiteFetcher):
        def fetch(self, url, **kw):
            self.calls.append(url)
            return FetchResult(ok=False, url=url, failure_kind="robots_unreachable", error="robots.txt unreachable; skipping this run")

    repo, data = env
    r = run(env, fetcher=NoRobots(), max_sources=10)
    assert r.exit_code == 3 and any("network incident" in p or "runner/network" in p for p in r.report["problems"])
    assert all(s["consecutiveFailures"] == 0 for s in load(data)["sources"])  # nobody was blamed
