"""Polite, bounded, SSRF-aware HTTP fetching.

Guarantees (each is covered by tests in ``tests/test_fetcher.py``):

* never raises past ``Fetcher.fetch`` — every failure becomes a ``FetchResult``
* identifies itself honestly (``JobDedoBot``) and honours robots.txt + Crawl-delay
* at most ONE in-flight request per host, with a minimum gap between requests
* response size is capped *after* decompression (gzip bombs are refused)
* redirects: max 3, same registrable domain (or an explicitly allowed host), no https->http downgrade
* private / loopback / link-local addresses are refused (SSRF), unless explicitly allowed for tests
* strict TLS first; a relaxed-TLS retry happens only for hosts the caller approves, and the
  result is flagged ``tls_relaxed`` so callers can refuse to treat it as verified
* a global ``deadline`` stops a slow run from hanging the whole job
"""
from __future__ import annotations

import dataclasses
import ipaddress
import random
import re
import socket
import ssl
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import urllib.robotparser
import zlib
from typing import Callable, Iterable

from .common import BOT_TOKEN, USER_AGENT

DEFAULT_ACCEPT = "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.8,*/*;q=0.5"

# Multi-label public suffixes we meet in Indian government domains.
_TWO_LABEL_SUFFIXES = {
    "gov.in", "nic.in", "ac.in", "co.in", "org.in", "res.in", "edu.in", "net.in", "gen.in", "firm.in",
    "ind.in", "bank.in", "co.uk", "org.uk", "com.au",
}


def registrable_domain(host: str) -> str:
    labels = [part for part in host.lower().strip(".").split(".") if part]
    if len(labels) <= 2:
        return ".".join(labels)
    if ".".join(labels[-2:]) in _TWO_LABEL_SUFFIXES:
        return ".".join(labels[-3:])
    return ".".join(labels[-2:])


@dataclasses.dataclass
class FetchResult:
    ok: bool
    url: str
    status: int | None = None
    text: str = ""
    content_type: str = ""
    etag: str | None = None
    last_modified: str | None = None
    not_modified: bool = False
    tls_relaxed: bool = False
    failure_kind: str | None = None  # see FAILURE_KINDS
    error: str = ""
    elapsed_ms: int = 0
    bytes_read: int = 0
    content: bytes = b""          # raw body, only filled when fetch(..., keep_bytes=True) (PDF/document reading)
    headers: dict = dataclasses.field(default_factory=dict)


FAILURE_KINDS = (
    "network", "timeout", "tls", "http_4xx", "http_5xx", "rate_limited", "robots", "robots_unreachable",
    "too_large", "redirect_blocked", "ssrf", "bad_url", "deadline", "decode",
)


class _TooLarge(Exception):
    pass


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):  # noqa: D401 - urllib API
        return None


def _is_cert_error(exc: BaseException) -> bool:
    if isinstance(exc, ssl.SSLCertVerificationError):
        return True
    reason = getattr(exc, "reason", None)
    if isinstance(reason, ssl.SSLCertVerificationError):
        return True
    text = str(reason or exc).lower()
    return "certificate verify failed" in text or "unable to get local issuer" in text


def _decode(raw: bytes, content_type: str) -> str:
    charset = None
    match = re.search(r"charset=([\w\-]+)", content_type or "", re.I)
    if match:
        charset = match.group(1)
    if not charset:
        head = raw[:4096].decode("ascii", errors="ignore")
        meta = re.search(r"<meta[^>]+charset=[\"']?([\w\-]+)", head, re.I)
        if meta:
            charset = meta.group(1)
    for candidate in (charset, "utf-8"):
        if not candidate:
            continue
        try:
            return raw.decode(candidate)
        except (LookupError, UnicodeDecodeError):
            continue
    return raw.decode("latin-1", errors="replace")


