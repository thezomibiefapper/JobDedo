import copy
import datetime as dt
import json
import pathlib
import shutil

from pipeline.common import iso_z, pretty_json
from pipeline.publish import publish_snapshots, pull_baselines
from pipeline.snapshots import (
    build_android_feed,
    merge_enrichment_into_live,
    merge_live,
    recompute_live_stats_and_hash,
    semantic_etag,
    snapshot_content_hash,
)
from pipeline.worker import IngestReply, SnapshotReply, WorkerConflict

REPO = pathlib.Path(__file__).resolve().parents[2]
SRC_DATA = REPO / "website" / "src" / "data"
NOW = dt.datetime(2026, 12, 18, 10, 0, tzinfo=dt.timezone.utc)


def _notice(nid, title, url, *, doc_dates=None, doc_info=None, doc_version=None, doc_checked=None, doc_attempts=0):
    n = {
        "id": nid,
        "sourceId": "upsc",
        "sourceName": "UPSC",
        "title": title,
        "url": url,
        "linkKind": "notice",
        "kind": "notification",
        "publishedOn": "2026-12-18",
        "firstSeenAt": iso_z(NOW),
        "lastSeenAt": iso_z(NOW),
        "backfill": False,
        "integrity": "verified-tls",
        "dates": [],
    }
    if doc_dates is not None:
        n["docDates"] = doc_dates
    if doc_info is not None:
        n["docInfo"] = doc_info
    if doc_version is not None:
        n["docVersion"] = doc_version
    if doc_checked is not None:
        n["docChecked"] = doc_checked
    if doc_attempts:
        n["docAttempts"] = doc_attempts
    return n


def _make_live(notices, *, now=NOW, news_items=None):
    live = {
        "schemaVersion": 1,
        "generatedAt": iso_z(now),
        "lastChangeAt": iso_z(now),
        "contentHash": "",
        "stats": {},
        "news": {
            "schemaVersion": 2,
            "generatedAt": iso_z(now),
            "lastCheckedIst": "18 Dec 2026, 15:30 IST",
            "contentHash": "1111222233334444",
            "items": news_items or [],
        },
        "notices": notices,
        "sources": [
            {
                "id": "upsc",
                "name": "UPSC",
                "tier": 1,
                "parser": "rss",
                "cadence": "1h",
                "enabled": True,
                "status": "ok",
                "lastAttemptAt": iso_z(now),
                "lastSuccessAt": iso_z(now),
                "lastChangeAt": iso_z(now),
                "consecutiveFailures": 0,
                "lastFailureKind": None,
                "lastError": None,
                "itemsSeen": len(notices),
                "itemsHistory": [],
                "etag": None,
                "lastModified": None,
                "contentHash": None,
                "tlsRelaxed": False,
            }
        ],
    }
    return recompute_live_stats_and_hash(live, now)


class InMemoryWorker:
    def __init__(self):
        self.store: dict[str, dict] = {}
        self.calls: list[tuple[str, str | None]] = []
        self.always_conflict = False

    def put_raw(self, name, doc, checked_at="2026-12-18T10:00:00Z"):
        body = pretty_json(doc).encode("utf-8")
        etag = semantic_etag(name, doc)
        chash = snapshot_content_hash(name, doc)
        self.store[name] = {
            "body": body,
            "etag": etag,
            "contentHash": chash,
            "generatedAt": doc.get("generatedAt", checked_at),
            "checkedAt": checked_at,
        }
        return etag

    def manifest(self):
        return {
            "generatedAt": iso_z(NOW),
            "snapshots": {
                k: {
                    "name": k,
                    "etag": v["etag"],
                    "contentHash": v["contentHash"],
                    "generatedAt": v["generatedAt"],
                    "checkedAt": v["checkedAt"],
                    "size": len(v["body"]),
                    "url": f"/v1/{k}",
                }
                for k, v in self.store.items()
            },
        }

    def get_snapshot(self, name, *, if_none_match=None):
        row = self.store.get(name)
        if not row:
            return None
        return SnapshotReply(
            name=name,
            body_bytes=row["body"],
            etag=row["etag"],
            content_hash=row["contentHash"],
            generated_at=row["generatedAt"],
            checked_at=row["checkedAt"],
        )

    def ingest(self, name, body, *, etag, content_hash, generated_at, base_etag=None):
        self.calls.append((name, base_etag))
        existing = self.store.get(name)
        if self.always_conflict:
            cur_etag = existing["etag"] if existing else etag
            raise WorkerConflict("forced conflict", current_etag=cur_etag, checked_at=iso_z(NOW))
        if base_etag is not None:
            if not existing or existing["etag"] != base_etag:
                raise WorkerConflict(
                    "etag_mismatch",
                    current_etag=existing["etag"] if existing else None,
                    checked_at=existing["checkedAt"] if existing else None,
                )
            if etag == base_etag:
                existing["checkedAt"] = iso_z(NOW + dt.timedelta(minutes=5))
                return IngestReply(True, name, etag, existing["contentHash"], existing["generatedAt"], existing["checkedAt"], True, len(existing["body"]))
        elif existing and existing["etag"] == etag:
            existing["checkedAt"] = iso_z(NOW + dt.timedelta(minutes=5))
            return IngestReply(True, name, etag, existing["contentHash"], existing["generatedAt"], existing["checkedAt"], True, len(existing["body"]))

        self.store[name] = {
            "body": body,
            "etag": etag,
            "contentHash": content_hash,
            "generatedAt": generated_at,
            "checkedAt": iso_z(NOW + dt.timedelta(minutes=5)),
        }
        return IngestReply(True, name, etag, content_hash, generated_at, self.store[name]["checkedAt"], False, len(body))


