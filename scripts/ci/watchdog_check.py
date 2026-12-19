#!/usr/bin/env python3
"""Zero-cost delivery watchdog (stdlib only).

Checks Worker ``/health``, ``/v1/manifest`` metadata/sizes/ages, PAT expiry variable,
and optional GitHub Actions dispatch-source check. Never fetches full snapshot bodies
and never prints tokens.

Exit codes: 0 healthy · 4 needs attention.
"""
from __future__ import annotations

import datetime as dt
import json
import os
import re
import sys
import urllib.error
import urllib.request
from typing import Any, Callable

MAX_SNAPSHOT_BYTES = 1_800_000
EXPECTED_SNAPSHOTS = ("live", "curated", "news", "android-feed")
MAX_AGE_MINUTES: dict[str, int] = {
    "live": 35,
    "android-feed": 35,
    "curated": 65,
    "news": 100,
}
TOKEN_WARN_DAYS = 14
DISPATCH_LOOKBACK_HOURS = 2
DISPATCH_MIN_RUNS = 4
HTTP_TIMEOUT_S = 10.0

_ETAG_RE = re.compile(r'^"[0-9a-f]{64}"$')
_ISO_Z_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$")
_DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")


def _parse_iso_z(value: Any) -> dt.datetime | None:
    if not isinstance(value, str) or not _ISO_Z_RE.match(value):
        return None
    try:
        parsed = dt.datetime.strptime(value, "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=dt.timezone.utc)
        return parsed
    except ValueError:
        return None


def _http_get_json(
    url: str,
    *,
    headers: dict[str, str] | None = None,
    opener: Callable[..., Any] = urllib.request.urlopen,
) -> tuple[int, Any]:
    req = urllib.request.Request(url, headers={"Accept": "application/json", "User-Agent": "JobDedo-Watchdog/1.0", **(headers or {})})
    try:
        with opener(req, timeout=HTTP_TIMEOUT_S) as resp:
            status = int(getattr(resp, "status", resp.getcode()))
            raw = resp.read(256_000)
    except urllib.error.HTTPError as exc:
        return int(exc.code), None
    except (urllib.error.URLError, TimeoutError, OSError):
        return 0, None
    try:
        return status, json.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, ValueError):
        return status, None


