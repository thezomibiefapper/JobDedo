"""Worker baseline pull, enrichment lane, curated rebuild, and optimistic-lock publish loop."""
from __future__ import annotations

import copy
import datetime as dt
import json
import os
import pathlib
import random
import tempfile
import time
from typing import Any, Callable

from .common import iso_z, parse_iso, pretty_json, read_json, utcnow, write_text_atomic
from .curate import curate_live
from .enrich import enrich_notices
from .fetcher import Fetcher
from .outputs import check_curated_gates, validate_curated, validate_live
from .runner import GOV_SUFFIXES, _web_data_dir
from .scanner import RegistryError, load_registry
from .snapshots import (
    SNAPSHOT_FILES,
    build_android_feed,
    encode_snapshot,
    merge_enrichment_into_live,
    merge_live,
    semantic_etag,
    snapshot_content_hash,
    validate_android_feed,
)
from .worker import WorkerClient, WorkerConflict, WorkerError

STATE_MODE = 0o600
MAX_PUBLISH_ATTEMPTS = 4
MODE_ORDER: dict[str, tuple[str, ...]] = {
    "full": ("live", "curated", "news", "android-feed"),
    "enrich": ("live", "curated", "android-feed"),
    "fast": ("live", "android-feed"),
    "repair": ("live", "curated", "news", "android-feed"),
}


def _write_private_json(path: pathlib.Path, data: dict[str, Any]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = pretty_json(data)
    fd, tmp_name = tempfile.mkstemp(prefix=path.name + ".", suffix=".tmp", dir=str(path.parent))
    try:
        os.fchmod(fd, STATE_MODE)
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(tmp_name, path)
        os.chmod(path, STATE_MODE)
    except BaseException:
        try:
            os.unlink(tmp_name)
        except OSError:
            pass
        raise


def load_state(state_file: pathlib.Path | None) -> dict[str, Any]:
    if state_file is None:
        return {"pulledAt": None, "baselines": {}}
    raw = read_json(state_file)
    if not isinstance(raw, dict):
        return {"pulledAt": None, "baselines": {}}
    baselines = raw.get("baselines")
    return {
        "pulledAt": raw.get("pulledAt"),
        "baselines": baselines if isinstance(baselines, dict) else {},
    }


def save_state(state_file: pathlib.Path | None, state: dict[str, Any]) -> None:
    if state_file is None:
        return
    _write_private_json(state_file, state)


def _baseline_etag(state: dict[str, Any], name: str) -> str | None:
    entry = (state.get("baselines") or {}).get(name)
    if isinstance(entry, dict) and isinstance(entry.get("etag"), str) and entry["etag"]:
        return entry["etag"]
    if isinstance(entry, str) and entry:
        return entry
    return None


def _set_baseline(
    state: dict[str, Any],
    name: str,
    etag: str | None,
    *,
    generated_at: str | None = None,
    content_hash: str | None = None,
    checked_at: str | None = None,
) -> None:
    baselines = state.setdefault("baselines", {})
    if etag is None:
        baselines[name] = None
    else:
        baselines[name] = {
            "etag": etag,
            "generatedAt": generated_at,
            "contentHash": content_hash,
            "checkedAt": checked_at,
        }


def _validate_snapshot(name: str, doc: Any) -> list[str]:
    if name == "live":
        return validate_live(doc)
    if name == "curated":
        return validate_curated(doc)
    if name == "news":
        if not isinstance(doc, dict) or not isinstance(doc.get("items"), list):
            return ["news must be an object with items list"]
        return []
    if name == "android-feed":
        return validate_android_feed(doc)
    return [f"unknown snapshot {name!r}"]


def _parse_json_bytes(raw: bytes) -> dict[str, Any] | None:
    try:
        parsed = json.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, ValueError):
        return None
    return parsed if isinstance(parsed, dict) else None


def _is_worker_newer_or_equal(name: str, worker_doc: dict[str, Any], local_doc: dict[str, Any] | None) -> bool:
    if not isinstance(local_doc, dict) or _validate_snapshot(name, local_doc):
        return True
    w_gen = parse_iso(worker_doc.get("generatedAt"))
    l_gen = parse_iso(local_doc.get("generatedAt"))
    if w_gen and l_gen:
        if w_gen > l_gen:
            return True
        if w_gen < l_gen:
            return False
    # Equal or missing timestamps: prefer Worker copy (may hold fast/enrich updates)
    return True


