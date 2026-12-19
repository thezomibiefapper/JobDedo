import http.server
import json
import threading
import urllib.parse

import pytest

from pipeline.worker import WorkerClient, WorkerConflict, WorkerError

TEST_BEARER = "test-worker-client-value-" * 2
ETAG_1 = '"' + "a" * 64 + '"'
ETAG_2 = '"' + "b" * 64 + '"'
HASH_1 = "0123456789abcdef"


@pytest.fixture()
def fake_worker_server():
    state = {"seen_queries": [], "seen_auth": [], "mode": "ok", "fail_count": 0}

    class Handler(http.server.BaseHTTPRequestHandler):
        def log_message(self, format, *args):
            return

        def _send_json(self, code, data, headers=None):
            raw = json.dumps(data).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(raw)))
            for k, v in (headers or {}).items():
                self.send_header(k, v)
            self.end_headers()
            self.wfile.write(raw)

        def do_GET(self):
            if self.path == "/v1/manifest":
                if state["mode"] == "flaky" and state["fail_count"] < 1:
                    state["fail_count"] += 1
                    self._send_json(503, {"error": "temp"})
                    return
                self._send_json(200, {"generatedAt": "2026-12-18T10:00:00Z", "snapshots": {"live": {"etag": ETAG_1}}})
                return
            if self.path == "/v1/live":
                if self.headers.get("If-None-Match") == ETAG_1:
                    self.send_response(304)
                    self.send_header("ETag", ETAG_1)
                    self.send_header("X-JobDedo-Checked-At", "2026-12-18T10:05:00Z")
                    self.end_headers()
                    return
                self._send_json(
                    200,
                    {"ok": True},
                    {"ETag": ETAG_1, "X-JobDedo-Checked-At": "2026-12-18T10:05:00Z", "X-JobDedo-Content-Hash": HASH_1},
                )
                return
            if self.path == "/v1/news":
                self._send_json(404, {"error": "not_found"})
                return
            self._send_json(404, {"error": "not_found"})

        def do_POST(self):
            parsed = urllib.parse.urlparse(self.path)
            qs = urllib.parse.parse_qs(parsed.query)
            state["seen_queries"].append(qs)
            state["seen_auth"].append(self.headers.get("Authorization"))
            length = int(self.headers.get("Content-Length") or 0)
            body = self.rfile.read(length)
            if self.headers.get("Authorization") != f"Bearer {TEST_BEARER}":
                self._send_json(401, {"error": f"bad auth {TEST_BEARER}"})
                return
            if state["mode"] == "conflict":
                self._send_json(
                    409,
                    {"error": "etag_mismatch", "currentEtag": ETAG_2, "checkedAt": "2026-12-18T10:06:00Z"},
                    {"ETag": ETAG_2, "X-JobDedo-Checked-At": "2026-12-18T10:06:00Z"},
                )
                return
            self._send_json(
                200,
                {
                    "ok": True,
                    "name": qs["name"][0],
                    "etag": self.headers["X-JobDedo-Etag"],
                    "contentHash": self.headers["X-JobDedo-Content-Hash"],
                    "generatedAt": self.headers["X-JobDedo-Generated-At"],
                    "checkedAt": "2026-12-18T10:05:00Z",
                    "unchanged": False,
                    "size": len(body),
                },
            )

    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        yield f"http://127.0.0.1:{server.server_port}", state
    finally:
        server.shutdown()
        server.server_close()


def test_worker_client_get_304_404_manifest_and_retry(fake_worker_server):
    url, state = fake_worker_server
    client = WorkerClient(url, TEST_BEARER, sleep_fn=lambda _: None)

    state["mode"] = "flaky"
    man = client.manifest()
    assert "live" in man["snapshots"]
    assert state["fail_count"] == 1

    got = client.get_snapshot("live")
    assert got is not None and not got.not_modified and got.etag == ETAG_1

    nm = client.get_snapshot("live", if_none_match=ETAG_1)
    assert nm is not None and nm.not_modified and nm.body_bytes == b"" and nm.checked_at == "2026-12-18T10:05:00Z"

    assert client.get_snapshot("news") is None


def test_worker_client_ingest_conflict_url_encodes_base_etag_and_redacts_auth(fake_worker_server):
    url, state = fake_worker_server
    client = WorkerClient(url, TEST_BEARER, sleep_fn=lambda _: None)

    res = client.ingest(
        "live",
        b'{"ok":true}',
        etag=ETAG_1,
        content_hash=HASH_1,
        generated_at="2026-12-18T10:00:00Z",
        base_etag=ETAG_2,
    )
    assert res.ok and res.etag == ETAG_1
    assert state["seen_queries"][0]["baseEtag"] == [ETAG_2]

    state["mode"] = "conflict"
    with pytest.raises(WorkerConflict) as exc:
        client.ingest(
            "live",
            b'{"ok":true}',
            etag=ETAG_1,
            content_hash=HASH_1,
            generated_at="2026-12-18T10:00:00Z",
            base_etag=ETAG_1,
        )
    assert exc.value.current_etag == ETAG_2
    assert exc.value.checked_at == "2026-12-18T10:06:00Z"
    assert len(state["seen_queries"]) == 2  # 409 is not auto-retried inside WorkerClient

    wrong_client = WorkerClient(url, "wrong-value-" * 3, sleep_fn=lambda _: None)
    with pytest.raises(WorkerError) as auth_exc:
        wrong_client.ingest(
            "live",
            b"{}",
            etag=ETAG_1,
            content_hash=HASH_1,
            generated_at="2026-12-18T10:00:00Z",
        )
    assert "wrong-value-" not in str(auth_exc.value)
