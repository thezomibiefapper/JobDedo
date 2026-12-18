import gzip
import http.server
import threading
import time

import pytest

from pipeline.fetcher import Fetcher, registrable_domain

STATE = {"hits": {}, "concurrent": 0, "max_concurrent": 0, "lock": threading.Lock()}


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *args):  # silence
        pass

    def _send(self, status, body=b"", headers=None):
        self.send_response(status)
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):  # noqa: N802
        path = self.path.split("?")[0]
        STATE["hits"][path] = STATE["hits"].get(path, 0) + 1
        ua = self.headers.get("User-Agent", "")
        if path == "/robots.txt":
            return self._send(200, b"User-agent: *\nDisallow: /private\nCrawl-delay: 0\n", {"Content-Type": "text/plain"})
        if path == "/ok":
            assert "JobDedoBot" in ua
            return self._send(200, b"<html>hello</html>", {"Content-Type": "text/html; charset=utf-8"})
        if path == "/private/secret":
            return self._send(200, b"nope")
        if path == "/gzip":
            return self._send(200, gzip.compress(b"<html>zipped</html>"), {"Content-Encoding": "gzip", "Content-Type": "text/html"})
        if path == "/bomb":
            return self._send(200, gzip.compress(b"\0" * (30 * 1024 * 1024)), {"Content-Encoding": "gzip"})
        if path == "/big":
            return self._send(200, b"x" * (3 * 1024 * 1024))
        if path == "/redir-same":
            return self._send(302, b"", {"Location": "/ok"})
        if path == "/redir-loop":
            return self._send(302, b"", {"Location": "/redir-loop"})
        if path == "/redir-away":
            host, port = self.server.server_address
            return self._send(302, b"", {"Location": f"http://localhost:{port}/ok"})
        if path == "/etag":
            if self.headers.get("If-None-Match") == '"v1"':
                return self._send(304, b"", {"ETag": '"v1"'})
            return self._send(200, b"etag-body", {"ETag": '"v1"'})
        if path == "/429":
            if STATE["hits"][path] == 1:
                return self._send(429, b"", {"Retry-After": "1"})
            return self._send(200, b"recovered")
        if path == "/429-long":
            return self._send(429, b"", {"Retry-After": "600"})
        if path == "/500":
            return self._send(500, b"boom")
        if path == "/404":
            return self._send(404, b"missing")
        if path == "/slow":
            time.sleep(2.0)
            return self._send(200, b"late")
        if path == "/hold":
            with STATE["lock"]:
                STATE["concurrent"] += 1
                STATE["max_concurrent"] = max(STATE["max_concurrent"], STATE["concurrent"])
            time.sleep(0.2)
            with STATE["lock"]:
                STATE["concurrent"] -= 1
            return self._send(200, b"held")
        if path == "/latin1":
            return self._send(200, b"caf\xe9", {"Content-Type": "text/html; charset=iso-8859-1"})
        return self._send(404, b"?")


@pytest.fixture(scope="module")
def server():
    srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    yield f"http://127.0.0.1:{srv.server_address[1]}"
    srv.shutdown()


def make(**kw):
    defaults = dict(allow_http=True, allow_private=True, per_host_gap=0.0, timeout=3.0, retries=0, respect_robots=False)
    defaults.update(kw)
    return Fetcher(**defaults)


def test_basic_fetch_sends_honest_user_agent(server):
    r = make().fetch(server + "/ok")
    assert r.ok and r.status == 200 and "hello" in r.text


def test_gzip_is_decoded(server):
    r = make().fetch(server + "/gzip")
    assert r.ok and "zipped" in r.text


def test_gzip_bomb_is_refused(server):
    r = make(max_bytes=1_000_000).fetch(server + "/bomb")
    assert not r.ok and r.failure_kind == "too_large"


def test_oversize_plain_body_is_refused(server):
    r = make(max_bytes=1_000_000).fetch(server + "/big")
    assert not r.ok and r.failure_kind == "too_large"