def _make_repo(tmp_path):
    repo = tmp_path / "repo"
    dst = repo / "website" / "src" / "data"
    dst.mkdir(parents=True)
    for fname in ("sources.json", "families.json", "notices.json", "board.json", "events.json", "recent.json", "overrides.json"):
        shutil.copy(SRC_DATA / fname, dst / fname)
    return repo


def test_lost_update_409_merge_unions_fast_and_full_notices(tmp_path):
    worker = InMemoryWorker()
    b0 = _make_live([_notice("base", "Base Notification 2026", "https://upsc.gov.in/base.pdf")])
    e0 = worker.put_raw("live", b0)
    worker.put_raw("android-feed", build_android_feed(b0, iso_z(NOW)))

    # Full run pulls baseline B0 at E0
    data_dir = tmp_path / "data"
    state_file = tmp_path / "state.json"
    rc, _ = pull_baselines(worker, data_dir, state_file, require_worker=True, now=NOW)
    assert rc == 0

    # Fast lane runs concurrently and adds notice A -> E1
    fast_live = _make_live(
        [
            _notice("base", "Base Notification 2026", "https://upsc.gov.in/base.pdf"),
            _notice("fast-a", "Fast Watch Recruitment Notice A", "https://upsc.gov.in/a.pdf"),
        ],
        now=NOW + dt.timedelta(minutes=2),
    )
    worker.put_raw("live", fast_live)

    # Stale full/fast writer adds notice F and docDates on base, then publishes against stale E0
    ours = _make_live(
        [
            _notice(
                "base",
                "Base Notification 2026",
                "https://upsc.gov.in/base.pdf",
                doc_dates=[{"stage": "exam", "date": "2027-02-20", "confidence": "official", "note": "Exam"}],
                doc_info={"vacancies": "50"},
                doc_version=3,
                doc_checked=iso_z(NOW + dt.timedelta(minutes=1)),
                doc_attempts=1,
            ),
            _notice("full-f", "Full Scan Recruitment Notice F", "https://upsc.gov.in/f.pdf"),
        ],
        now=NOW + dt.timedelta(minutes=3),
    )
    (data_dir / "live.json").write_text(pretty_json(ours), encoding="utf-8")

    code, report = publish_snapshots(
        worker,
        data_dir,
        state_file,
        mode="fast",
        now=NOW + dt.timedelta(minutes=4),
        baseline_live=b0,
        sleep_fn=lambda _: None,
    )
    assert code == 0 and report["ok"] is True
    assert report["results"]["live"]["attempts"] == 2

    final_live = json.loads(worker.store["live"]["body"].decode("utf-8"))
    ids = {n["id"] for n in final_live["notices"]}
    assert ids == {"base", "fast-a", "full-f"}
    base_rec = next(n for n in final_live["notices"] if n["id"] == "base")
    assert base_rec["docDates"][0]["date"] == "2027-02-20"
    assert base_rec["docInfo"]["vacancies"] == "50"
    assert worker.store["live"]["etag"] != e0

    final_feed = json.loads(worker.store["android-feed"]["body"].decode("utf-8"))
    assert {it["id"] for it in final_feed["items"]} == {"official:base", "official:fast-a", "official:full-f"}


