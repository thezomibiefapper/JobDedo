from pipeline.snapshots import (
    MAX_ANDROID_FEED_ITEMS,
    MAX_ANDROID_NEWS_ITEMS,
    build_android_feed,
    canonicalize_url,
    validate_android_feed,
)


def test_canonicalize_url_matches_android_semantics():
    assert (
        canonicalize_url("HTTPS://UPSC.GOV.IN:443/Notice/?utm_source=x&fbclid=1&b=2&a=1&ref=foo&amp=1#top")
        == "https://upsc.gov.in/Notice?b=2&a=1"
    )
    assert canonicalize_url("http://example.nic.in:80/") == "http://example.nic.in/"
    assert canonicalize_url("https://ssc.gov.in/api/notices/?gclid=abc&mc_cid=1&mc_eid=2") == "https://ssc.gov.in/api/notices"


def test_build_android_feed_orders_official_first_dedupes_and_excludes_held():
    live = {
        "notices": [
            {
                "id": "n1",
                "sourceId": "upsc",
                "sourceName": "UPSC",
                "title": "Recruitment Notification for Assistant Engineer",
                "url": "https://UPSC.gov.in/notice.pdf?utm_source=share#frag",
                "kind": "notification",
                "publishedOn": "2026-12-18",
                "firstSeenAt": "2026-12-18T10:00:00Z",
                "docDates": [
                    {"stage": "application_end", "date": "2027-01-15", "confidence": "official", "note": "Last date"},
                    {"stage": "exam", "date": "2027-03-10", "confidence": "expected"},
                ],
                "docInfo": {"vacancies": "42", "advtNo": "01/2027"},
            }
        ],
        "news": {
            "items": [
                {
                    "id": "dup",
                    "title": "Duplicate news pointing to same official PDF",
                    "officialUrl": "https://upsc.gov.in/notice.pdf/",
                    "category": "Notification",
                    "conductingBody": "UPSC",
                    "verificationStatus": "TRIPLE_VERIFIED",
                },
                {
                    "id": "held",
                    "title": "Unverified rumour",
                    "officialUrl": "https://ssc.gov.in/rumour.pdf",
                    "category": "Notification",
                    "conductingBody": "SSC",
                    "verificationStatus": "UNVERIFIED_HELD",
                },
                {
                    "id": "valid-news",
                    "title": "IBPS Clerk Prelims Result 2026 Out",
                    "officialUrl": "https://www.ibps.in/result-2026",
                    "category": "Result",
                    "kind": "result",
                    "conductingBody": "IBPS",
                    "verificationStatus": "DOUBLE_VERIFIED",
                    "checkedAt": "18 Dec 2026, 21:36 IST",
                    "googleCrossChecked": True,
                    "officialPortalLive": True,
                },
                {
                    "id": "bad-kind-news",
                    "title": "NTA Notice 2026",
                    "officialUrl": "https://nta.ac.in/n2",
                    "category": "Notification",
                    "kind": "notification",
                    "conductingBody": "NTA",
                    "verificationStatus": "TRIPLE_VERIFIED",
                },
            ]
        },
    }

    feed = build_android_feed(live, "2026-12-18T10:05:00Z")
    assert validate_android_feed(feed) == []
    assert feed["schemaVersion"] == 1
    assert len(feed["contentHash"]) == 16
    assert [it["id"] for it in feed["items"]] == ["official:n1", "news:valid-news", "news:bad-kind-news"]

    official = feed["items"][0]
    assert official["item_type"] == "official_notice"
    assert official["verificationStatus"] == "OFFICIAL_SOURCE"
    assert official["kind"] == "notification"
    assert official["published_at"] == "2026-12-18"
    assert official["vacancies"] == "42"
    assert official["advt_no"] == "01/2027"
    assert "family_id" not in official
    assert official["dates"][0] == {"stage": "application_end", "date": "2027-01-15", "confidence": "official", "note": "Last date"}
    assert official["dates"][1]["note"] == ""

    news_item = feed["items"][1]
    assert news_item["item_type"] == "verified_news"
    assert news_item["kind"] == "result"
    assert "published_at" not in news_item

    assert "kind" not in feed["items"][2]


def test_build_android_feed_caps_news_items_and_validate_catches_bad_payloads():
    news_items = [
        {
            "id": f"item-{i}",
            "title": f"Notice {i}",
            "officialUrl": f"https://upsc.gov.in/n/{i}",
            "category": "Notification",
            "conductingBody": "UPSC",
            "verificationStatus": "TRIPLE_VERIFIED",
        }
        for i in range(100)
    ]
    feed = build_android_feed({"notices": [], "news": {"items": news_items}}, "2026-12-18T10:05:00Z")
    assert len(feed["items"]) == MAX_ANDROID_NEWS_ITEMS
    assert validate_android_feed(feed) == []

    bad = dict(feed, items=[dict(feed["items"][0], verificationStatus="UNVERIFIED_HELD")])
    assert any("verificationStatus" in p for p in validate_android_feed(bad))

    bad_url = dict(feed, items=[dict(feed["items"][0], official_url="javascript:alert(1)")])
    assert any("official_url" in p for p in validate_android_feed(bad_url))

    bad_date = dict(feed, items=[dict(feed["items"][0], dates=[{"stage": "exam", "date": "2026-02-30", "confidence": "official", "note": ""}])])
    assert any("dates.date" in p for p in validate_android_feed(bad_date))

    too_many = dict(feed, items=[feed["items"][0]] * (MAX_ANDROID_FEED_ITEMS + 1))
    assert any("cap" in p for p in validate_android_feed(too_many))
