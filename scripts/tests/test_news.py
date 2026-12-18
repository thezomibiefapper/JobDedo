import datetime as dt

import pytest

import verify_news_feed as v

NOW = dt.datetime(2026, 12, 15, 4, 0, tzinfo=dt.timezone.utc)  # 09:30 IST
HOUR = dt.timedelta(hours=1)

UPSC_ITEM = {
    "title": "UPSC Notification of Civil Services Examination, 2027",
    "source": "UPSC Official", "href": "https://upsc.gov.in/files/cse-2027.pdf", "officialDirect": "https://upsc.gov.in/files/cse-2027.pdf",
}
SSC_ITEM = {"title": "SSC Admit Card for Combined Graduate Level Examination 2026 Tier-II", "source": "SSC Official",
            "href": "https://ssc.gov.in", "officialDirect": "https://ssc.gov.in"}


@pytest.fixture()
def net(monkeypatch):
    """Replace every network touchpoint with controllable fakes."""
    state = {"official": [UPSC_ITEM], "official_health": {"UPSC Official RSS": True, "SSC Official API": False},
             "gnews": ([], True), "live": True, "audit_calls": 0, "audit_urls": ([], [])}
    monkeypatch.setattr(v, "fetch_official_direct_discoveries", lambda year: (list(state["official"]), dict(state["official_health"])))
    monkeypatch.setattr(v, "fetch_google_news_discovery", lambda year: (list(state["gnews"][0]), state["gnews"][1]))

    def fake_fetch_text(url, timeout=12, accept="", respect_robots=False):
        raise RuntimeError("http_4xx: HTTP 403")

    monkeypatch.setattr(v, "fetch_text", fake_fetch_text)
    monkeypatch.setattr(v, "probe_url", lambda url, timeout=8: {"live": state["live"], "status": 200 if state["live"] else None,
                                                                 "tlsWarning": False, "error": "" if state["live"] else "down", "snippet": ""})
    monkeypatch.setattr(v, "google_news_cross_check", lambda **kw: (False, ""))

    def fake_audit():
        state["audit_calls"] += 1
        return state["audit_urls"]

    monkeypatch.setattr(v, "collect_audit_urls", fake_audit)
    return state


def test_first_run_publishes_with_stable_metadata(net):
    out = v.build_payload({}, NOW)
    assert out["verificationStats"]["publishedCount"] == 1
    item = out["items"][0]
    assert item["verificationStatus"] == "DOUBLE_VERIFIED"
    assert item["firstSeenAt"] == "2026-12-15T04:00:00Z" and item["published_at"] == "2026-12-15"
    assert item["lastVerifiedAt"] == "2026-12-15T04:00:00Z" and item["carried"] is False
    assert out["generatedAt"] == "2026-12-15T04:00:00Z" and out["lastCheckedIst"] == "15 Dec 2026, 09:30 IST"
    assert out["schemaVersion"] == 2


def test_hourly_reruns_keep_identity_and_first_seen_but_refresh_verification(net):
    first = v.build_payload({}, NOW)
    second = v.build_payload(first, NOW + HOUR)
    a, b = first["items"][0], second["items"][0]
    assert a["id"] == b["id"] and a["firstSeenAt"] == b["firstSeenAt"] and a["published_at"] == b["published_at"]
    assert b["lastVerifiedAt"] == "2026-12-15T05:00:00Z"
    assert first["contentHash"] == second["contentHash"]  # timestamps don't change the content hash
    assert len(second["items"]) == 1


def test_published_date_stays_the_day_first_seen_even_days_later(net):
    first = v.build_payload({}, NOW)
    later = v.build_payload(first, NOW + dt.timedelta(days=3))
    assert later["items"][0]["published_at"] == "2026-12-15"


def test_upstream_outage_never_wipes_or_shrinks_the_feed(net):
    first = v.build_payload({}, NOW)
    net["official"] = []
    net["official_health"] = {"UPSC Official RSS": False, "SSC Official API": False}
    net["gnews"] = ([], False)
    out = v.build_payload(first, NOW + 2 * HOUR)
    assert [i["id"] for i in out["items"]] == [i["id"] for i in first["items"]]
    assert out["items"][0]["carried"] is True and out["preservedPreviousFeed"] is True
    assert out["items"][0]["lastVerifiedAt"] == "2026-12-15T04:00:00Z"  # not falsely refreshed
    assert out["verificationStats"]["carriedForward"] == 1 and out["verificationStats"]["newlyVerified"] == 0
    assert any("previously verified" in w for w in out["warnings"])
    net["official"] = [UPSC_ITEM]
    net["official_health"] = {"UPSC Official RSS": True, "SSC Official API": False}
    recovered = v.build_payload(out, NOW + 3 * HOUR)
    assert recovered["items"][0]["carried"] is False and recovered["preservedPreviousFeed"] is False


def test_carried_items_expire_after_the_ttl(net):
    first = v.build_payload({}, NOW)
    net["official"] = []
    inside = v.build_payload(first, NOW + dt.timedelta(days=v.ITEM_TTL_DAYS - 1))
    outside = v.build_payload(first, NOW + dt.timedelta(days=v.ITEM_TTL_DAYS + 1))
    assert len(inside["items"]) == 1 and outside["items"] == []


