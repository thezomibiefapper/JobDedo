import copy
import datetime as dt

import pytest

from pipeline.snapshots import (
    MAX_SNAPSHOT_BYTES,
    canonical_json,
    encode_snapshot,
    semantic_etag,
    semantic_view,
    snapshot_content_hash,
)


def _live_sample():
    return {
        "schemaVersion": 1,
        "generatedAt": "2026-12-18T10:00:00Z",
        "lastChangeAt": "2026-12-18T09:00:00Z",
        "checkedAt": "2026-12-18T10:01:00Z",
        "contentHash": "0123456789abcdef",
        "stats": {"sourcesTotal": 1, "sourcesOk": 1, "noticesTotal": 1, "newsItems": 1},
        "notices": [
            {
                "id": "n1",
                "sourceId": "upsc",
                "sourceName": "UPSC",
                "title": "Recruitment Notification for Assistant Engineer 2027",
                "url": "https://upsc.gov.in/n1.pdf",
                "linkKind": "notice",
                "kind": "notification",
                "publishedOn": "2026-12-18",
                "firstSeenAt": "2026-12-18T09:00:00Z",
                "lastSeenAt": "2026-12-18T10:00:00Z",
                "integrity": "verified-tls",
                "docDates": [],
                "docInfo": {},
            }
        ],
        "sources": [
            {
                "id": "upsc",
                "status": "ok",
                "lastAttemptAt": "2026-12-18T10:00:00Z",
                "lastSuccessAt": "2026-12-18T10:00:00Z",
                "lastChangeAt": "2026-12-18T09:00:00Z",
                "itemsSeen": 1,
            }
        ],
        "news": {
            "lastCheckedIst": "18 Dec 2026, 15:30 IST",
            "contentHash": "1111222233334444",
            "items": [
                {
                    "id": "news1",
                    "title": "UPSC CSE Notification 2027",
                    "category": "Notification",
                    "conductingBody": "UPSC",
                    "officialUrl": "https://upsc.gov.in/cse.pdf",
                    "verificationStatus": "TRIPLE_VERIFIED",
                    "checkedAt": "18 Dec 2026, 15:30 IST",
                    "firstSeenAt": "2026-12-18T09:00:00Z",
                    "lastVerifiedAt": "2026-12-18T10:00:00Z",
                }
            ],
        },
    }


def test_semantic_etag_ignores_volatile_timestamps_for_all_four_snapshots():
    live = _live_sample()
    live_mut = copy.deepcopy(live)
    live_mut["generatedAt"] = "2026-12-18T12:00:00Z"
    live_mut["lastChangeAt"] = "2026-12-18T12:00:00Z"
    live_mut["checkedAt"] = "2026-12-18T12:00:00Z"
    live_mut["notices"][0]["lastSeenAt"] = "2026-12-18T12:00:00Z"
    live_mut["sources"][0]["lastAttemptAt"] = "2026-12-18T12:00:00Z"
    live_mut["sources"][0]["lastSuccessAt"] = "2026-12-18T12:00:00Z"
    live_mut["sources"][0]["lastChangeAt"] = "2026-12-18T12:00:00Z"
    live_mut["news"]["lastCheckedIst"] = "18 Dec 2026, 17:30 IST"
    live_mut["news"]["items"][0]["checkedAt"] = "18 Dec 2026, 17:30 IST"
    live_mut["news"]["items"][0]["firstSeenAt"] = "2026-12-18T11:00:00Z"
    live_mut["news"]["items"][0]["lastVerifiedAt"] = "2026-12-18T12:00:00Z"
    assert semantic_etag("live", live) == semantic_etag("live", live_mut)

    curated = {
        "schemaVersion": 1,
        "generatedAt": "2026-12-18T10:00:00Z",
        "lastChangeAt": "2026-12-18T09:00:00Z",
        "checkedAt": "2026-12-18T10:00:00Z",
        "contentHash": "aaaabbbbccccdddd",
        "notices": {
            "slug-1": {
                "title": "Exam",
                "last_verified_at": "2026-12-18T10:00:00Z",
                "docCheckedAt": "2026-12-18T10:00:00Z",
                "dates": [{"stage": "exam", "date": "2027-02-01"}],
                "history": [{"stage": "exam", "changedAt": "2026-12-18T10:00:00Z", "newDate": "2027-02-01"}],
                "revisions": [{"field": "exam", "changed_at": "2026-12-18T10:00:00Z", "new_val": "2027-02-01"}],
                "sources": [{"notice_id": "n1", "seen_at": "2026-12-18T10:00:00Z"}],
            }
        },
        "board": [{"slug": "slug-1", "date": "2027-02-01", "daysLeft": 0}],
        "events": [],
        "recent": [],
        "unclassified": [],
        "archived": [],
    }
    cur_mut = copy.deepcopy(curated)
    cur_mut["generatedAt"] = "2026-12-18T14:00:00Z"
    cur_mut["lastChangeAt"] = "2026-12-18T14:00:00Z"
    cur_mut["checkedAt"] = "2026-12-18T14:00:00Z"
    cur_mut["notices"]["slug-1"]["last_verified_at"] = "2026-12-18T14:00:00Z"
    cur_mut["notices"]["slug-1"]["docCheckedAt"] = "2026-12-18T14:00:00Z"
    cur_mut["notices"]["slug-1"]["history"][0]["changedAt"] = "2026-12-18T14:00:00Z"
    cur_mut["notices"]["slug-1"]["revisions"][0]["changed_at"] = "2026-12-18T14:00:00Z"
    cur_mut["notices"]["slug-1"]["sources"][0]["seen_at"] = "2026-12-18T14:00:00Z"
    assert semantic_etag("curated", curated) == semantic_etag("curated", cur_mut)

    news = copy.deepcopy(live["news"])
    news["generatedAt"] = "2026-12-18T10:00:00Z"
    news["lastChangeAt"] = "2026-12-18T09:00:00Z"
    news_mut = copy.deepcopy(news)
    news_mut["generatedAt"] = "2026-12-18T15:00:00Z"
    news_mut["lastChangeAt"] = "2026-12-18T15:00:00Z"
    news_mut["lastCheckedIst"] = "18 Dec 2026, 20:30 IST"
    news_mut["items"][0]["checkedAt"] = "18 Dec 2026, 20:30 IST"
    news_mut["items"][0]["firstSeenAt"] = "2026-12-18T15:00:00Z"
    news_mut["items"][0]["lastVerifiedAt"] = "2026-12-18T15:00:00Z"
    assert semantic_etag("news", news) == semantic_etag("news", news_mut)

    af = {
        "schemaVersion": 1,
        "generatedAt": "2026-12-18T10:00:00Z",
        "lastChangeAt": "2026-12-18T09:00:00Z",
        "contentHash": "aaaabbbbccccdddd",
        "items": [{"id": "official:n1", "title": "Notice", "checkedAt": "a", "firstSeenAt": "b", "lastVerifiedAt": "c"}],
    }
    af_mut = copy.deepcopy(af)
    af_mut["generatedAt"] = "2026-12-18T16:00:00Z"
    af_mut["lastChangeAt"] = "2026-12-18T16:00:00Z"
    af_mut["items"][0]["checkedAt"] = "x"
    af_mut["items"][0]["firstSeenAt"] = "y"
    af_mut["items"][0]["lastVerifiedAt"] = "z"
    assert semantic_etag("android-feed", af) == semantic_etag("android-feed", af_mut)


