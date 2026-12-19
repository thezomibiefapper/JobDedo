import datetime as dt
import json
import pathlib
import shutil

from pipeline.common import iso_z
from pipeline.fast_watch import run_fast_watch, select_fast_due
from pipeline.fetcher import FetchResult
from pipeline.scanner import Source, load_registry
from test_publish_merge import InMemoryWorker, _make_live, _notice

REPO = pathlib.Path(__file__).resolve().parents[2]
SRC_DATA = REPO / "website" / "src" / "data"
NOW = dt.datetime(2026, 12, 18, 10, 0, tzinfo=dt.timezone.utc)


def _src(sid, *, tier=1, enabled=True, cadence="6h", raw=None):
    return Source(
        id=sid,
        name=sid.upper(),
        url=f"https://{sid}.gov.in/notices",
        homepage=f"https://{sid}.gov.in/",
        tier=tier,
        parser="html-list",
        cadence=cadence,
        enabled=enabled,
        raw=raw or {},
    )


def test_select_fast_due_respects_health_backoff_paused_tier2_and_opt_out():
    sources = [
        _src("ok-due"),
        _src("ok-recent"),
        _src("failing-soon"),
        _src("paused", enabled=False),
        _src("tier2", tier=2),
        _src("opted-out", raw={"fast_watch": False}),
        _src("custom-cad", raw={"fast_cadence_minutes": 60}),
    ]
    statuses = {
        "ok-due": {"lastAttemptAt": iso_z(NOW - dt.timedelta(minutes=15)), "consecutiveFailures": 0},
        "ok-recent": {"lastAttemptAt": iso_z(NOW - dt.timedelta(minutes=5)), "consecutiveFailures": 0},
        "failing-soon": {"lastAttemptAt": iso_z(NOW - dt.timedelta(minutes=20)), "consecutiveFailures": 2},
        "paused": {"lastAttemptAt": None, "consecutiveFailures": 0},
        "tier2": {"lastAttemptAt": None, "consecutiveFailures": 0},
        "opted-out": {"lastAttemptAt": None, "consecutiveFailures": 0},
        "custom-cad": {"lastAttemptAt": iso_z(NOW - dt.timedelta(minutes=30)), "consecutiveFailures": 0},
    }
    due = [s.id for s in select_fast_due(sources, statuses, NOW)]
    assert due == ["ok-due"]


class FakeFastFetcher:
    def __init__(self, mode="new"):
        self.mode = mode
        self.calls = []

    def fetch(self, url, **kw):
        self.calls.append((url, kw))
        if self.mode == "infra":
            return FetchResult(ok=False, url=url, failure_kind="network", error="down")
        if self.mode == "304":
            return FetchResult(ok=True, url=url, status=304, not_modified=True, etag='"v1"')
        html = (
            "<html><body><ul>"
            "<li><a href='https://upsc.gov.in/new-ae.pdf'>Recruitment Notification for Assistant Engineer Posts 2027</a> 18/12/2026</li>"
            "</ul></body></html>"
        )
        return FetchResult(ok=True, url=url, status=200, text=html, bytes_read=len(html), etag='"v2"')


def _fixture_repo(tmp_path):
    repo = tmp_path / "repo"
    dst = repo / "website" / "src" / "data"
    dst.mkdir(parents=True)
    row = [
        {
            "id": "upsc",
            "name": "UPSC",
            "homepage": "https://upsc.gov.in/",
            "url": "https://upsc.gov.in/notices",
            "kind": "official",
            "tier": 1,
            "parser": "html-list",
            "cadence": "6h",
            "enabled": True,
        }
    ]
    (dst / "sources.json").write_text(json.dumps(row), encoding="utf-8")
    return repo


def test_fast_watch_304_heartbeats_new_notice_merges_and_infra_failure_aborts(tmp_path):
    repo = _fixture_repo(tmp_path)
    worker = InMemoryWorker()
    base_live = _make_live(
        [_notice("existing", "Existing Official Recruitment Notice 2026", "https://upsc.gov.in/old.pdf")],
        now=NOW - dt.timedelta(minutes=20),
        news_items=[{"id": "nw1", "title": "News", "category": "Exam", "conductingBody": "UPSC", "officialUrl": "https://upsc.gov.in/news", "verificationStatus": "TRIPLE_VERIFIED"}],
    )
    base_live["sources"][0]["parser"] = "html-list"
    base_live["sources"][0]["cadence"] = "6h"
    base_live["sources"][0]["etag"] = '"v1"'
    worker.put_raw("live", base_live, checked_at=iso_z(NOW - dt.timedelta(minutes=20)))

    # 304 -> unchanged heartbeat
    code, report = run_fast_watch(repo, worker, NOW, fetcher=FakeFastFetcher("304"))
    assert code == 0 and report["unchanged"] == 1 and report["newNotices"] == 0
    assert report["publish"]["results"]["live"]["unchanged"] is True

    # New link -> merged without dropping baseline or altering news
    code2, report2 = run_fast_watch(repo, worker, NOW + dt.timedelta(minutes=20), fetcher=FakeFastFetcher("new"))
    assert code2 == 0 and report2["newNotices"] == 1
    updated = json.loads(worker.store["live"]["body"].decode("utf-8"))
    urls = {n["url"] for n in updated["notices"]}
    assert "https://upsc.gov.in/old.pdf" in urls
    assert "https://upsc.gov.in/new-ae.pdf" in urls
    assert updated["news"]["items"][0]["id"] == "nw1"

    # All-source infra failure -> exits non-zero WITHOUT heartbeating
    checked_before = worker.store["live"]["checkedAt"]
    code3, report3 = run_fast_watch(repo, worker, NOW + dt.timedelta(minutes=40), fetcher=FakeFastFetcher("infra"))
    assert code3 == 1 and "infrastructure" in report3["fatal"]
    assert worker.store["live"]["checkedAt"] == checked_before
