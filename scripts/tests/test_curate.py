"""Tests for the curated layer (scripts/pipeline/curate.py & outputs.check_curated_gates)."""
from __future__ import annotations

import datetime as dt

from pipeline.curate import curate_live, match_family
from pipeline.outputs import check_curated_gates, validate_curated

UTC = dt.timezone.utc

FAMILIES = [
    {
        "id": "upsc-nda",
        "slug": "upsc-nda",
        "name": "UPSC NDA & NA",
        "org_id": "upsc",
        "org_abbr": "UPSC",
        "org_kind": "central",
        "sector": "police_defence",
        "state_code": None,
        "qualification_level": "12th Pass",
        "category": "exam",
    },
    {
        "id": "upsc-cse",
        "slug": "upsc-cse",
        "name": "UPSC Civil Services (CSE / IAS)",
        "org_id": "upsc",
        "org_abbr": "UPSC",
        "org_kind": "central",
        "sector": "central",
        "state_code": None,
        "qualification_level": "Graduate",
        "category": "exam",
    },
    {
        "id": "ssc-cgl",
        "slug": "ssc-cgl",
        "name": "SSC CGL",
        "org_id": "ssc",
        "org_abbr": "SSC",
        "org_kind": "central",
        "sector": "central",
        "state_code": None,
        "qualification_level": "Graduate",
        "category": "job",
    },
    {
        "id": "ugc-net",
        "slug": "ugc-net",
        "name": "UGC NET",
        "org_id": "nta",
        "org_abbr": "NTA",
        "org_kind": "central",
        "sector": "teaching",
        "state_code": None,
        "qualification_level": "Post Graduate",
        "category": "exam",
    },
]


def _now() -> dt.datetime:
    return dt.datetime(2026, 12, 18, 6, 0, tzinfo=UTC)


def test_new_notice_with_doc_dates_populates_board_events_recent():
    live = {
        "notices": [
            {
                "id": "n-nda-1",
                "sourceId": "upsc",
                "sourceName": "UPSC",
                "title": "UPSC NDA & NA Examination (I) 2027 Notification",
                "url": "https://upsc.gov.in/sites/default/files/nda-1-2027.pdf",
                "kind": "notification",
                "publishedOn": "2026-12-10",
                "firstSeenAt": "2026-12-10T06:00:00Z",
                "lastSeenAt": "2026-12-18T05:00:00Z",
                "docChecked": "2026-12-18T05:00:00Z",
                "docDates": [
                    {"stage": "application_end", "date": "2027-01-12", "confidence": "official"},
                    {"stage": "exam", "date": "2027-04-18", "confidence": "official"},
                ],
                "docInfo": {"advtNo": "01/2027-NDA", "vacancies": "400 Posts"},
            }
        ]
    }
    curated = curate_live(live, FAMILIES, _now())
    assert validate_curated(curated) == []
    assert curated["stats"]["noticesCount"] == 1
    assert curated["stats"]["boardCount"] == 2
    assert curated["stats"]["unclassifiedCount"] == 0

    slug = next(iter(curated["notices"]))
    notice = curated["notices"][slug]
    assert notice["family"] == "upsc-nda"
    assert notice["provenance"] == "official_notice"
    assert notice["advt_no"] == "01/2027-NDA"
    assert all(b["daysLeft"] == 0 for b in curated["board"])
    assert curated["recent"][0]["slug"] == slug


def test_corrigendum_supersedes_older_dates_and_keeps_history():
    live = {
        "notices": [
            {
                "id": "n-cgl-1",
                "sourceId": "ssc",
                "sourceName": "SSC",
                "title": "Combined Graduate Level Examination (CGL) 2027 Advt No. HQ-CGL/2027",
                "url": "https://ssc.gov.in/cgl-2027.pdf",
                "kind": "notification",
                "firstSeenAt": "2026-12-01T06:00:00Z",
                "lastSeenAt": "2026-12-18T05:00:00Z",
                "docChecked": "2026-12-01T06:00:00Z",
                "docDates": [
                    {"stage": "application_end", "date": "2027-01-10", "confidence": "official"},
                ],
                "docInfo": {"advtNo": "HQ-CGL/2027"},
            },
            {
                "id": "n-cgl-corr",
                "sourceId": "ssc",
                "sourceName": "SSC",
                "title": "Corrigendum: Combined Graduate Level Examination (CGL) 2027 Advt No. HQ-CGL/2027 last date extended",
                "url": "https://ssc.gov.in/cgl-2027-corrigendum.pdf",
                "kind": "corrigendum",
                "firstSeenAt": "2026-12-15T06:00:00Z",
                "lastSeenAt": "2026-12-18T05:00:00Z",
                "docChecked": "2026-12-15T06:00:00Z",
                "docDates": [
                    {"stage": "application_end", "date": "2027-01-25", "confidence": "official"},
                ],
                "docInfo": {"advtNo": "HQ-CGL/2027", "revision": True},
            },
        ]
    }
    curated = curate_live(live, FAMILIES, _now())
    orig_slug = next(s for s, n in curated["notices"].items() if n["kind"] != "corrigendum")
    orig = curated["notices"][orig_slug]
    assert orig["dates"][0]["date"] == "2027-01-25"
    assert len(orig["history"]) == 1
    assert orig["history"][0]["oldDate"] == "2027-01-10"
    assert orig["history"][0]["newDate"] == "2027-01-25"
    assert len(orig["revisions"]) == 1
    board_rows = [b for b in curated["board"] if b["slug"] == orig_slug]
    assert len(board_rows) == 1
    assert board_rows[0]["date"] == "2027-01-25"
    assert board_rows[0]["revised"] is True