class Fetcher:
    def __init__(
        self,
        *,
        user_agent: str = USER_AGENT,
        timeout: float = 20.0,
        max_bytes: int = 4_000_000,
        per_host_gap: float = 2.0,
        max_redirects: int = 3,
        retries: int = 1,
        respect_robots: bool = True,
        allow_http: bool = False,
        allow_private: bool = False,
        tls_fallback: Callable[[str], bool] | None = None,
        cross_domain_ok: Callable[[str], bool] | None = None,
        deadline: float | None = None,
        sleep: Callable[[float], None] = time.sleep,
        clock: Callable[[], float] = time.monotonic,
    ) -> None:
        self.user_agent = user_agent
        self.timeout = timeout
        self.max_bytes = max_bytes
        self.per_host_gap = per_host_gap
        self.max_redirects = max_redirects
        self.retries = retries
        self.respect_robots = respect_robots
        self.allow_http = allow_http
        self.allow_private = allow_private
        self.tls_fallback = tls_fallback or (lambda host: False)
        # Optional: hosts a redirect may legitimately land on even outside the origin's domain
        # (e.g. sbi.co.in -> sbi.bank.in). Everything else about the redirect policy still applies.
        self.cross_domain_ok = cross_domain_ok or (lambda host: False)
        self.deadline = deadline
        self._sleep = sleep
        self._clock = clock
        self._strict_ctx = ssl.create_default_context()
        self._relaxed_ctx = ssl._create_unverified_context()  # only ever used when tls_fallback(host) approves
        self._opener_strict = urllib.request.build_opener(
            _NoRedirect, urllib.request.HTTPSHandler(context=self._strict_ctx)
        )
        self._opener_relaxed = urllib.request.build_opener(
            _NoRedirect, urllib.request.HTTPSHandler(context=self._relaxed_ctx)
        )
        self._host_locks: dict[str, threading.Lock] = {}
        self._last_request: dict[str, float] = {}
        self._meta_lock = threading.Lock()
        self._robots: dict[str, tuple[urllib.robotparser.RobotFileParser | None, str | None]] = {}
        self._crawl_delay: dict[str, float] = {}

    # ------------------------------------------------------------------ public
    def fetch(
        self,
        url: str,
        *,
        extra_allowed_hosts: Iterable[str] = (),
        etag: str | None = None,
        last_modified: str | None = None,
        accept: str = DEFAULT_ACCEPT,
        check_robots: bool | None = None,
        timeout: float | None = None,
        max_bytes: int | None = None,
        keep_bytes: bool = False,
    ) -> FetchResult:
        started = self._clock()
        try:
            result = self._fetch(
                url,
                {h.lower() for h in extra_allowed_hosts},
                etag,
                last_modified,
                accept,
                self.respect_robots if check_robots is None else check_robots,
                timeout or self.timeout,
                max_bytes or self.max_bytes,
                keep_bytes,
            )
        except Exception as exc:  # absolute last line of defence: never raise past the boundary
            result = FetchResult(ok=False, url=url, failure_kind="network", error=f"{type(exc).__name__}: {exc}"[:200])
        result.elapsed_ms = int((self._clock() - started) * 1000)
        return result

    # ----------------------------------------------------------------- helpers
    def _host_lock(self, host: str) -> threading.Lock:
        with self._meta_lock:
            lock = self._host_locks.get(host)
            if lock is None:
                lock = self._host_locks[host] = threading.Lock()
            return lock

    def _check_url(self, url: str) -> tuple[urllib.parse.ParseResult | None, str]:
        try:
            parsed = urllib.parse.urlparse(url)
        except ValueError:
            return None, "unparseable URL"
        scheme = (parsed.scheme or "").lower()
        if scheme not in ("https", "http") or (scheme == "http" and not self.allow_http):
            return None, f"scheme not allowed: {scheme or 'none'}"
        if not parsed.hostname:
            return None, "missing host"
        if parsed.username or parsed.password:
            return None, "credentials in URL are not allowed"
        if not self.allow_private and parsed.port not in (None, 80, 443):
            return None, f"port not allowed: {parsed.port}"
        return parsed, ""

    def _is_private_host(self, host: str) -> bool:
        if self.allow_private:
            return False
        try:
            infos = socket.getaddrinfo(host, None, proto=socket.IPPROTO_TCP)
        except OSError:
            return False  # DNS failure is reported later as a normal network error
        for info in infos:
            try:
                addr = ipaddress.ip_address(info[4][0])
            except ValueError:
                continue
            if addr.is_private or addr.is_loopback or addr.is_link_local or addr.is_reserved or addr.is_multicast or addr.is_unspecified:
                return True
        return False

    def _out_of_time(self) -> bool:
        return self.deadline is not None and self._clock() > self.deadline

    # -------------------------------------------------------------------- core
    def _fetch(self, url, extra_hosts, etag, last_modified, accept, check_robots, timeout, limit, keep_bytes) -> FetchResult:
        parsed, problem = self._check_url(url)
        if parsed is None:
            return FetchResult(ok=False, url=url, failure_kind="bad_url", error=problem)
        origin_domain = registrable_domain(parsed.hostname or "")
        current = url
        relaxed_used = False

        for hop in range(self.max_redirects + 1):
            if self._out_of_time():
                return FetchResult(ok=False, url=current, failure_kind="deadline", error="run time budget exhausted")
            parsed, problem = self._check_url(current)
            if parsed is None:
                return FetchResult(ok=False, url=current, failure_kind="bad_url", error=problem)
            host = (parsed.hostname or "").lower()
            if hop > 0 and registrable_domain(host) != origin_domain and host not in extra_hosts and not self.cross_domain_ok(host):
                return FetchResult(ok=False, url=current, failure_kind="redirect_blocked", error=f"redirect left the allowed domain: {host}")
            if self._is_private_host(host):
                return FetchResult(ok=False, url=current, failure_kind="ssrf", error=f"{host} resolves to a non-public address")
            if check_robots:
                allowed, robots_problem = self._robots_ok(parsed, timeout)
                if not allowed:
                    return FetchResult(ok=False, url=current, failure_kind=robots_problem or "robots", error="blocked by robots.txt" if robots_problem != "robots_unreachable" else "robots.txt unreachable; skipping this run")

            outcome = self._request_with_retries(current, host, etag if hop == 0 else None, last_modified if hop == 0 else None, accept, timeout, limit, keep_bytes)
            if isinstance(outcome, FetchResult):
                outcome.tls_relaxed = outcome.tls_relaxed or relaxed_used
                return outcome
            status, headers, location, relaxed = outcome
            relaxed_used = relaxed_used or relaxed
            if location is None:
                raise RuntimeError("internal: expected redirect location")
            nxt = urllib.parse.urljoin(current, location)
            nxt_parsed, nxt_problem = self._check_url(nxt)
            if nxt_parsed is None:
                return FetchResult(ok=False, url=nxt, failure_kind="redirect_blocked", error=nxt_problem)
            if parsed.scheme == "https" and nxt_parsed.scheme != "https":
                return FetchResult(ok=False, url=nxt, failure_kind="redirect_blocked", error="https to http downgrade refused")
            current = nxt
        return FetchResult(ok=False, url=current, failure_kind="redirect_blocked", error="too many redirects")

    def _request_with_retries(self, url, host, etag, last_modified, accept, timeout, limit=None, keep_bytes=False, retries: int | None = None):
        """Returns a FetchResult (final) or a tuple (status, headers, location, relaxed) for a redirect."""
        attempts = (self.retries if retries is None else retries) + 1
        last: FetchResult | None = None
        for attempt in range(attempts):
            if self._out_of_time():
                return FetchResult(ok=False, url=url, failure_kind="deadline", error="run time budget exhausted")
            out = self._request_once(url, host, etag, last_modified, accept, timeout, limit or self.max_bytes, keep_bytes)
            if isinstance(out, tuple):
                return out
            last = out
            retryable = (not out.ok) and out.failure_kind in ("network", "timeout", "http_5xx")
            if not retryable or attempt == attempts - 1:
                return out
            self._sleep(2.0 * (3 ** attempt) + random.uniform(0, 0.5))
        assert last is not None
        return last

    def _request_once(self, url, host, etag, last_modified, accept, timeout, limit, keep_bytes):
        headers = {
            "User-Agent": self.user_agent,
            "Accept": accept,
            "Accept-Language": "en-IN,en;q=0.9",
            "Accept-Encoding": "gzip",
        }
        if etag:
            headers["If-None-Match"] = etag
        if last_modified:
            headers["If-Modified-Since"] = last_modified
        relaxed = False
        retried_after = False
        while True:
            with self._host_lock(host):
                self._respect_gap(host)
                opener = self._opener_relaxed if relaxed else self._opener_strict
                req = urllib.request.Request(url, headers=headers, method="GET")
                try:
                    with opener.open(req, timeout=timeout) as resp:
                        status = int(resp.status)
                        body = self._read_body(resp, limit)
                        ctype = resp.headers.get("Content-Type", "")
                        is_pdf = body[:64].lstrip().startswith(b"%PDF-")
                        return FetchResult(
                            ok=200 <= status < 300,
                            url=url,
                            status=status,
                            text="" if is_pdf else _decode(body, ctype),
                            content=body if keep_bytes else b"",
                            headers={k: v for k, v in resp.headers.items()},
                            content_type=ctype,
                            etag=resp.headers.get("ETag"),
                            last_modified=resp.headers.get("Last-Modified"),
                            tls_relaxed=relaxed,
                            bytes_read=len(body),
                            failure_kind=None if 200 <= status < 300 else "http_4xx",
                            error="" if 200 <= status < 300 else f"HTTP {status}",
                        )
                except urllib.error.HTTPError as exc:
                    status = int(exc.code)
                    if status == 304:
                        return FetchResult(ok=True, url=url, status=304, not_modified=True, etag=exc.headers.get("ETag") or etag,
                                           last_modified=exc.headers.get("Last-Modified") or last_modified, tls_relaxed=relaxed)
                    if status in (301, 302, 303, 307, 308):
                        location = exc.headers.get("Location")
                        if not location:
                            return FetchResult(ok=False, url=url, status=status, failure_kind="redirect_blocked", error="redirect without Location")
                        return (status, exc.headers, location, relaxed)
                    if status in (429, 503) and not retried_after:
                        delay = self._retry_after(exc.headers.get("Retry-After"))
                        if delay is not None and delay <= 30:
                            retried_after = True
                            self._sleep(delay)
                            continue
                        return FetchResult(ok=False, url=url, status=status, failure_kind="rate_limited", error=f"HTTP {status} (Retry-After {delay})")
                    kind = "rate_limited" if status == 429 else ("http_5xx" if status >= 500 else "http_4xx")
                    return FetchResult(ok=False, url=url, status=status, failure_kind=kind, error=f"HTTP {status}", tls_relaxed=relaxed)
                except _TooLarge:
                    return FetchResult(ok=False, url=url, failure_kind="too_large", error=f"response larger than {limit} bytes", tls_relaxed=relaxed)
                except (socket.timeout, TimeoutError):
                    return FetchResult(ok=False, url=url, failure_kind="timeout", error="timed out", tls_relaxed=relaxed)
                except (urllib.error.URLError, ssl.SSLError, OSError) as exc:
                    if _is_cert_error(exc):
                        if not relaxed and self.tls_fallback(host):
                            relaxed = True
                            continue
                        return FetchResult(ok=False, url=url, failure_kind="tls", error="TLS certificate could not be verified")
                    reason = getattr(exc, "reason", exc)
                    if isinstance(reason, (socket.timeout, TimeoutError)) or "timed out" in str(reason).lower():
                        return FetchResult(ok=False, url=url, failure_kind="timeout", error="timed out")
                    return FetchResult(ok=False, url=url, failure_kind="network", error=str(reason)[:160])

    def _respect_gap(self, host: str) -> None:
        gap = max(self.per_host_gap, self._crawl_delay.get(host, 0.0))
        last = self._last_request.get(host)
        if last is not None:
            wait = gap - (self._clock() - last)
            if wait > 0:
                self._sleep(wait)
        self._last_request[host] = self._clock()

    @staticmethod
    def _retry_after(value: str | None) -> float | None:
        if not value:
            return None
        try:
            return max(0.0, float(value))
        except ValueError:
            return None

    def _read_body(self, resp, limit: int) -> bytes:
        encoding = (resp.headers.get("Content-Encoding") or "").lower()
        decomp = zlib.decompressobj(16 + zlib.MAX_WBITS) if "gzip" in encoding else None
        out = bytearray()
        raw_total = 0
        while True:
            chunk = resp.read(65536)
            if not chunk:
                break
            raw_total += len(chunk)
            if raw_total > limit:
                raise _TooLarge()
            if decomp is None:
                out += chunk
                if len(out) > limit:
                    raise _TooLarge()
                continue
            buf = chunk
            while buf:
                try:
                    data = decomp.decompress(buf, limit + 1 - len(out))
                except zlib.error:
                    # Server lied about gzip. Treat the remaining payload as plain bytes.
                    decomp = None
                    out += buf
                    break
                out += data
                if len(out) > limit:
                    raise _TooLarge()
                buf = decomp.unconsumed_tail
                if not data and not buf:
                    break
        return bytes(out)

    # ------------------------------------------------------------------ robots
    def _robots_ok(self, parsed: urllib.parse.ParseResult, timeout: float) -> tuple[bool, str | None]:
        origin = f"{parsed.scheme}://{parsed.netloc}"
        host = (parsed.hostname or "").lower()
        if origin not in self._robots:
            self._robots[origin] = self._load_robots(origin, host, timeout)
        rp, problem = self._robots[origin]
        if problem:
            return False, problem
        if rp is None:
            return True, None
        path = parsed.path or "/"
        if parsed.query:
            path += "?" + parsed.query
        return rp.can_fetch(BOT_TOKEN, urllib.parse.urlunparse((parsed.scheme, parsed.netloc, path, "", "", ""))), "robots"

    def _load_robots(self, origin: str, host: str, timeout: float):
        result = self._request_with_retries(origin + "/robots.txt", host, None, None, "text/plain,*/*;q=0.5", min(timeout, 10.0), retries=1)
        if isinstance(result, tuple):
            return None, None  # a redirect on robots.txt: treat as "no robots rules" rather than follow it
        if result.ok and result.status == 200:
            rp = urllib.robotparser.RobotFileParser()
            rp.parse(result.text.splitlines())
            delay = rp.crawl_delay(BOT_TOKEN)
            if delay:
                self._crawl_delay[host] = min(float(delay), 10.0)
            return rp, None
        if result.failure_kind == "deadline":
            return None, "deadline"
        if result.status is not None and 400 <= result.status < 500 and result.status != 429:
            return None, None  # RFC 9309: non-429 4xx (including 403/404/418) means "no restrictions"
        return None, "robots_unreachable"  # 5xx / 429 / network: stay away for this run