def pull_baselines(
    client: WorkerClient | None,
    data_dir: pathlib.Path,
    state_file: pathlib.Path,
    *,
    require_worker: bool = False,
    now: dt.datetime | None = None,
) -> tuple[int, dict[str, Any]]:
    """Pull latest validated snapshots from Worker into ``data_dir`` and record baseline ETags."""
    now = now or utcnow()
    data_dir = pathlib.Path(data_dir)
    state_file = pathlib.Path(state_file)
    report: dict[str, Any] = {"pulledAt": iso_z(now), "snapshots": {}, "warnings": []}

    if client is None:
        msg = "JOBDEDO_WORKER_URL not configured; skipping pull"
        if require_worker:
            report["error"] = msg
            return 1, report
        report["warnings"].append(msg)
        save_state(state_file, {"pulledAt": iso_z(now), "baselines": {}})
        return 0, report

    try:
        manifest = client.manifest()
    except WorkerError as exc:
        msg = f"Failed to fetch Worker manifest: {exc}"
        if require_worker:
            report["error"] = msg
            return 1, report
        report["warnings"].append(msg)
        save_state(state_file, {"pulledAt": iso_z(now), "baselines": {}})
        return 0, report

    manifest_snaps = manifest.get("snapshots") or {}
    state: dict[str, Any] = {"pulledAt": iso_z(now), "baselines": {}}

    for name in ("live", "curated", "news"):
        meta = manifest_snaps.get(name)
        if not isinstance(meta, dict):
            _set_baseline(state, name, None)
            report["snapshots"][name] = "missing"
            continue

        try:
            reply = client.get_snapshot(name)
        except WorkerError as exc:
            msg = f"Failed to fetch {name} from Worker: {exc}"
            if require_worker:
                report["error"] = msg
                return 1, report
            report["warnings"].append(msg)
            _set_baseline(state, name, None)
            report["snapshots"][name] = "fetch_error"
            continue

        if reply is None:
            _set_baseline(state, name, None)
            report["snapshots"][name] = "missing"
            continue

        worker_doc = _parse_json_bytes(reply.body_bytes)
        problems = _validate_snapshot(name, worker_doc) if worker_doc is not None else ["invalid JSON object"]
        if problems or worker_doc is None:
            msg = f"Worker snapshot {name} failed validation: {'; '.join(problems[:4])}"
            if require_worker:
                report["error"] = msg
                return 1, report
            report["warnings"].append(msg)
            report["snapshots"][name] = "invalid_ignored"
            continue

        local_path = data_dir / SNAPSHOT_FILES[name]
        local_doc = read_json(local_path)
        etag = reply.etag or semantic_etag(name, worker_doc)
        _set_baseline(
            state,
            name,
            etag,
            generated_at=worker_doc.get("generatedAt"),
            content_hash=reply.content_hash or worker_doc.get("contentHash"),
            checked_at=reply.checked_at,
        )

        if _is_worker_newer_or_equal(name, worker_doc, local_doc if isinstance(local_doc, dict) else None):
            data_dir.mkdir(parents=True, exist_ok=True)
            write_text_atomic(local_path, pretty_json(worker_doc))
            report["snapshots"][name] = "pulled"
        else:
            report["snapshots"][name] = "kept_newer_local"

    af_meta = manifest_snaps.get("android-feed")
    if isinstance(af_meta, dict) and isinstance(af_meta.get("etag"), str):
        _set_baseline(
            state,
            "android-feed",
            af_meta["etag"],
            generated_at=af_meta.get("generatedAt"),
            content_hash=af_meta.get("contentHash"),
            checked_at=af_meta.get("checkedAt"),
        )
        report["snapshots"]["android-feed"] = "metadata_only"
    else:
        _set_baseline(state, "android-feed", None)
        report["snapshots"]["android-feed"] = "missing"

    save_state(state_file, state)
    return 0, report