def test_admit_card_or_result_dates_do_not_become_board_milestones():
    live = {
        "notices": [
            {
                "id": "n-nda-admit",
                "sourceId": "upsc",
                "sourceName": "UPSC",
                "title": "UPSC NDA & NA Examination (I) 2027 Admit Card",
                "url": "https://upsc.gov.in/sites/default/files/nda-1-2027-admit-card.pdf",
                "kind": "notification",
                "firstSeenAt": "2026-12-10T06:00:00Z",
                "lastSeenAt": "2026-12-18T05:00:00Z",
                "docChecked": "2026-12-18T05:00:00Z",
                "docDates": [
                    {"stage": "admit_card", "date": "2027-01-05", "confidence": "official"},
                    {"stage": "exam", "date": "2027-02-07", "confidence": "official"},
                ],
            }
        ]
    }
    curated = curate_live(live, FAMILIES, _now())
    assert [b["date"] for b in curated["board"]] == ["2027-02-07"]
    slug = next(iter(curated["notices"]))
    assert {d["stage"] for d in curated["notices"][slug]["dates"]} == {"admit_card", "exam"}


def test_notice_without_doc_dates_does_not_invent_dates():
    live = {
        "notices": [
            {
                "id": "n-ugc-nodates",
                "sourceId": "ugcnet",
                "sourceName": "UGC NET",
                "title": "UGC NET December 2026 City Intimation Slip Notice",
                "url": "https://ugcnet.nta.nic.in/city-slip.pdf",
                "kind": "notification",
                "firstSeenAt": "2026-12-17T06:00:00Z",
                "lastSeenAt": "2026-12-18T05:00:00Z",
                "docDates": [],
            }
        ]
    }
    curated = curate_live(live, FAMILIES, _now())
    assert len(curated["notices"]) == 1
    assert len(curated["board"]) == 0
    slug = next(iter(curated["notices"]))
    assert curated["notices"][slug]["dates"] == []


def test_unmatched_notice_goes_to_unclassified():
    live = {
        "notices": [
            {
                "id": "n-misc-upsc",
                "sourceId": "upsc",
                "sourceName": "UPSC",
                "title": "Engagement of retired officers on contract basis in UPSC",
                "url": "https://upsc.gov.in/contract-2027.pdf",
                "kind": "notification",
                "firstSeenAt": "2026-12-18T05:00:00Z",
                "lastSeenAt": "2026-12-18T05:00:00Z",
                "docDates": [],
            }
        ]
    }
    assert match_family(live["notices"][0], FAMILIES) is None
    curated = curate_live(live, FAMILIES, _now())
    assert curated["stats"]["unclassifiedCount"] == 1
    assert curated["unclassified"][0]["id"] == "n-misc-upsc"
    assert curated["notices"] == {}