def test_unverified_candidates_are_held_not_published_or_carried(net):
    net["live"] = False  # official portal down + no corroboration => cannot be verified
    out = v.build_payload({}, NOW)
    assert out["items"] == [] and out["verificationStats"]["heldUnverified"] == 1
    later = v.build_payload(out, NOW + HOUR)
    assert later["items"] == []


def test_legacy_previous_feed_without_new_fields_is_upgraded_in_place(net):
    legacy = {"lastCheckedIst": "14 Dec 2026, 21:28 IST", "items": [
        {"id": "old-slug-id", "title": "SSC Admit Card for Combined Graduate Level Examination 2026 Tier-II", "category": "Admit Card",
         "conductingBody": "SSC", "officialDomain": "ssc.gov.in", "officialUrl": "https://ssc.gov.in", "published_at": "2026-12-14",
         "verificationStatus": "TRIPLE_VERIFIED", "checkedAt": "14 Dec 2026, 21:28 IST"}]}
    net["official"] = []
    out = v.build_payload(legacy, NOW)
    item = out["items"][0]
    assert item["carried"] is True and item["firstSeenAt"] == "2026-12-13T18:30:00Z"  # 14 Dec 00:00 IST
    assert item["lastVerifiedAt"].startswith("2026-12-14T15:58")  # derived from lastCheckedIst (IST -> UTC)
    assert item["published_at"] == "2026-12-14"


def test_legacy_item_that_is_reverified_keeps_its_old_id_and_date(net):
    legacy = {"lastCheckedIst": "14 Dec 2026, 21:28 IST", "items": [
        {"id": "old-slug-id", "title": UPSC_ITEM["title"], "category": v.classify_category(UPSC_ITEM["title"]),
         "conductingBody": "UPSC", "officialUrl": "https://upsc.gov.in", "published_at": "2026-12-13", "verificationStatus": "DOUBLE_VERIFIED"}]}
    out = v.build_payload(legacy, NOW)
    assert len(out["items"]) == 1
    assert out["items"][0]["id"] == "old-slug-id" and out["items"][0]["published_at"] == "2026-12-13"


def test_time_budget_defers_work_and_keeps_previous_items(net):
    first = v.build_payload({}, NOW)
    net["official"] = [UPSC_ITEM, SSC_ITEM]
    out = v.build_payload(first, NOW + HOUR, budget_s=-1.0)
    assert out["verificationStats"]["newlyVerified"] == 0
    assert any("Time budget" in w for w in out["warnings"])
    assert [i["id"] for i in out["items"]] == [i["id"] for i in first["items"]]


def test_audit_is_reused_for_six_hours_then_refreshed(net):
    first = v.build_payload({}, NOW)
    assert net["audit_calls"] == 1 and first["boardAudit"]["auditedAt"] == "2026-12-15T04:00:00Z"
    second = v.build_payload(first, NOW + HOUR, audit=False)
    assert net["audit_calls"] == 1 and second["boardAudit"] == first["boardAudit"]
    third = v.build_payload(second, NOW + 7 * HOUR, audit=False)
    assert net["audit_calls"] == 2 and third["boardAudit"]["auditedAt"] == "2026-12-15T11:00:00Z"


def test_extra_aggregator_items_are_filtered_and_only_count_as_discovery(net):
    net["official"] = []
    extras = [
        {"title": "SSC Admit Card for Combined Graduate Level Examination 2026 Tier-II released", "source": "FreeJobAlert"},
        {"title": "Best books for SSC CGL preparation strategy", "source": "FreeJobAlert"},  # rejected pattern
        {"title": "SSC CGL result expected soon", "source": "Testbook"},  # speculative
        {"title": "x", "source": "Testbook"},
        {"title": "SSC Result 2019 declared for old exam cycle", "source": "Testbook"},  # stale year
    ]
    out = v.build_payload({}, NOW, extra_discovery=extras, extra_health={"FreeJobAlert RSS": True})
    assert out["discoveryHealth"]["FreeJobAlert RSS"] is True
    # one lone aggregator with no corroboration and no official match cannot be verified
    assert out["items"] == []
    assert out["verificationStats"]["heldUnverified"] == 1


def test_feed_is_capped(net, monkeypatch):
    prev_items = [{"id": f"i{n}", "title": f"UPSC Notification of Exam Number {n} Recruitment 2027", "category": "Notification",
                   "conductingBody": "UPSC", "officialUrl": "https://upsc.gov.in", "verificationStatus": "DOUBLE_VERIFIED",
                   "firstSeenAt": "2026-12-14T00:00:00Z", "lastVerifiedAt": "2026-12-14T00:00:00Z", "published_at": "2026-12-14"}
                  for n in range(200)]
    net["official"] = []
    out = v.build_payload({"items": prev_items, "generatedAt": "2026-12-14T00:00:00Z"}, NOW)
    assert len(out["items"]) <= v.MAX_FEED_ITEMS


def test_newest_stories_sort_first(net):
    first = v.build_payload({}, NOW)
    net["official"] = [UPSC_ITEM, SSC_ITEM]
    out = v.build_payload(first, NOW + dt.timedelta(days=2))
    assert [i["conductingBody"] for i in out["items"]][0] == "SSC"  # first seen 2 days later
    assert out["items"][1]["published_at"] == "2026-12-15"