def rebuild_curated(
    repo_root: pathlib.Path,
    live: dict[str, Any],
    previous_curated: dict[str, Any] | None,
    now: dt.datetime,
) -> tuple[dict[str, Any], list[str], bytes]:
    """Rebuild curated.json from ``live`` against base repo JSONs and validate gates."""
    web_data_dir = _web_data_dir(pathlib.Path(repo_root))
    families = read_json(web_data_dir / "families.json") or []
    base_notices = read_json(web_data_dir / "notices.json") or {}
    base_board = read_json(web_data_dir / "board.json") or []
    base_events = read_json(web_data_dir / "events.json") or []
    base_recent = read_json(web_data_dir / "recent.json") or []
    overrides = read_json(web_data_dir / "overrides.json") or {}

    curated = curate_live(
        live,
        families if isinstance(families, list) else [],
        now,
        base_notices=base_notices if isinstance(base_notices, dict) else {},
        base_board=base_board if isinstance(base_board, list) else [],
        base_events=base_events if isinstance(base_events, list) else [],
        base_recent=base_recent if isinstance(base_recent, list) else [],
        overrides=overrides if isinstance(overrides, dict) else {},
        previous_curated=previous_curated if isinstance(previous_curated, dict) else None,
    )
    encoded = pretty_json(curated).encode("utf-8")
    failures = check_curated_gates(
        curated,
        previous_curated if isinstance(previous_curated, dict) else None,
        size_bytes=len(encoded),
    )
    return curated, failures, encoded


def _merge_news_docs(latest_news: dict[str, Any], our_news: dict[str, Any]) -> dict[str, Any]:
    l_gen = parse_iso(latest_news.get("generatedAt"))
    o_gen = parse_iso(our_news.get("generatedAt"))
    if o_gen and (not l_gen or o_gen > l_gen):
        return copy.deepcopy(our_news)
    if l_gen and o_gen and o_gen == l_gen:
        if str(our_news.get("lastCheckedIst") or "") > str(latest_news.get("lastCheckedIst") or ""):
            return copy.deepcopy(our_news)
    return copy.deepcopy(latest_news)


def _backoff(attempt: int, sleep_fn: Callable[[float], None]) -> None:
    delay = random.uniform(0.2, 0.8) * max(1, attempt)
    sleep_fn(delay)


def _prepare_publish_payload(name: str, doc: dict[str, Any], now: dt.datetime) -> tuple[bytes, str, str, str]:
    problems = _validate_snapshot(name, doc)
    if problems:
        raise ValueError(f"Snapshot {name} failed validation: {'; '.join(problems[:5])}")
    encoded = encode_snapshot(doc)
    etag = semantic_etag(name, doc)
    content_hash = snapshot_content_hash(name, doc)
    generated_at = doc.get("generatedAt")
    if not isinstance(generated_at, str) or parse_iso(generated_at) is None:
        generated_at = iso_z(now)
    else:
        generated_at = iso_z(parse_iso(generated_at) or now)
    return encoded, etag, content_hash, generated_at


def _seed_repair_baselines(client: WorkerClient, state: dict[str, Any]) -> None:
    manifest = client.manifest()
    snaps = manifest.get("snapshots") or {}
    for name in MODE_ORDER["repair"]:
        meta = snaps.get(name)
        if isinstance(meta, dict) and isinstance(meta.get("etag"), str):
            _set_baseline(
                state,
                name,
                meta["etag"],
                generated_at=meta.get("generatedAt"),
                content_hash=meta.get("contentHash"),
                checked_at=meta.get("checkedAt"),
            )
        else:
            _set_baseline(state, name, None)


def _save_doc(data_dir: pathlib.Path, name: str, doc: dict[str, Any]) -> None:
    data_dir.mkdir(parents=True, exist_ok=True)
    write_text_atomic(data_dir / SNAPSHOT_FILES[name], pretty_json(doc))