def run_watchdog(
    *,
    worker_url: str,
    token_expires_at: str,
    github_repo: str = "",
    gh_token: str = "",
    now: dt.datetime | None = None,
    opener: Callable[..., Any] = urllib.request.urlopen,
) -> tuple[int, str]:
    now = now or dt.datetime.now(dt.timezone.utc)
    issues: list[str] = []
    lines: list[str] = [f"## JobDedo delivery watchdog - {now.strftime('%Y-%m-%dT%H:%M:%SZ')}", ""]

    base = (worker_url or "").strip().rstrip("/")
    if not base.startswith("https://"):
        issues.append("`JOBDEDO_WORKER_URL` is missing or does not use https://")
        lines.append("- Worker URL: **missing/invalid**")
    else:
        # 1. /health
        h_status, h_body = _http_get_json(f"{base}/health", opener=opener)
        if h_status == 200 and isinstance(h_body, dict) and h_body.get("ok") is True and h_body.get("service") == "jobdedo-data":
            lines.append("- Worker `/health`: **ok**")
        else:
            issues.append(f"Worker `/health` failed (HTTP {h_status})")
            lines.append(f"- Worker `/health`: **FAIL** (HTTP {h_status})")

        # 2. /v1/manifest
        m_status, m_body = _http_get_json(f"{base}/v1/manifest", opener=opener)
        snaps = m_body.get("snapshots") if isinstance(m_body, dict) else None
        if m_status != 200 or not isinstance(snaps, dict):
            issues.append(f"Worker `/v1/manifest` failed (HTTP {m_status})")
            lines.append(f"- Worker `/v1/manifest`: **FAIL** (HTTP {m_status})")
        else:
            lines.extend(["", "| snapshot | checkedAt | age (min) | size (bytes) | status |", "|---|---|---:|---:|---|"])
            for name in EXPECTED_SNAPSHOTS:
                entry = snaps.get(name)
                if not isinstance(entry, dict):
                    issues.append(f"Snapshot `{name}` missing from manifest")
                    lines.append(f"| `{name}` | - | - | - | MISSING |")
                    continue
                etag = entry.get("etag")
                checked_str = entry.get("checkedAt")
                size = entry.get("size")
                checked = _parse_iso_z(checked_str)
                row_problems: list[str] = []
                if not isinstance(etag, str) or not _ETAG_RE.match(etag):
                    row_problems.append("bad etag")
                if not isinstance(size, int) or isinstance(size, bool) or size < 0 or size > MAX_SNAPSHOT_BYTES:
                    row_problems.append("bad size")
                age_min_label = "-"
                if checked is None:
                    row_problems.append("bad checkedAt")
                else:
                    age_min = max(0.0, (now - checked).total_seconds() / 60.0)
                    age_min_label = f"{age_min:.1f}"
                    if age_min > MAX_AGE_MINUTES[name]:
                        row_problems.append(f"stale > {MAX_AGE_MINUTES[name]}m")
                if row_problems:
                    issues.append(f"Snapshot `{name}`: {', '.join(row_problems)}")
                    lines.append(f"| `{name}` | {checked_str or '-'} | {age_min_label} | {size if size is not None else '-'} | FAIL ({', '.join(row_problems)}) |")
                else:
                    lines.append(f"| `{name}` | {checked_str} | {age_min_label} | {size} | ok |")

    # 3. Token expiry reminder
    exp_raw = (token_expires_at or "").strip()
    lines.append("")
    if not exp_raw or not _DATE_RE.match(exp_raw):
        issues.append("`GITHUB_DISPATCH_TOKEN_EXPIRES_AT` is missing or not YYYY-MM-DD")
        lines.append("- Dispatch token expiry: **missing/invalid**")
    else:
        try:
            exp_date = dt.date.fromisoformat(exp_raw)
            days_left = (exp_date - now.date()).days
            if days_left < 0:
                issues.append(f"Dispatch PAT expired {abs(days_left)} day(s) ago ({exp_raw})")
                lines.append(f"- Dispatch token expiry: **EXPIRED** ({exp_raw})")
            elif days_left <= TOKEN_WARN_DAYS:
                issues.append(f"Dispatch PAT expires in {days_left} day(s) ({exp_raw}); rotate now")
                lines.append(f"- Dispatch token expiry: **EXPIRING SOON** ({days_left} days left, {exp_raw})")
            else:
                lines.append(f"- Dispatch token expiry: ok ({days_left} days left, {exp_raw})")
        except ValueError:
            issues.append(f"`GITHUB_DISPATCH_TOKEN_EXPIRES_AT` is not a valid calendar date: {exp_raw}")
            lines.append("- Dispatch token expiry: **invalid date**")

    # 4. Worker dispatch trigger check via GitHub API
    if github_repo and re.match(r"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", github_repo):
        api_url = f"https://api.github.com/repos/{github_repo}/actions/workflows/fast-watch.yml/runs?per_page=10"
        api_headers = {"Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}
        if gh_token:
            api_headers["Authorization"] = f"Bearer {gh_token}"
        r_status, r_body = _http_get_json(api_url, headers=api_headers, opener=opener)
        runs = r_body.get("workflow_runs") if isinstance(r_body, dict) else None
        if r_status != 200 or not isinstance(runs, list):
            lines.append(f"- Worker dispatch check: unknown (GitHub API HTTP {r_status})")
        else:
            cutoff = now - dt.timedelta(hours=DISPATCH_LOOKBACK_HOURS)
            recent = [r for r in runs if isinstance(r, dict) and (_parse_iso_z(r.get("created_at")) or dt.datetime.min.replace(tzinfo=dt.timezone.utc)) >= cutoff]
            dispatched = [r for r in recent if r.get("event") == "workflow_dispatch"]
            if len(recent) >= DISPATCH_MIN_RUNS and not dispatched:
                issues.append(
                    f"No `workflow_dispatch` runs for `fast-watch.yml` among {len(recent)} runs in the last {DISPATCH_LOOKBACK_HOURS}h "
                    "(check Worker cron / dispatch PAT)"
                )
                lines.append(f"- Worker dispatch check: **FAIL** (0/{len(recent)} dispatched in last {DISPATCH_LOOKBACK_HOURS}h)")
            else:
                lines.append(f"- Worker dispatch check: ok ({len(dispatched)}/{len(recent)} dispatched in last {DISPATCH_LOOKBACK_HOURS}h)")
    else:
        lines.append("- Worker dispatch check: skipped (GITHUB_REPOSITORY unset)")

    if issues:
        lines.extend(["", "### Issues", *[f"- {item}" for item in issues]])
        return 4, "\n".join(lines) + "\n"
    lines.extend(["", "All delivery checks healthy."])
    return 0, "\n".join(lines) + "\n"


def main() -> int:
    code, markdown = run_watchdog(
        worker_url=os.environ.get("JOBDEDO_WORKER_URL", ""),
        token_expires_at=os.environ.get("GITHUB_DISPATCH_TOKEN_EXPIRES_AT", ""),
        github_repo=os.environ.get("GITHUB_REPOSITORY", ""),
        gh_token=os.environ.get("GH_TOKEN", ""),
    )
    sys.stdout.write(markdown)
    return code


if __name__ == "__main__":
    sys.exit(main())