def test_semantic_etag_changes_on_meaningful_edits():
    base = _live_sample()
    base_etag = semantic_etag("live", base)

    # Adding a notice changes ETag
    with_notice = copy.deepcopy(base)
    with_notice["notices"].append(dict(base["notices"][0], id="n2", url="https://upsc.gov.in/n2.pdf"))
    assert semantic_etag("live", with_notice) != base_etag

    # Adding docDates changes ETag (even though live contentHash excludes docDates)
    with_dates = copy.deepcopy(base)
    with_dates["notices"][0]["docDates"] = [{"stage": "application_end", "date": "2027-01-15", "confidence": "official"}]
    assert semantic_etag("live", with_dates) != base_etag

    # Adding docInfo changes ETag
    with_info = copy.deepcopy(base)
    with_info["notices"][0]["docInfo"] = {"vacancies": "120"}
    assert semantic_etag("live", with_info) != base_etag

    # Source status ok -> failing changes ETag
    with_fail = copy.deepcopy(base)
    with_fail["sources"][0]["status"] = "failing"
    assert semantic_etag("live", with_fail) != base_etag

    # News verificationStatus change alters ETag
    with_news = copy.deepcopy(base)
    with_news["news"]["items"][0]["verificationStatus"] = "DOUBLE_VERIFIED"
    assert semantic_etag("live", with_news) != base_etag

    # Curated date change alters ETag
    c1 = {"notices": {"s": {"dates": [{"stage": "exam", "date": "2027-02-01"}]}}, "board": []}
    c2 = {"notices": {"s": {"dates": [{"stage": "exam", "date": "2027-02-08"}]}}, "board": []}
    assert semantic_etag("curated", c1) != semantic_etag("curated", c2)


def test_canonical_json_is_key_order_independent_and_encode_enforces_utf8_bytes():
    assert canonical_json({"b": 1, "a": {"d": 2, "c": 3}}) == canonical_json({"a": {"c": 3, "d": 2}, "b": 1})
    assert semantic_etag("live", {"a": 1, "b": 2}) == semantic_etag("live", {"b": 2, "a": 1})
    assert len(snapshot_content_hash("live", _live_sample())) == 16

    emoji_doc = {"text": "🚀" * 500_000}
    with pytest.raises(ValueError, match="exceeds limit"):
        encode_snapshot(emoji_doc)

    small = encode_snapshot({"ok": True})
    assert len(small) < MAX_SNAPSHOT_BYTES
    with pytest.raises(ValueError):
        semantic_view("bogus", {})