def test_same_host_redirect_is_followed(server):
    r = make().fetch(server + "/redir-same")
    assert r.ok and "hello" in r.text


def test_redirect_loop_is_stopped(server):
    r = make().fetch(server + "/redir-loop")
    assert not r.ok and r.failure_kind == "redirect_blocked"


def test_redirect_to_other_domain_is_blocked(server):
    r = make().fetch(server + "/redir-away")
    assert not r.ok and r.failure_kind == "redirect_blocked"


def test_redirect_to_explicitly_allowed_host_is_followed(server):
    r = make().fetch(server + "/redir-away", extra_allowed_hosts=["localhost"])
    assert r.ok and "hello" in r.text


def test_conditional_get_returns_not_modified(server):
    first = make().fetch(server + "/etag")
    assert first.ok and first.etag == '"v1"'
    second = make().fetch(server + "/etag", etag=first.etag)
    assert second.ok and second.not_modified and second.status == 304


def test_retry_after_is_honoured_then_succeeds(server):
    slept = []
    f = make(sleep=slept.append)
    r = f.fetch(server + "/429")
    assert r.ok and r.text == "recovered"
    assert slept and slept[0] == 1.0


def test_long_retry_after_gives_up_as_rate_limited(server):
    r = make().fetch(server + "/429-long")
    assert not r.ok and r.failure_kind == "rate_limited"


def test_5xx_is_retried_then_reported(server):
    STATE["hits"]["/500"] = 0
    slept = []
    r = make(retries=1, sleep=slept.append).fetch(server + "/500")
    assert not r.ok and r.failure_kind == "http_5xx"
    assert STATE["hits"]["/500"] == 2 and len(slept) >= 1


def test_4xx_is_not_retried(server):
    STATE["hits"]["/404"] = 0
    r = make(retries=2).fetch(server + "/404")
    assert not r.ok and r.failure_kind == "http_4xx" and r.status == 404
    assert STATE["hits"]["/404"] == 1


def test_timeout_is_reported(server):
    r = make(timeout=0.5).fetch(server + "/slow")
    assert not r.ok and r.failure_kind == "timeout"


def test_robots_disallow_is_respected(server):
    f = make(respect_robots=True)
    assert f.fetch(server + "/ok").ok
    blocked = f.fetch(server + "/private/secret")
    assert not blocked.ok and blocked.failure_kind == "robots"
    assert STATE["hits"].get("/private/secret", 0) == 0


def test_robots_5xx_means_stay_away_this_run():
    class R500(http.server.BaseHTTPRequestHandler):
        def log_message(self, *a):
            pass

        def do_GET(self):  # noqa: N802
            self.send_response(503)
            self.send_header("Content-Length", "0")
            self.end_headers()

    srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), R500)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    try:
        r = make(respect_robots=True).fetch(f"http://127.0.0.1:{srv.server_address[1]}/anything")
        assert not r.ok and r.failure_kind == "robots_unreachable"
    finally:
        srv.shutdown()


def test_private_addresses_are_refused_by_default(server):
    r = Fetcher(allow_http=True, allow_private=False, per_host_gap=0, retries=0, respect_robots=False).fetch(server + "/ok")
    assert not r.ok and r.failure_kind in ("ssrf", "bad_url")


@pytest.mark.parametrize("url", ["ftp://example.org/x", "file:///etc/passwd", "javascript:alert(1)", "http://user:pw@example.org/", "", "not a url"])
def test_bad_urls_are_rejected(url):
    r = Fetcher(per_host_gap=0, retries=0, respect_robots=False).fetch(url)
    assert not r.ok and r.failure_kind == "bad_url"


def test_plain_http_is_refused_unless_allowed():
    r = Fetcher(per_host_gap=0, retries=0, respect_robots=False).fetch("http://example.org/")
    assert not r.ok and r.failure_kind == "bad_url"


