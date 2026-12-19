"""Minimal stdlib HTTP client for the Cloudflare Worker snapshot edge.

Never logs or includes the ingest secret in error messages.
"""
from __future__ import annotations

import dataclasses
import json
import os
import time
import urllib.error
import urllib.parse
import urllib.request
from typing import Any, Callable

MAX_GET_BYTES = 2_000_000
MAX_INGEST_BYTES = 1_800_000
SNAPSHOT_NAMES = ("live", "curated", "news", "android-feed")


class WorkerError(RuntimeError):
    """Raised on configuration, transport, or non-2xx Worker errors."""


class WorkerConflict(WorkerError):
    """Raised on HTTP 409 optimistic-lock mismatch during ingest."""

    def __init__(
        self,
        message: str,
        *,
        current_etag: str | None = None,
        checked_at: str | None = None,
        status: int = 409,
    ) -> None:
        super().__init__(message)
        self.current_etag = current_etag
        self.checked_at = checked_at
        self.status = status


@dataclasses.dataclass(frozen=True)
class FetchReply:
    status: int
    headers: dict[str, str]
    body_bytes: bytes


@dataclasses.dataclass(frozen=True)
class SnapshotReply:
    name: str
    body_bytes: bytes
    etag: str | None
    content_hash: str | None
    generated_at: str | None
    checked_at: str | None
    not_modified: bool = False


@dataclasses.dataclass(frozen=True)
class IngestReply:
    ok: bool
    name: str
    etag: str
    content_hash: str
    generated_at: str
    checked_at: str
    unchanged: bool
    size: int


def _normalize_headers(raw_headers: Any) -> dict[str, str]:
    if not raw_headers:
        return {}
    return {str(k).lower(): str(v) for k, v in raw_headers.items()}


def _safe_error_snippet(body: bytes, secret: str | None) -> str:
    text = body.decode("utf-8", errors="replace").strip()[:200]
    if secret:
        text = text.replace(secret, "[REDACTED]")
    return text


