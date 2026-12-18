#!/usr/bin/env python3
"""JobDedo data pipeline CLI.

    python scripts/refresh_data.py run      --repo-root . --data-dir _data [--mode dry-run] [--only upsc,ssc] [--force]
    python scripts/refresh_data.py snapshot --repo-root . --data-dir _data [--force]
    python scripts/refresh_data.py validate --data-dir _data

Exit codes: 0 ok · 1 crash/config error · 2 publish gate held (previous data kept) · 3 published with warnings
"""
from __future__ import annotations

import argparse
import json
import os
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from pipeline.common import parse_iso, pretty_json, read_json, utcnow, write_text_atomic  # noqa: E402
from pipeline.curate import curate_live  # noqa: E402
from pipeline.outputs import check_curated_gates, validate_curated, validate_live  # noqa: E402
from pipeline.runner import RunOptions, _web_data_dir, render_report_md, run_refresh, run_snapshot  # noqa: E402


def _now(value: str | None):
    if not value:
        return utcnow()
    parsed = parse_iso(value)
    if parsed is None:
        raise SystemExit(f"--now must be an ISO timestamp, got {value!r}")
    return parsed


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    run = sub.add_parser("run")
    run.add_argument("--repo-root", default=".")
    run.add_argument("--data-dir", required=True)
    run.add_argument("--report-dir", default="")
    run.add_argument("--mode", choices=["live", "dry-run"], default="live")
    run.add_argument("--only", default="")
    run.add_argument("--force", action="store_true")
    run.add_argument("--max-sources", type=int, default=25)
    run.add_argument("--skip-news", action="store_true")
    run.add_argument("--skip-sources", action="store_true")
    run.add_argument("--doc-limit", type=int, default=12, help="notice documents to read per run (0 = off)")
    run.add_argument("--budget-seconds", type=float, default=720.0)
    run.add_argument("--now", default="")
    snap = sub.add_parser("snapshot")
    snap.add_argument("--repo-root", default=".")
    snap.add_argument("--data-dir", required=True)
    snap.add_argument("--android-min-hours", type=float, default=2.0)
    snap.add_argument("--web-min-hours", type=float, default=12.0)
    snap.add_argument("--force", action="store_true")
    snap.add_argument("--now", default="")
    cur_cmd = sub.add_parser("curate")
    cur_cmd.add_argument("--repo-root", default=".")
    cur_cmd.add_argument("--data-dir", required=True)
    cur_cmd.add_argument("--now", default="")
    val = sub.add_parser("validate")
    val.add_argument("--data-dir", required=True)
    args = parser.parse_args(argv)

    if args.cmd == "validate":
        d = pathlib.Path(args.data_dir)
        problems = validate_live(read_json(d / "live.json"))
        cur_path = d / "curated.json"
        if cur_path.exists():
            problems += [f"curated: {p}" for p in validate_curated(read_json(cur_path))]
        print("OK" if not problems else "\n".join(problems))
        return 0 if not problems else 2

    if args.cmd == "curate":
        d = pathlib.Path(args.data_dir)
        repo_root = pathlib.Path(args.repo_root)
        web_data = _web_data_dir(repo_root)
        live = read_json(d / "live.json") or read_json(web_data / "generated" / "live.fallback.json") or {"notices": []}
        prev_cur = read_json(d / "curated.json")
        cur = curate_live(
            live,
            read_json(web_data / "families.json") or [],
            _now(args.now),
            base_notices=read_json(web_data / "notices.json") or {},
            base_board=read_json(web_data / "board.json") or [],
            base_events=read_json(web_data / "events.json") or [],
            base_recent=read_json(web_data / "recent.json") or [],
            overrides=read_json(web_data / "overrides.json") or {},
            previous_curated=prev_cur if isinstance(prev_cur, dict) else None,
        )
        cur_text = pretty_json(cur)
        failures = check_curated_gates(cur, prev_cur if isinstance(prev_cur, dict) else None, size_bytes=len(cur_text.encode("utf-8")))
        if failures:
            print(json.dumps({"ok": False, "gateFailures": failures, "staleOverrides": cur.get("staleOverrides", [])}))
            return 2
        d.mkdir(parents=True, exist_ok=True)
        write_text_atomic(d / "curated.json", cur_text)
        print(json.dumps({"ok": True, "stats": cur["stats"], "staleOverrides": cur.get("staleOverrides", [])}))
        return 0

    if args.cmd == "snapshot":
        result = run_snapshot(pathlib.Path(args.repo_root), pathlib.Path(args.data_dir), _now(args.now),
                              android_min_hours=args.android_min_hours, web_min_hours=args.web_min_hours, force=args.force)
        print(json.dumps(result))
        return 1 if result.get("error") else 0

    options = RunOptions(mode=args.mode, only={s.strip() for s in args.only.split(",") if s.strip()} or None, force=args.force,
                         max_sources=args.max_sources, skip_news=args.skip_news, skip_sources=args.skip_sources,
                         budget_s=args.budget_seconds, doc_limit=max(0, args.doc_limit), pages_url=os.environ.get("JOBDEDO_PAGES_URL", ""))
    result = run_refresh(pathlib.Path(args.repo_root), pathlib.Path(args.data_dir), _now(args.now), options)
    markdown = render_report_md(result.report)
    print(markdown)
    if args.report_dir:
        report_dir = pathlib.Path(args.report_dir)
        write_text_atomic(report_dir / "report.json", pretty_json(result.report))
        write_text_atomic(report_dir / "report.md", markdown)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as handle:
            handle.write(markdown)
    out = os.environ.get("GITHUB_OUTPUT")
    if out:
        with open(out, "a", encoding="utf-8") as handle:
            handle.write(f"exit_code={result.exit_code}\nwrote={'true' if result.wrote else 'false'}\n")
    return result.exit_code


if __name__ == "__main__":
    sys.exit(main())
