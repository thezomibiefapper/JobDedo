import datetime as dt
import io
import json
import pathlib
import re
import sys

import yaml

REPO = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "scripts" / "ci"))
import watchdog_check  # noqa: E402

WORKFLOWS = REPO / ".github" / "workflows"


def _load_yaml(name):
    return yaml.safe_load((WORKFLOWS / name).read_text(encoding="utf-8"))


def test_workflows_parse_and_match_worker_cron_mapping():
    refresh = _load_yaml("refresh-data.yml")
    fast = _load_yaml("fast-watch.yml")
    enrich = _load_yaml("enrich.yml")
    watchdog = _load_yaml("watchdog.yml")
    ci = _load_yaml("ci.yml")

    # YAML 1.1 turns bare `on` into boolean True
    assert refresh[True]["schedule"] == [{"cron": "17 * * * *"}]
    assert fast[True]["schedule"] == [{"cron": "*/15 * * * *"}]
    assert enrich[True]["schedule"] == [{"cron": "23,53 * * * *"}]
    assert watchdog[True]["schedule"] == [{"cron": "*/30 * * * *"}]
    ignored = ci[True]["push"]["paths-ignore"]
    assert "android-app/app/src/main/assets/android_feed.json" not in ignored
    assert "android-app/app/src/main/assets/news_feed.json" not in ignored
    assert "website/src/data/generated/**" in ignored
    assert "website/src/data/news-feed.json" in ignored
    assert "worker" in ci["jobs"]

    # Check Worker wrangler.jsonc cron strings match src/index.ts constants
    wrangler_text = (REPO / "cloudflare-worker" / "wrangler.jsonc").read_text(encoding="utf-8")
    worker_src = (REPO / "cloudflare-worker" / "src" / "index.ts").read_text(encoding="utf-8")
    for cron in ("*/5 * * * *", "3,13,23,33,43,53 * * * *", "7 * * * *"):
        assert cron in wrangler_text
        assert cron in worker_src
    assert "<D1_DATABASE_ID>" in wrangler_text
    assert "<GITHUB_OWNER>/<GITHUB_REPO>" in wrangler_text

    # Fast/enrich require least privileges and worker secret references
    for wf in (fast, enrich):
        assert wf["permissions"] == {"contents": "read"}
    for name in ("refresh-data.yml", "fast-watch.yml", "enrich.yml"):
        raw = (WORKFLOWS / name).read_text(encoding="utf-8")
        assert "JOBDEDO_WORKER_URL" in raw
        assert "JOBDEDO_INGEST_SECRET" in raw
        assert not re.search(r'echo\s+.*JOBDEDO_INGEST_SECRET', raw)


class _Resp:
    def __init__(self, status, data):
        self.status = status
        self._raw = json.dumps(data).encode("utf-8")

    def read(self, n=-1):
        return self._raw[:n] if n >= 0 else self._raw

    def getcode(self):
        return self.status

    def __enter__(self):
        return self

    def __exit__(self, *args):
        return False


def test_watchdog_healthy_stale_and_expiring_token():
    now = dt.datetime(2026, 12, 18, 10, 0, tzinfo=dt.timezone.utc)
    etag = '"' + "a" * 64 + '"'

    def ok_opener(req, timeout=10.0):
        u = req.full_url
        if u.endswith("/health"):
            return _Resp(200, {"ok": True, "service": "jobdedo-data"})
        if u.endswith("/v1/manifest"):
            return _Resp(
                200,
                {
                    "snapshots": {
                        "live": {"etag": etag, "checkedAt": "2026-12-18T09:50:00Z", "size": 1000},
                        "android-feed": {"etag": etag, "checkedAt": "2026-12-18T09:50:00Z", "size": 800},
                        "curated": {"etag": etag, "checkedAt": "2026-12-18T09:40:00Z", "size": 2000},
                        "news": {"etag": etag, "checkedAt": "2026-12-18T09:10:00Z", "size": 500},
                    }
                },
            )
        return _Resp(
            200,
            {
                "workflow_runs": [
                    {"event": "workflow_dispatch", "created_at": "2026-12-18T09:55:00Z"},
                    {"event": "workflow_dispatch", "created_at": "2026-12-18T09:50:00Z"},
                ]
            },
        )

    code, md = watchdog_check.run_watchdog(
        worker_url="https://worker.example",
        token_expires_at="2027-02-15",
        github_repo="owner/repo",
        now=now,
        opener=ok_opener,
    )
    assert code == 0 and "All delivery checks healthy." in md

    def stale_opener(req, timeout=10.0):
        u = req.full_url
        if u.endswith("/health"):
            return _Resp(200, {"ok": True, "service": "jobdedo-data"})
        if u.endswith("/v1/manifest"):
            return _Resp(
                200,
                {
                    "snapshots": {
                        "live": {"etag": etag, "checkedAt": "2026-12-18T09:00:00Z", "size": 1000},
                        "android-feed": {"etag": etag, "checkedAt": "2026-12-18T09:50:00Z", "size": 800},
                        "curated": {"etag": etag, "checkedAt": "2026-12-18T09:40:00Z", "size": 2000},
                        "news": {"etag": etag, "checkedAt": "2026-12-18T09:10:00Z", "size": 500},
                    }
                },
            )
        return _Resp(
            200,
            {
                "workflow_runs": [
                    {"event": "schedule", "created_at": f"2026-12-18T09:{m:02d}:00Z"}
                    for m in (10, 20, 30, 40)
                ]
            },
        )

    code2, md2 = watchdog_check.run_watchdog(
        worker_url="https://worker.example",
        token_expires_at="2026-12-25",
        github_repo="owner/repo",
        now=now,
        opener=stale_opener,
    )
    assert code2 == 4
    assert "stale > 35m" in md2
    assert "EXPIRING SOON" in md2
    assert "No `workflow_dispatch` runs" in md2