def test_overrides_win_and_stale_overrides_are_reported():
    base_notices = {
        "upsc-cse-2027": {
            "slug": "upsc-cse-2027",
            "title": "UPSC CSE 2027",
            "family": "upsc-cse",
            "org": "UPSC",
            "sector": "central",
            "kind": "exam",
            "official_url": "https://upsc.gov.in/",
            "dates": [{"stage": "exam", "date": "2027-05-23", "confidence": "official", "note": "Prelims"}],
        }
    }
    base_board = [
        {
            "id": "b-1",
            "family": "upsc-cse",
            "kind": "exam",
            "sector": "central",
            "state": "",
            "qualification": "Graduate",
            "mode": "Online",
            "ageHint": "21-32",
            "daysLeft": 99,
            "displayTitle": "UPSC CSE 2027",
            "title": "UPSC CSE 2027",
            "slug": "upsc-cse-2027",
            "orgLine": "UPSC · Exam · 23 May 2027",
            "emblem": "/static/img/emblem-officer.jpg",
            "daysNum": "99",
            "daysSub": "DAYS LEFT",
            "tags": ["Official date"],
            "officialUrl": "https://upsc.gov.in/",
            "date": "2027-05-23",
            "note": "Prelims",
            "readout": "Select a bubble",
        }
    ]
    overrides = {
        "upsc-cse-2027": {"title": "UPSC CSE 2027 (Owner Verified)", "vacancies": "1105 Posts"},
        "deleted-old-slug": {"title": "Stale entry"},
    }
    curated = curate_live(
        {"notices": []},
        FAMILIES,
        _now(),
        base_notices=base_notices,
        base_board=base_board,
        overrides=overrides,
    )
    assert curated["notices"]["upsc-cse-2027"]["title"] == "UPSC CSE 2027 (Owner Verified)"
    assert curated["notices"]["upsc-cse-2027"]["provenance"] == "owner_override"
    assert curated["board"][0]["title"] == "UPSC CSE 2027 (Owner Verified)"
    assert curated["board"][0]["daysLeft"] == 0
    assert curated["staleOverrides"] == ["deleted-old-slug"]


def test_expired_events_move_to_archived():
    base_notices = {
        "old-exam": {
            "slug": "old-exam",
            "title": "Old Exam",
            "family": "ssc-cgl",
            "org": "SSC",
            "sector": "central",
            "kind": "job",
            "official_url": "https://ssc.gov.in/",
            "dates": [{"stage": "exam", "date": "2026-10-01", "confidence": "official", "note": "Past"}],
        },
        "upcoming-exam": {
            "slug": "upcoming-exam",
            "title": "Upcoming Exam",
            "family": "ssc-cgl",
            "org": "SSC",
            "sector": "central",
            "kind": "job",
            "official_url": "https://ssc.gov.in/",
            "dates": [{"stage": "exam", "date": "2027-02-01", "confidence": "official", "note": "Future"}],
        },
    }
    curated = curate_live({"notices": []}, FAMILIES, _now(), base_notices=base_notices)
    assert [b["slug"] for b in curated["board"]] == ["upcoming-exam"]
    assert [a["slug"] for a in curated["archived"]] == ["old-exam"]


def test_curated_shrink_gate_holds_publish_below_70_percent():
    def _mk_board(count: int) -> list[dict]:
        return [
            {
                "id": f"id-{i}",
                "family": "ssc-cgl",
                "kind": "job",
                "sector": "central",
                "state": "",
                "qualification": "Graduate",
                "mode": "Online",
                "ageHint": "18-30",
                "daysLeft": 0,
                "displayTitle": f"Exam {i}",
                "title": f"Exam {i}",
                "slug": f"slug-{i}",
                "orgLine": "SSC · Exam · 1 Feb 2027",
                "emblem": "/static/img/emblem-officer.jpg",
                "daysNum": "",
                "daysSub": "",
                "tags": [],
                "officialUrl": "https://ssc.gov.in/",
                "date": "2027-02-01",
                "note": "Official",
                "readout": "Select",
            }
            for i in range(count)
        ]

    def _mk_notices(count: int) -> dict:
        return {
            f"slug-{i}": {"slug": f"slug-{i}", "title": f"Exam {i}", "official_url": "https://ssc.gov.in/", "dates": []}
            for i in range(count)
        }

    prev = {
        "schemaVersion": 1,
        "generatedAt": "2026-12-18T05:00:00Z",
        "lastChangeAt": "2026-12-18T05:00:00Z",
        "contentHash": "abc123",
        "notices": _mk_notices(10),
        "board": _mk_board(10),
        "events": [],
        "recent": [],
        "unclassified": [],
        "archived": [],
    }
    shrunk = dict(prev)
    shrunk["board"] = _mk_board(6)  # 60% < 70%
    shrunk["notices"] = _mk_notices(6)
    failures = check_curated_gates(shrunk, prev, size_bytes=10_000)
    assert any("<70%" in f for f in failures)

    ok_doc = dict(prev)
    ok_doc["board"] = _mk_board(8)  # 80% >= 70%
    ok_doc["notices"] = _mk_notices(8)
    assert check_curated_gates(ok_doc, prev, size_bytes=10_000) == []