def publish_snapshots(
    client: WorkerClient | None,
    data_dir: pathlib.Path,
    state_file: pathlib.Path | None,
    *,
    mode: str = "full",
    repo_root: pathlib.Path | None = None,
    now: dt.datetime | None = None,
    require_worker: bool = False,
    baseline_live: dict[str, Any] | None = None,
    skip_curated: bool = False,
    max_attempts: int = MAX_PUBLISH_ATTEMPTS,
    sleep_fn: Callable[[float], None] = time.sleep,
) -> tuple[int, dict[str, Any]]:
    """Validate and publish snapshots to Worker using optimistic locking and union merges."""
    if mode not in MODE_ORDER:
        return 1, {"ok": False, "error": f"Unknown publish mode: {mode!r}"}

    now = now or utcnow()
    data_dir = pathlib.Path(data_dir)
    state_path = pathlib.Path(state_file) if state_file is not None else None
    report: dict[str, Any] = {"ok": False, "mode": mode, "results": {}, "warnings": []}

    if client is None:
        msg = "JOBDEDO_WORKER_URL or JOBDEDO_INGEST_SECRET absent; skipping Worker publish"
        if require_worker:
            report["error"] = msg
            return 1, report
        report["ok"] = True
        report["skipped"] = True
        report["warnings"].append(msg)
        return 0, report

    state = load_state(state_path)
    if mode == "repair":
        try:
            _seed_repair_baselines(client, state)
        except WorkerError as exc:
            report["error"] = f"Repair failed to load manifest: {exc}"
            return 1, report

    order = [name for name in MODE_ORDER[mode] if not (skip_curated and name == "curated")]
    docs: dict[str, dict[str, Any]] = {}

    for name in order:
        if name == "android-feed":
            continue
        loaded = read_json(data_dir / SNAPSHOT_FILES[name])
        if not isinstance(loaded, dict):
            report["error"] = f"Missing or invalid local snapshot {SNAPSHOT_FILES[name]}"
            return 1, report
        problems = _validate_snapshot(name, loaded)
        if problems:
            report["error"] = f"Snapshot {name} failed validation: {'; '.join(problems[:5])}"
            return 1, report
        docs[name] = loaded

    if "live" not in docs:
        report["error"] = "live.json is required to build android-feed"
        return 1, report

    if "android-feed" in order:
        existing_feed = read_json(data_dir / SNAPSHOT_FILES["android-feed"])
        if mode == "repair" and isinstance(existing_feed, dict) and not validate_android_feed(existing_feed):
            docs["android-feed"] = existing_feed
        else:
            docs["android-feed"] = build_android_feed(docs["live"], docs["live"].get("generatedAt") or iso_z(now))

    # Track our original live snapshot for unioning during android-feed conflicts
    our_live_snapshot = copy.deepcopy(docs["live"])
    merge_mode = "enrich" if mode == "enrich" else ("fast" if mode == "fast" else "full")
    effective_repo = pathlib.Path(repo_root) if repo_root is not None else None

    for name in order:
        attempt = 0
        published_ok = False
        while attempt < max_attempts:
            attempt += 1
            base_etag = _baseline_etag(state, name)
            try:
                encoded, etag, content_hash, generated_at = _prepare_publish_payload(name, docs[name], now)
            except ValueError as exc:
                report["error"] = str(exc)
                save_state(state_path, state)
                return 1, report

            try:
                reply = client.ingest(
                    name,
                    encoded,
                    etag=etag,
                    content_hash=content_hash,
                    generated_at=generated_at,
                    base_etag=base_etag,
                )
                _set_baseline(
                    state,
                    name,
                    reply.etag,
                    generated_at=reply.generated_at,
                    content_hash=reply.content_hash,
                    checked_at=reply.checked_at,
                )
                _save_doc(data_dir, name, docs[name])
                report["results"][name] = {
                    "ok": True,
                    "etag": reply.etag,
                    "unchanged": reply.unchanged,
                    "checkedAt": reply.checked_at,
                    "size": reply.size,
                    "attempts": attempt,
                }
                published_ok = True
                break
            except WorkerConflict as exc:
                if attempt >= max_attempts:
                    report["error"] = f"Conflict unresolved for {name} after {max_attempts} attempts: {exc}"
                    save_state(state_path, state)
                    return 1, report
                _backoff(attempt, sleep_fn)
                try:
                    if name == "live":
                        latest_reply = client.get_snapshot("live")
                        if latest_reply is None:
                            _set_baseline(state, "live", None)
                            continue
                        latest_live = _parse_json_bytes(latest_reply.body_bytes)
                        if latest_live is None or validate_live(latest_live):
                            report["error"] = "Latest Worker live snapshot invalid during conflict merge"
                            return 1, report
                        merged_live = merge_live(baseline_live, docs["live"], latest_live, now, mode=merge_mode)
                        docs["live"] = merged_live
                        our_live_snapshot = copy.deepcopy(merged_live)
                        _save_doc(data_dir, "live", merged_live)
                        _set_baseline(
                            state,
                            "live",
                            latest_reply.etag or exc.current_etag or semantic_etag("live", latest_live),
                            generated_at=latest_live.get("generatedAt"),
                            content_hash=latest_live.get("contentHash"),
                            checked_at=latest_reply.checked_at,
                        )
                        if "curated" in order and effective_repo is not None:
                            latest_cur_reply = client.get_snapshot("curated")
                            prev_cur = _parse_json_bytes(latest_cur_reply.body_bytes) if latest_cur_reply else docs.get("curated")
                            rebuilt_cur, cur_failures, _ = rebuild_curated(effective_repo, merged_live, prev_cur, now)
                            if cur_failures:
                                report["error"] = f"Curated gate held after live merge: {'; '.join(cur_failures[:5])}"
                                return 1, report
                            docs["curated"] = rebuilt_cur
                            _save_doc(data_dir, "curated", rebuilt_cur)
                            if latest_cur_reply is not None:
                                _set_baseline(
                                    state,
                                    "curated",
                                    latest_cur_reply.etag or semantic_etag("curated", prev_cur or {}),
                                    generated_at=(prev_cur or {}).get("generatedAt"),
                                    content_hash=(prev_cur or {}).get("contentHash"),
                                    checked_at=latest_cur_reply.checked_at,
                                )
                        if "android-feed" in order:
                            docs["android-feed"] = build_android_feed(merged_live, merged_live.get("generatedAt") or iso_z(now))
                            _save_doc(data_dir, "android-feed", docs["android-feed"])

                    elif name == "curated":
                        latest_cur_reply = client.get_snapshot("curated")
                        if latest_cur_reply is None:
                            _set_baseline(state, "curated", None)
                            continue
                        latest_cur = _parse_json_bytes(latest_cur_reply.body_bytes)
                        if latest_cur is None or validate_curated(latest_cur):
                            report["error"] = "Latest Worker curated snapshot invalid during conflict merge"
                            return 1, report
                        if effective_repo is None:
                            report["error"] = "repo_root required to rebuild curated on conflict"
                            return 1, report
                        rebuilt_cur, cur_failures, _ = rebuild_curated(effective_repo, docs["live"], latest_cur, now)
                        if cur_failures:
                            report["error"] = f"Curated gate held during conflict merge: {'; '.join(cur_failures[:5])}"
                            return 1, report
                        docs["curated"] = rebuilt_cur
                        _save_doc(data_dir, "curated", rebuilt_cur)
                        _set_baseline(
                            state,
                            "curated",
                            latest_cur_reply.etag or exc.current_etag or semantic_etag("curated", latest_cur),
                            generated_at=latest_cur.get("generatedAt"),
                            content_hash=latest_cur.get("contentHash"),
                            checked_at=latest_cur_reply.checked_at,
                        )

                    elif name == "news":
                        latest_news_reply = client.get_snapshot("news")
                        if latest_news_reply is None:
                            _set_baseline(state, "news", None)
                            continue
                        latest_news = _parse_json_bytes(latest_news_reply.body_bytes)
                        if latest_news is None or not isinstance(latest_news.get("items"), list):
                            report["error"] = "Latest Worker news snapshot invalid during conflict merge"
                            return 1, report
                        docs["news"] = _merge_news_docs(latest_news, docs["news"])
                        _save_doc(data_dir, "news", docs["news"])
                        _set_baseline(
                            state,
                            "news",
                            latest_news_reply.etag or exc.current_etag or semantic_etag("news", latest_news),
                            generated_at=latest_news.get("generatedAt"),
                            content_hash=latest_news.get("contentHash"),
                            checked_at=latest_news_reply.checked_at,
                        )

                    elif name == "android-feed":
                        latest_live_reply = client.get_snapshot("live")
                        if latest_live_reply is not None:
                            latest_live = _parse_json_bytes(latest_live_reply.body_bytes)
                            if latest_live is None or validate_live(latest_live):
                                report["error"] = "Latest Worker live snapshot invalid during android-feed conflict"
                                return 1, report
                            latest_live_etag = latest_live_reply.etag or semantic_etag("live", latest_live)
                            merged_live = merge_live(baseline_live, our_live_snapshot, latest_live, now, mode=merge_mode)
                            merged_live_etag = semantic_etag("live", merged_live)
                            if merged_live_etag != latest_live_etag:
                                live_bytes, live_etag, live_hash, live_gen = _prepare_publish_payload("live", merged_live, now)
                                live_reply = client.ingest(
                                    "live",
                                    live_bytes,
                                    etag=live_etag,
                                    content_hash=live_hash,
                                    generated_at=live_gen,
                                    base_etag=latest_live_etag,
                                )
                                _set_baseline(
                                    state,
                                    "live",
                                    live_reply.etag,
                                    generated_at=live_reply.generated_at,
                                    content_hash=live_reply.content_hash,
                                    checked_at=live_reply.checked_at,
                                )
                            docs["live"] = merged_live
                            _save_doc(data_dir, "live", merged_live)

                        latest_af_reply = client.get_snapshot("android-feed")
                        docs["android-feed"] = build_android_feed(docs["live"], docs["live"].get("generatedAt") or iso_z(now))
                        _save_doc(data_dir, "android-feed", docs["android-feed"])
                        if latest_af_reply is None:
                            _set_baseline(state, "android-feed", None)
                        else:
                            _set_baseline(
                                state,
                                "android-feed",
                                latest_af_reply.etag or exc.current_etag,
                                generated_at=latest_af_reply.generated_at,
                                content_hash=latest_af_reply.content_hash,
                                checked_at=latest_af_reply.checked_at,
                            )
                except (WorkerError, ValueError) as merge_exc:
                    if isinstance(merge_exc, WorkerConflict) and attempt < max_attempts:
                        continue
                    report["error"] = f"Conflict recovery failed for {name}: {merge_exc}"
                    save_state(state_path, state)
                    return 1, report

            except WorkerError as exc:
                report["error"] = f"Worker ingest failed for {name}: {exc}"
                save_state(state_path, state)
                return 1, report

        if not published_ok:
            report["error"] = f"Failed to publish {name}"
            save_state(state_path, state)
            return 1, report

    save_state(state_path, state)
    report["ok"] = True
    return 0, report