def test_non_standard_ports_are_refused_by_default():
    r = Fetcher(per_host_gap=0, retries=0, respect_robots=False).fetch("https://example.org:8443/")
    assert not r.ok and r.failure_kind == "bad_url"


def test_one_in_flight_request_per_host(server):
    STATE["max_concurrent"] = 0
    f = make()
    threads = [threading.Thread(target=lambda: f.fetch(server + "/hold")) for _ in range(4)]
    [t.start() for t in threads]
    [t.join() for t in threads]
    assert STATE["max_concurrent"] == 1


def test_per_host_gap_is_enforced_with_fake_clock(server):
    now = [100.0]
    slept = []

    def sleep(seconds):
        slept.append(seconds)
        now[0] += seconds

    f = make(per_host_gap=5.0, sleep=sleep, clock=lambda: now[0])
    f.fetch(server + "/ok")
    f.fetch(server + "/ok")
    assert any(abs(s - 5.0) < 0.01 for s in slept)


def test_deadline_stops_work(server):
    now = [10.0]
    r = make(deadline=5.0, clock=lambda: now[0]).fetch(server + "/ok")
    assert not r.ok and r.failure_kind == "deadline"


def test_declared_charset_is_used(server):
    r = make().fetch(server + "/latin1")
    assert r.ok and r.text == "café"


def test_unreachable_host_never_raises():
    r = make(timeout=2).fetch("http://nonexistent-host.invalid/")
    assert not r.ok and r.failure_kind in ("network", "timeout")


def test_registrable_domain_handles_indian_suffixes():
    assert registrable_domain("www.upsc.gov.in") == "upsc.gov.in"
    assert registrable_domain("exams.nta.ac.in") == "nta.ac.in"
    assert registrable_domain("ssc.gov.in") == "ssc.gov.in"
    assert registrable_domain("careers.bhel.in") == "bhel.in"
    assert registrable_domain("localhost") == "localhost"


@pytest.mark.parametrize("host", ["127.0.0.1", "10.1.2.3", "192.168.0.10", "172.16.5.5", "169.254.169.254", "::1", "0.0.0.0"])
def test_private_literals_are_detected(host):
    assert Fetcher()._is_private_host(host) is True


def test_public_literal_is_not_private():
    assert Fetcher()._is_private_host("93.184.216.34") is False


@pytest.mark.parametrize("url", ["https://127.0.0.1/", "https://169.254.169.254/latest/meta-data/", "https://[::1]/"])
def test_ssrf_targets_are_refused_before_any_connection(url):
    r = Fetcher(per_host_gap=0, retries=0, respect_robots=False).fetch(url)
    assert not r.ok and r.failure_kind == "ssrf"


def test_per_call_timeout_overrides_default(server):
    r = Fetcher(allow_http=True, allow_private=True, per_host_gap=0, retries=0, respect_robots=False, timeout=10).fetch(server + "/slow", timeout=0.4)
    assert not r.ok and r.failure_kind == "timeout" and r.elapsed_ms < 1800


def test_cross_domain_redirect_allowed_only_by_predicate(server):
    f = make(cross_domain_ok=lambda host: host == "localhost")
    assert f.fetch(server + "/redir-away").ok
    g = make(cross_domain_ok=lambda host: host == "somewhere-else.in")
    assert g.fetch(server + "/redir-away").failure_kind == "redirect_blocked"


def test_keep_bytes_returns_raw_content_and_headers_and_skips_text_for_pdf(server):
    r = make().fetch(server + "/ok", keep_bytes=True)
    assert r.ok and r.content == b"<html>hello</html>" and r.headers.get("Content-Type", "").startswith("text/html")
    assert make().fetch(server + "/ok").content == b""  # not kept unless asked


def test_per_call_size_limit(server):
    assert make(max_bytes=10_000_000).fetch(server + "/big", max_bytes=1_000_000).failure_kind == "too_large"
    assert make(max_bytes=1_000_000).fetch(server + "/big", max_bytes=5_000_000).ok