class WorkerClient:
    """HTTP client for ``GET /v1/*`` and authenticated ``POST /v1/ingest``."""

    def __init__(
        self,
        base_url: str,
        secret: str | None = None,
        *,
        timeout: float = 15.0,
        opener: Callable[..., Any] | None = None,
        sleep_fn: Callable[[float], None] = time.sleep,
    ) -> None:
        cleaned = (base_url or "").strip().rstrip("/")
        if not cleaned.startswith(("https://", "http://")):
            raise WorkerError("JOBDEDO_WORKER_URL must start with https:// or http://")
        self.base_url = cleaned
        self._secret = (secret or "").strip() or None
        self.timeout = float(timeout)
        self._opener = opener or urllib.request.urlopen
        self._sleep = sleep_fn

    @classmethod
    def from_env(
        cls,
        base_url: str | None = None,
        secret: str | None = None,
        *,
        timeout: float = 15.0,
    ) -> "WorkerClient":
        resolved_url = base_url if base_url is not None else os.environ.get("JOBDEDO_WORKER_URL", "")
        resolved_secret = secret if secret is not None else os.environ.get("JOBDEDO_INGEST_SECRET", "")
        return cls(resolved_url, resolved_secret, timeout=timeout)

    def _open_once(self, req: urllib.request.Request, *, max_bytes: int) -> FetchReply:
        try:
            with self._opener(req, timeout=self.timeout) as resp:
                status = int(getattr(resp, "status", resp.getcode()))
                headers = _normalize_headers(getattr(resp, "headers", None))
                if status == 304:
                    return FetchReply(status=304, headers=headers, body_bytes=b"")
                data = resp.read(max_bytes + 1)
                if len(data) > max_bytes:
                    raise WorkerError(f"Worker response exceeded {max_bytes} bytes")
                return FetchReply(status=status, headers=headers, body_bytes=data)
        except urllib.error.HTTPError as exc:
            headers = _normalize_headers(exc.headers)
            try:
                data = exc.read(max_bytes + 1) if exc.fp is not None else b""
            except OSError:
                data = b""
            if len(data) > max_bytes:
                data = data[:max_bytes]
            return FetchReply(status=int(exc.code), headers=headers, body_bytes=data)

    def fetch_response(self, path: str, *, if_none_match: str | None = None) -> FetchReply:
        if not path.startswith("/"):
            path = "/" + path
        url = self.base_url + path
        headers = {
            "Accept": "application/json",
            "User-Agent": "JobDedo-Pipeline/1.0",
        }
        if if_none_match:
            headers["If-None-Match"] = if_none_match

        last_err: Exception | None = None
        for attempt in range(3):
            req = urllib.request.Request(url, headers=headers, method="GET")
            try:
                reply = self._open_once(req, max_bytes=MAX_GET_BYTES)
                if reply.status >= 500 and attempt < 2:
                    self._sleep(0.2 * (attempt + 1))
                    continue
                return reply
            except (urllib.error.URLError, TimeoutError, OSError) as exc:
                last_err = exc
                if attempt < 2:
                    self._sleep(0.2 * (attempt + 1))
                    continue
        raise WorkerError(f"GET {path} failed: {type(last_err).__name__}: {last_err}")

    def get_snapshot(self, name: str, *, if_none_match: str | None = None) -> SnapshotReply | None:
        if name not in SNAPSHOT_NAMES:
            raise WorkerError(f"Unknown snapshot name: {name!r}")
        reply = self.fetch_response(f"/v1/{name}", if_none_match=if_none_match)
        if reply.status == 404:
            return None
        if reply.status == 304:
            return SnapshotReply(
                name=name,
                body_bytes=b"",
                etag=reply.headers.get("etag") or if_none_match,
                content_hash=reply.headers.get("x-jobdedo-content-hash"),
                generated_at=reply.headers.get("x-jobdedo-generated-at"),
                checked_at=reply.headers.get("x-jobdedo-checked-at"),
                not_modified=True,
            )
        if reply.status != 200:
            snippet = _safe_error_snippet(reply.body_bytes, self._secret)
            raise WorkerError(f"GET /v1/{name} returned HTTP {reply.status}: {snippet}")
        if not reply.body_bytes:
            raise WorkerError(f"GET /v1/{name} returned empty body")
        return SnapshotReply(
            name=name,
            body_bytes=reply.body_bytes,
            etag=reply.headers.get("etag"),
            content_hash=reply.headers.get("x-jobdedo-content-hash"),
            generated_at=reply.headers.get("x-jobdedo-generated-at"),
            checked_at=reply.headers.get("x-jobdedo-checked-at"),
            not_modified=False,
        )

    def manifest(self) -> dict[str, Any]:
        reply = self.fetch_response("/v1/manifest")
        if reply.status != 200:
            snippet = _safe_error_snippet(reply.body_bytes, self._secret)
            raise WorkerError(f"GET /v1/manifest returned HTTP {reply.status}: {snippet}")
        try:
            data = json.loads(reply.body_bytes.decode("utf-8"))
        except (UnicodeDecodeError, ValueError) as exc:
            raise WorkerError(f"Invalid manifest JSON: {exc}") from None
        if not isinstance(data, dict) or not isinstance(data.get("snapshots"), dict):
            raise WorkerError("Manifest JSON missing 'snapshots' object")
        return data

    def ingest(
        self,
        name: str,
        body: bytes,
        *,
        etag: str,
        content_hash: str,
        generated_at: str,
        base_etag: str | None = None,
    ) -> IngestReply:
        if name not in SNAPSHOT_NAMES:
            raise WorkerError(f"Unknown snapshot name: {name!r}")
        if not self._secret:
            raise WorkerError("JOBDEDO_INGEST_SECRET is required for ingest")
        if len(body) > MAX_INGEST_BYTES:
            raise WorkerError(f"Snapshot {name} is {len(body)} bytes (limit {MAX_INGEST_BYTES})")

        params: dict[str, str] = {"name": name}
        if base_etag is not None:
            params["baseEtag"] = base_etag
        url = f"{self.base_url}/v1/ingest?{urllib.parse.urlencode(params)}"
        headers = {
            "Authorization": f"Bearer {self._secret}",
            "Content-Type": "application/json; charset=utf-8",
            "Accept": "application/json",
            "User-Agent": "JobDedo-Pipeline/1.0",
            "X-JobDedo-Etag": etag,
            "X-JobDedo-Content-Hash": content_hash,
            "X-JobDedo-Generated-At": generated_at,
        }

        last_err: Exception | None = None
        reply: FetchReply | None = None
        for attempt in range(3):
            req = urllib.request.Request(url, data=body, headers=headers, method="POST")
            try:
                reply = self._open_once(req, max_bytes=64_000)
                break
            except (urllib.error.URLError, TimeoutError, OSError) as exc:
                last_err = exc
                if attempt < 2:
                    self._sleep(0.2 * (attempt + 1))
                    continue
        if reply is None:
            raise WorkerError(f"POST /v1/ingest ({name}) network failure: {type(last_err).__name__}")

        if reply.status == 409:
            current_etag = reply.headers.get("etag")
            checked_at = reply.headers.get("x-jobdedo-checked-at")
            try:
                payload = json.loads(reply.body_bytes.decode("utf-8"))
                if isinstance(payload, dict):
                    current_etag = payload.get("currentEtag") or current_etag
                    checked_at = payload.get("checkedAt") or checked_at
            except (UnicodeDecodeError, ValueError):
                pass
            raise WorkerConflict(
                f"Conflict publishing {name} (base={base_etag}, current={current_etag})",
                current_etag=current_etag,
                checked_at=checked_at,
                status=409,
            )

        if reply.status != 200:
            snippet = _safe_error_snippet(reply.body_bytes, self._secret)
            raise WorkerError(f"POST /v1/ingest ({name}) returned HTTP {reply.status}: {snippet}")

        try:
            payload = json.loads(reply.body_bytes.decode("utf-8"))
        except (UnicodeDecodeError, ValueError) as exc:
            raise WorkerError(f"Invalid ingest response JSON for {name}: {exc}") from None
        if not isinstance(payload, dict) or not payload.get("ok"):
            raise WorkerError(f"Unexpected ingest response payload for {name}")
        return IngestReply(
            ok=True,
            name=str(payload.get("name") or name),
            etag=str(payload.get("etag") or etag),
            content_hash=str(payload.get("contentHash") or content_hash),
            generated_at=str(payload.get("generatedAt") or generated_at),
            checked_at=str(payload.get("checkedAt") or ""),
            unchanged=bool(payload.get("unchanged")),
            size=int(payload.get("size") or len(body)),
        )