def _default_enrich_fetcher(budget_s: float) -> Fetcher:
    return Fetcher(
        timeout=25,
        per_host_gap=2.0,
        retries=1,
        respect_robots=True,
        tls_fallback=lambda host: any(host.endswith(s) for s in GOV_SUFFIXES),
        deadline=time.monotonic() + max(10.0, budget_s),
    )


def run_enrich(
    repo_root: pathlib.Path,
    client: WorkerClient,
    now: dt.datetime,
    *,
    budget_s: float = 300.0,
    doc_limit: int = 12,
    fetcher: Fetcher | None = None,
    state_file: pathlib.Path | None = None,
) -> tuple[int, dict[str, Any]]:
    """Enrichment lane: read pending notice PDFs/pages, rebuild curated, publish live/curated/android-feed."""
    started = time.monotonic()
    repo_root = pathlib.Path(repo_root)
    report: dict[str, Any] = {"startedAt": iso_z(now), "mode": "enrich", "problems": []}

    web_data_dir = _web_data_dir(repo_root)
    try:
        registry = load_registry(read_json(web_data_dir / "sources.json"))
    except RegistryError as exc:
        report["fatal"] = f"registry invalid: {exc}"
        return 1, report
    by_id = {s.id: s for s in registry}

    try:
        live_reply = client.get_snapshot("live")
        cur_reply = client.get_snapshot("curated")
        af_reply = client.get_snapshot("android-feed")
    except WorkerError as exc:
        report["fatal"] = f"failed to fetch Worker baseline: {exc}"
        return 1, report

    if live_reply is None or cur_reply is None:
        report["fatal"] = "Worker snapshots missing (bootstrap with a manual full Refresh data run first)"
        return 1, report

    baseline_live = _parse_json_bytes(live_reply.body_bytes)
    baseline_cur = _parse_json_bytes(cur_reply.body_bytes)
    if baseline_live is None or validate_live(baseline_live):
        report["fatal"] = "Worker live snapshot failed validation"
        return 1, report
    if baseline_cur is None or validate_curated(baseline_cur):
        report["fatal"] = "Worker curated snapshot failed validation"
        return 1, report

    live = copy.deepcopy(baseline_live)
    enrich_fetcher = fetcher or _default_enrich_fetcher(budget_s)
    doc_stats = enrich_notices(live.get("notices", []), by_id, enrich_fetcher, now, limit=max(0, doc_limit))
    report["documents"] = doc_stats
    live["generatedAt"] = iso_z(now)

    # Ensure doc* merge doesn't mutate membership/sources/news
    live = merge_enrichment_into_live(baseline_live, live, now)

    curated, cur_failures, _ = rebuild_curated(repo_root, live, baseline_cur, now)
    report["curated"] = curated.get("stats") or {}
    report["curatedGateFailures"] = cur_failures
    report["staleOverrides"] = curated.get("staleOverrides") or []

    if cur_failures:
        report["problems"].extend(f"curated gate held: {f}" for f in cur_failures)
        report["durationSec"] = round(time.monotonic() - started, 1)
        return 2, report

    feed = build_android_feed(live, live["generatedAt"])
    feed_problems = validate_android_feed(feed)
    if feed_problems:
        report["fatal"] = f"android-feed validation failed: {'; '.join(feed_problems[:5])}"
        return 1, report

    with tempfile.TemporaryDirectory(prefix="jobdedo-enrich-") as tmp:
        tmp_dir = pathlib.Path(tmp)
        tmp_state = pathlib.Path(state_file) if state_file is not None else (tmp_dir / "state.json")
        state = {
            "pulledAt": iso_z(now),
            "baselines": {
                "live": {
                    "etag": live_reply.etag or semantic_etag("live", baseline_live),
                    "generatedAt": baseline_live.get("generatedAt"),
                    "contentHash": baseline_live.get("contentHash"),
                    "checkedAt": live_reply.checked_at,
                },
                "curated": {
                    "etag": cur_reply.etag or semantic_etag("curated", baseline_cur),
                    "generatedAt": baseline_cur.get("generatedAt"),
                    "contentHash": baseline_cur.get("contentHash"),
                    "checkedAt": cur_reply.checked_at,
                },
                "android-feed": {
                    "etag": af_reply.etag,
                    "generatedAt": af_reply.generated_at,
                    "contentHash": af_reply.content_hash,
                    "checkedAt": af_reply.checked_at,
                }
                if af_reply is not None
                else None,
            },
        }
        save_state(tmp_state, state)
        write_text_atomic(tmp_dir / "live.json", pretty_json(live))
        write_text_atomic(tmp_dir / "curated.json", pretty_json(curated))
        write_text_atomic(tmp_dir / "android-feed.json", pretty_json(feed))

        code, pub_report = publish_snapshots(
            client,
            tmp_dir,
            tmp_state,
            mode="enrich",
            repo_root=repo_root,
            now=now,
            require_worker=True,
            baseline_live=baseline_live,
        )
        report["publish"] = pub_report
        report["durationSec"] = round(time.monotonic() - started, 1)
        return code, report


