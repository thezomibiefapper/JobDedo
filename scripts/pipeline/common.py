"""Shared helpers: time, hashing, JSON, atomic file writes.

All *timestamps* are UTC (``...Z``). All *calendar dates* are IST dates (YYYY-MM-DD).
Never mix the two: convert with ``to_ist`` explicitly.
"""
from __future__ import annotations

import datetime as dt
import hashlib
import json
import os
import pathlib
import tempfile
from typing import Any

UTC = dt.timezone.utc
IST = dt.timezone(dt.timedelta(hours=5, minutes=30), "IST")

BOT_TOKEN = "JobDedoBot"
USER_AGENT = (
    "Mozilla/5.0 (compatible; JobDedoBot/1.0; "
    "+https://github.com/thezomibiefapper/JobDedo)"
)


def utcnow() -> dt.datetime:
    return dt.datetime.now(UTC)


def iso_z(t: dt.datetime) -> str:
    return t.astimezone(UTC).strftime("%Y-%m-%dT%H:%M:%SZ")


def parse_iso(value: str | None) -> dt.datetime | None:
    """Parse an ISO-8601 timestamp (``Z`` or offset). Returns an aware UTC datetime or None."""
    if not value or not isinstance(value, str):
        return None
    text = value.strip()
    if text.endswith("Z"):
        text = text[:-1] + "+00:00"
    try:
        parsed = dt.datetime.fromisoformat(text)
    except ValueError:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=UTC)
    return parsed.astimezone(UTC)


def to_ist(t: dt.datetime) -> dt.datetime:
    return t.astimezone(IST)


def ist_label(t: dt.datetime) -> str:
    return to_ist(t).strftime("%d %b %Y, %H:%M IST")


def ist_date(t: dt.datetime) -> dt.date:
    return to_ist(t).date()


def sha256_hex(text: str | bytes) -> str:
    data = text.encode("utf-8") if isinstance(text, str) else text
    return hashlib.sha256(data).hexdigest()


def short_hash(text: str, n: int = 12) -> str:
    return sha256_hex(text)[:n]


def canonical_json(obj: Any) -> str:
    """Deterministic JSON used for hashing (never for user-facing files)."""
    return json.dumps(obj, sort_keys=True, ensure_ascii=False, separators=(",", ":"))


def pretty_json(obj: Any) -> str:
    return json.dumps(obj, indent=2, ensure_ascii=False) + "\n"


def write_text_atomic(path: pathlib.Path | str, text: str) -> None:
    """Write ``text`` to ``path`` so a crash can never leave a half-written file."""
    target = pathlib.Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix=target.name + ".", suffix=".tmp", dir=str(target.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(tmp_name, target)
    except BaseException:
        try:
            os.unlink(tmp_name)
        except OSError:
            pass
        raise


def read_json(path: pathlib.Path | str, default: Any = None) -> Any:
    try:
        return json.loads(pathlib.Path(path).read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default
