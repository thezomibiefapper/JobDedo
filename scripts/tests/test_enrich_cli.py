import datetime as dt
import json
import pathlib
import shutil

from pdfmaker import make_pdf
from pipeline.common import iso_z
from pipeline.fetcher import FetchResult
from pipeline.publish import rebuild_curated, run_enrich
from pipeline.snapshots import build_android_feed
from test_publish_merge import InMemoryWorker, _make_live, _notice

REPO = pathlib.Path(__file__).resolve().parents[2]
SRC_DATA = REPO / "website" / "src" / "data"
NOW = dt.datetime(2026, 12, 18, 10, 0, tzinfo=dt.timezone.utc)


def _repo(tmp_path):
    repo = tmp_path / "repo"
    dst = repo / "website" / "src" / "data"
    dst.mkdir(parents=True)
    for fname in ("sources.json", "families.json", "notices.json", "board.json", "events.json", "recent.json", "overrides.json"):
        shutil.copy(SRC_DATA / fname, dst / fname)
    return repo


class DocOnlyFetcher:
    def __init__(self):
        self.calls = []

    def fetch(self, url, **kw):
        assert kw.get("keep_bytes") is True, "enrich must only fetch notice documents, never listing/news pages"
        self.calls.append(url)
        body = make_pdf(["Last date to apply online: 15.01.2027", "The examination will be held on 20.02.2027"])
        return FetchResult(ok=True, url=url, status=200, content=body, headers={"Content-Type": "application/pdf"})


def test_enrich_respects_doc_limit_publishes_three_snapshots_and_heartbeats(tmp_path):
    repo = _repo(tmp_path)
    worker = InMemoryWorker()
    live = _make_live([
        _notice("n1", "UPSC Civil Services Notification 2027", "https://upsc.gov.in/doc1.pdf"),
        _notice("n2", "UPSC Engineering Services Notification 2027", "https://upsc.gov.in/doc2.pdf"),
    ])
    curated, failures, _ = rebuild_curated(repo, live, None, NOW)
    assert failures == []
    worker.put_raw("live", live)
    worker.put_raw("curated", curated)
    worker.put_raw("android-feed", build_android_feed(live, iso_z(NOW)))

    fetcher = DocOnlyFetcher()
    code, report = run_enrich(repo, worker, NOW + dt.timedelta(minutes=10), doc_limit=1, fetcher=fetcher)
    assert code == 0
    assert len(fetcher.calls) == 1
    assert report["documents"]["read"] == 1
    assert report["documents"]["dated"] == 1
    assert set(report["publish"]["results"].keys()) == {"live", "curated", "android-feed"}
    assert "news" not in report["publish"]["results"]

    # Second pass with doc_limit=0 performs unchanged heartbeat
    code2, report2 = run_enrich(repo, worker, NOW + dt.timedelta(minutes=20), doc_limit=0, fetcher=fetcher)
    assert code2 == 0
    assert len(fetcher.calls) == 1
    assert report2["publish"]["results"]["live"]["unchanged"] is True
    assert report2["publish"]["results"]["curated"]["unchanged"] is True
    assert report2["publish"]["results"]["android-feed"]["unchanged"] is True


def test_enrich_holds_on_curated_gate_failure(tmp_path, monkeypatch):
    repo = _repo(tmp_path)
    worker = InMemoryWorker()
    live = _make_live([_notice("n1", "UPSC Civil Services Notification 2027", "https://upsc.gov.in/doc1.pdf")])
    curated, _, _ = rebuild_curated(repo, live, None, NOW)
    worker.put_raw("live", live)
    worker.put_raw("curated", curated)
    orig_cur = worker.store["curated"]["body"]

    import pipeline.publish as pub_mod
    monkeypatch.setattr(pub_mod, "rebuild_curated", lambda *a, **k: (curated, ["volume: drop"], b"{}"))
    code, report = run_enrich(repo, worker, NOW + dt.timedelta(minutes=5), doc_limit=0, fetcher=DocOnlyFetcher())
    assert code == 2
    assert report["curatedGateFailures"] == ["volume: drop"]
    assert worker.store["curated"]["body"] == orig_cur