def test_enrichment_merge_never_drops_fast_notice_or_alters_sources():
    latest = _make_live([
        _notice("n1", "Notice One", "https://upsc.gov.in/1.pdf"),
        _notice("fast-new", "Fast Notice Two", "https://upsc.gov.in/2.pdf"),
    ])
    enriched = _make_live([
        _notice(
            "n1",
            "Notice One",
            "https://upsc.gov.in/1.pdf",
            doc_dates=[{"stage": "application_end", "date": "2027-01-31", "confidence": "official", "note": ""}],
            doc_version=3,
            doc_checked=iso_z(NOW),
            doc_attempts=1,
        )
    ])
    merged = merge_enrichment_into_live(latest, enriched, NOW + dt.timedelta(minutes=1))
    assert {n["id"] for n in merged["notices"]} == {"n1", "fast-new"}
    assert next(n for n in merged["notices"] if n["id"] == "n1")["docDates"][0]["date"] == "2027-01-31"


def test_fast_merge_does_not_erase_existing_doc_dates_and_heartbeat_preserves_body(tmp_path):
    dated_latest = _make_live([
        _notice(
            "n1",
            "Notice One",
            "https://upsc.gov.in/1.pdf",
            doc_dates=[{"stage": "exam", "date": "2027-03-01", "confidence": "official", "note": ""}],
            doc_info={"vacancies": "100"},
            doc_version=3,
            doc_checked=iso_z(NOW),
            doc_attempts=1,
        )
    ])
    fast_ours = _make_live([_notice("n1", "Notice One", "https://upsc.gov.in/1.pdf")])
    merged = merge_live(None, fast_ours, dated_latest, NOW + dt.timedelta(minutes=5), mode="fast")
    assert merged["notices"][0]["docDates"][0]["date"] == "2027-03-01"
    assert merged["notices"][0]["docInfo"]["vacancies"] == "100"

    # Heartbeat test
    worker = InMemoryWorker()
    worker.put_raw("live", dated_latest)
    orig_body = worker.store["live"]["body"]
    data_dir = tmp_path / "hb"
    state_file = tmp_path / "hb-state.json"
    pull_baselines(worker, data_dir, state_file, require_worker=True, now=NOW)
    bumped = copy.deepcopy(dated_latest)
    bumped["generatedAt"] = iso_z(NOW + dt.timedelta(minutes=10))
    (data_dir / "live.json").write_text(pretty_json(bumped), encoding="utf-8")
    code, report = publish_snapshots(worker, data_dir, state_file, mode="fast", now=NOW + dt.timedelta(minutes=10))
    assert code == 0 and report["results"]["live"]["unchanged"] is True
    assert worker.store["live"]["body"] == orig_body


def test_repeated_conflicts_fail_without_overwriting(tmp_path):
    worker = InMemoryWorker()
    live = _make_live([_notice("n1", "Notice One", "https://upsc.gov.in/1.pdf")])
    worker.put_raw("live", live)
    orig = worker.store["live"]["body"]
    data_dir = tmp_path / "cf"
    state_file = tmp_path / "cf-state.json"
    pull_baselines(worker, data_dir, state_file, require_worker=True, now=NOW)
    worker.always_conflict = True
    code, report = publish_snapshots(worker, data_dir, state_file, mode="fast", now=NOW, sleep_fn=lambda _: None)
    assert code == 1 and "Conflict unresolved" in report["error"]
    assert worker.store["live"]["body"] == orig
    assert len([c for c in worker.calls if c[0] == "live"]) == 4


def test_full_publish_recomputes_curated_on_live_conflict(tmp_path):
    repo = _make_repo(tmp_path)
    worker = InMemoryWorker()
    live = _make_live([_notice("n1", "UPSC Civil Services Notification 2027", "https://upsc.gov.in/1.pdf")])
    from pipeline.publish import rebuild_curated
    curated, failures, _ = rebuild_curated(repo, live, None, NOW)
    assert failures == []
    worker.put_raw("live", live)
    worker.put_raw("curated", curated)
    worker.put_raw("news", live["news"])
    worker.put_raw("android-feed", build_android_feed(live, iso_z(NOW)))

    data_dir = tmp_path / "full"
    state_file = tmp_path / "full-state.json"
    pull_baselines(worker, data_dir, state_file, require_worker=True, now=NOW)

    # Simulate concurrent fast notice pushed to Worker
    concurrent = _make_live([
        _notice("n1", "UPSC Civil Services Notification 2027", "https://upsc.gov.in/1.pdf"),
        _notice("n2", "UPSC Engineering Services Notification 2027", "https://upsc.gov.in/2.pdf"),
    ])
    worker.put_raw("live", concurrent)

    code, report = publish_snapshots(
        worker,
        data_dir,
        state_file,
        mode="full",
        repo_root=repo,
        now=NOW + dt.timedelta(minutes=5),
        sleep_fn=lambda _: None,
    )
    assert code == 0 and report["ok"] is True
    final_live = json.loads(worker.store["live"]["body"].decode("utf-8"))
    assert {n["id"] for n in final_live["notices"]} == {"n1", "n2"}