def render_lane_report_md(report: dict[str, Any]) -> str:
    lines = [f"## JobDedo {report.get('mode', 'lane')} - {report.get('startedAt', '')}", ""]
    if report.get("fatal"):
        return "\n".join(lines + [f"**FATAL:** {report['fatal']}", ""])
    if report.get("durationSec") is not None:
        lines.append(f"- duration: {report['durationSec']} s")
    if "sourcesDue" in report:
        lines.append(
            f"- sources due: **{report.get('sourcesDue')}**, scanned: **{report.get('sourcesScanned', 0)}**, "
            f"304/unchanged: **{report.get('unchanged', 0)}**, new notices: **{report.get('newNotices', 0)}**"
        )
    docs = report.get("documents")
    if isinstance(docs, dict):
        lines.append(
            f"- documents read: {docs.get('read', 0)} (dated {docs.get('dated', 0)}, "
            f"empty {docs.get('empty', 0)}, failed {docs.get('failed', 0)}, ambiguous {docs.get('ambiguous', 0)})"
        )
    pub = report.get("publish")
    if isinstance(pub, dict):
        for name, info in (pub.get("results") or {}).items():
            lines.append(
                f"- publish `{name}`: unchanged={info.get('unchanged')} size={info.get('size')} "
                f"attempts={info.get('attempts')} checkedAt={info.get('checkedAt')}"
            )
        if pub.get("error"):
            lines.append(f"- **publish error:** {pub['error']}")
    for failure in report.get("curatedGateFailures") or []:
        lines.append(f"- curated gate held: {failure}")
    for warning in report.get("warnings") or []:
        lines.append(f"- warning: {warning}")
    for problem in report.get("problems") or []:
        lines.append(f"- warning: {problem}")
    return "\n".join(lines) + "\n"
