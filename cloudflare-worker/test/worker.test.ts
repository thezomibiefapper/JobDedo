import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker, {
  CRON_ENRICH,
  CRON_FAST,
  CRON_FULL,
  MAX_BODY_BYTES,
  constantTimeEqual,
  dispatchWorkflowForCron,
  etagMatches,
  handleFetch,
  type Env,
} from "../src/index";

interface StoredSnapshot {
  name: string;
  body: string;
  etag: string;
  content_hash: string;
  generated_at: string;
  checked_at: string;
  updated_at: string;
  size: number;
}

interface AuditRow {
  id: number;
  name: string;
  result: string;
  etag: string | null;
  base_etag: string | null;
  bytes: number;
  created_at: string;
}

class FakeD1Database {
  snapshots = new Map<string, StoredSnapshot>();
  auditRows: AuditRow[] = [];
  failHealth = false;
  failNextInsertUnique = false;
  failNextUpdate = false;
  private nextAuditId = 1;

  prepare(query: string): D1PreparedStatement {
    const db = this;
    let params: unknown[] = [];

    const stmt = {
      bind(...values: unknown[]) {
        params = values;
        return stmt;
      },
      async first<T = Record<string, unknown>>(): Promise<T | null> {
        const q = query.trim();
        if (q.startsWith("SELECT 1")) {
          if (db.failHealth) throw new Error("d1 unavailable");
          return { ok: 1 } as T;
        }
        if (q.includes("FROM snapshots WHERE name = ?")) {
          const name = String(params[0]);
          const row = db.snapshots.get(name);
          return row ? ({ ...row } as T) : null;
        }
        return null;
      },
      async all<T = Record<string, unknown>>(): Promise<D1Result<T>> {
        const q = query.trim();
        if (q.includes("FROM snapshots ORDER BY name")) {
          const results = Array.from(db.snapshots.values())
            .sort((a, b) => a.name.localeCompare(b.name))
            .map((row) => ({
              name: row.name,
              etag: row.etag,
              content_hash: row.content_hash,
              generated_at: row.generated_at,
              checked_at: row.checked_at,
              size: row.size,
              updated_at: row.updated_at,
            })) as T[];
          return { success: true, results, meta: { duration: 0 } as D1Result<T>["meta"] };
        }
        return { success: true, results: [], meta: { duration: 0 } as D1Result<T>["meta"] };
      },
      async run(): Promise<D1Result> {
        const q = query.trim();
        if (q.startsWith("INSERT INTO ingest_runs")) {
          db.auditRows.push({
            id: db.nextAuditId++,
            name: String(params[0]),
            result: String(params[1]),
            etag: (params[2] as string | null) ?? null,
            base_etag: (params[3] as string | null) ?? null,
            bytes: Number(params[4]),
            created_at: String(params[5]),
          });
          return { success: true, results: [], meta: { changes: 1 } as D1Result["meta"] };
        }
        if (q.startsWith("INSERT INTO snapshots")) {
          if (db.failNextInsertUnique) {
            db.failNextInsertUnique = false;
            db.snapshots.set("curated", {
              name: "curated",
              body: "{}",
              etag: ETAG_3,
              content_hash: HASH_1,
              generated_at: "2026-12-18T10:00:00Z",
              checked_at: "2026-12-18T10:04:00Z",
              updated_at: "2026-12-18T10:04:00Z",
              size: 2,
            });
            throw new Error("UNIQUE constraint failed: snapshots.name");
          }
          const [name, body, etag, content_hash, generated_at, checked_at, updated_at, size] = params;
          const key = String(name);
          if (db.snapshots.has(key)) {
            throw new Error("UNIQUE constraint failed: snapshots.name");
          }
          db.snapshots.set(key, {
            name: key,
            body: String(body),
            etag: String(etag),
            content_hash: String(content_hash),
            generated_at: String(generated_at),
            checked_at: String(checked_at),
            updated_at: String(updated_at),
            size: Number(size),
          });
          return { success: true, results: [], meta: { changes: 1 } as D1Result["meta"] };
        }
        if (db.failNextUpdate) {
          db.failNextUpdate = false;
          throw new Error("storage boom");
        }
        if (q === "UPDATE snapshots SET checked_at = ?, updated_at = ? WHERE name = ? AND etag = ?") {
          const [checked_at, updated_at, name, etag] = params;
          const row = db.snapshots.get(String(name));
          if (!row || row.etag !== String(etag)) {
            return { success: true, results: [], meta: { changes: 0 } as D1Result["meta"] };
          }
          row.checked_at = String(checked_at);
          row.updated_at = String(updated_at);
          return { success: true, results: [], meta: { changes: 1 } as D1Result["meta"] };
        }
        if (q === "UPDATE snapshots SET checked_at = ?, updated_at = ? WHERE name = ?") {
          const [checked_at, updated_at, name] = params;
          const row = db.snapshots.get(String(name));
          if (!row) {
            return { success: true, results: [], meta: { changes: 0 } as D1Result["meta"] };
          }
          row.checked_at = String(checked_at);
          row.updated_at = String(updated_at);
          return { success: true, results: [], meta: { changes: 1 } as D1Result["meta"] };
        }
        if (
          q ===
          "UPDATE snapshots SET body = ?, etag = ?, content_hash = ?, generated_at = ?, checked_at = ?, updated_at = ?, size = ? WHERE name = ? AND etag = ?"
        ) {
          const [body, etag, content_hash, generated_at, checked_at, updated_at, size, name, base] = params;
          const row = db.snapshots.get(String(name));
          if (!row || row.etag !== String(base)) {
            return { success: true, results: [], meta: { changes: 0 } as D1Result["meta"] };
          }
          db.snapshots.set(String(name), {
            name: String(name),
            body: String(body),
            etag: String(etag),
            content_hash: String(content_hash),
            generated_at: String(generated_at),
            checked_at: String(checked_at),
            updated_at: String(updated_at),
            size: Number(size),
          });
          return { success: true, results: [], meta: { changes: 1 } as D1Result["meta"] };
        }
        if (
          q ===
          "UPDATE snapshots SET body = ?, etag = ?, content_hash = ?, generated_at = ?, checked_at = ?, updated_at = ?, size = ? WHERE name = ?"
        ) {
          const [body, etag, content_hash, generated_at, checked_at, updated_at, size, name] = params;
          if (!db.snapshots.has(String(name))) {
            return { success: true, results: [], meta: { changes: 0 } as D1Result["meta"] };
          }
          db.snapshots.set(String(name), {
            name: String(name),
            body: String(body),
            etag: String(etag),
            content_hash: String(content_hash),
            generated_at: String(generated_at),
            checked_at: String(checked_at),
            updated_at: String(updated_at),
            size: Number(size),
          });
          return { success: true, results: [], meta: { changes: 1 } as D1Result["meta"] };
        }
        throw new Error(`Unhandled query in FakeD1Database: ${q}`);
      },
    };
    return stmt as unknown as D1PreparedStatement;
  }
}

const TEST_AUTH_VALUE = "test-only-ingest-value-".repeat(2);
const TEST_DISPATCH_VALUE = "test-only-dispatch-value-".repeat(2);
const ETAG_1 = `"${"a".repeat(64)}"`;
const ETAG_2 = `"${"b".repeat(64)}"`;
const ETAG_3 = `"${"c".repeat(64)}"`;
const HASH_1 = "0123456789abcdef";
const HASH_2 = "fedcba9876543210";

function makeEnv(db: FakeD1Database, over: Partial<Env> = {}): Env {
  return {
    DB: db as unknown as D1Database,
    INGEST_SECRET: TEST_AUTH_VALUE,
    GITHUB_DISPATCH_TOKEN: TEST_DISPATCH_VALUE,
    GITHUB_REPO: "owner/repo",
    GITHUB_REF: "main",
    FAST_WORKFLOW: "fast-watch.yml",
    ENRICH_WORKFLOW: "enrich.yml",
    FULL_WORKFLOW: "refresh-data.yml",
    ...over,
  };
}

function ingestRequest(
  name: string,
  body: string,
  opts: {
    baseEtag?: string;
    auth?: string | null;
    contentType?: string;
    etag?: string;
    contentHash?: string;
    generatedAt?: string;
    contentLength?: string;
    path?: string;
    method?: string;
  } = {},
): Request {
  const query = new URLSearchParams({ name });
  if (opts.baseEtag !== undefined) query.set("baseEtag", opts.baseEtag);
  const headers = new Headers();
  if (opts.auth !== null) {
    headers.set("Authorization", opts.auth ?? `Bearer ${TEST_AUTH_VALUE}`);
  }
  headers.set("Content-Type", opts.contentType ?? "application/json; charset=utf-8");
  if (opts.etag !== "") headers.set("X-JobDedo-Etag", opts.etag ?? ETAG_1);
  if (opts.contentHash !== "") headers.set("X-JobDedo-Content-Hash", opts.contentHash ?? HASH_1);
  if (opts.generatedAt !== "") {
    headers.set("X-JobDedo-Generated-At", opts.generatedAt ?? "2026-12-18T10:00:00Z");
  }
  if (opts.contentLength) headers.set("Content-Length", opts.contentLength);
  return new Request(`https://worker.example${opts.path ?? "/v1/ingest"}?${query.toString()}`, {
    method: opts.method ?? "POST",
    headers,
    body: opts.method === "GET" ? undefined : body,
  });
}

describe("cloudflare worker", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-12-18T10:05:00Z"));
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it("handles CORS preflight and exposes required headers", async () => {
    const db = new FakeD1Database();
    const res = await handleFetch(
      new Request("https://worker.example/v1/live", { method: "OPTIONS" }),
      makeEnv(db),
    );
    expect(res.status).toBe(204);
    expect(res.headers.get("Access-Control-Allow-Origin")).toBe("*");
    expect(res.headers.get("Access-Control-Allow-Methods")).toBe("GET, OPTIONS");
    expect(res.headers.get("Access-Control-Allow-Headers")).toBe("If-None-Match");
    expect(res.headers.get("Access-Control-Expose-Headers")).toContain("X-JobDedo-Checked-At");
    expect(res.headers.get("X-Content-Type-Options")).toBe("nosniff");
  });

  it("supports health checks including D1 failure -> 503", async () => {
    const db = new FakeD1Database();
    const ok = await handleFetch(new Request("https://worker.example/health"), makeEnv(db));
    expect(ok.status).toBe(200);
    expect(await ok.json()).toEqual({
      ok: true,
      service: "jobdedo-data",
      time: "2026-12-18T10:05:00Z",
    });

    db.failHealth = true;
    const fail = await handleFetch(new Request("https://worker.example/health"), makeEnv(db));
    expect(fail.status).toBe(503);
    expect(await fail.json()).toEqual({ ok: false, error: "storage_unavailable" });
  });

  it("ingests snapshots, supports heartbeat without replacing body, and serves 200/304 with aliases", async () => {
    const db = new FakeD1Database();
    const env = makeEnv(db);
    const body1 = '{\n  "notices": [1]\n}\n';
    const ins = await handleFetch(ingestRequest("live", body1), env);
    expect(ins.status).toBe(200);
    expect(await ins.json()).toEqual({
      ok: true,
      name: "live",
      etag: ETAG_1,
      contentHash: HASH_1,
      generatedAt: "2026-12-18T10:00:00Z",
      checkedAt: "2026-12-18T10:05:00Z",
      unchanged: false,
      size: new TextEncoder().encode(body1).byteLength,
    });

    // GET 200 on primary and legacy alias
    const get1 = await handleFetch(new Request("https://worker.example/v1/live"), env);
    expect(get1.status).toBe(200);
    expect(await get1.text()).toBe(body1);
    expect(get1.headers.get("ETag")).toBe(ETAG_1);
    expect(get1.headers.get("X-JobDedo-Checked-At")).toBe("2026-12-18T10:05:00Z");
    expect(get1.headers.get("X-JobDedo-Generated-At")).toBe("2026-12-18T10:00:00Z");
    expect(get1.headers.get("X-JobDedo-Content-Hash")).toBe(HASH_1);
    expect(get1.headers.get("Cache-Control")).toBe("no-cache");
    expect(get1.headers.get("X-Content-Type-Options")).toBe("nosniff");
    expect(get1.headers.get("Access-Control-Expose-Headers")).toContain("ETag");

    const alias = await handleFetch(new Request("https://worker.example/live.json"), env);
    expect(alias.status).toBe(200);
    expect(await alias.text()).toBe(body1);

    // Heartbeat with same ETag keeps old body & generatedAt, bumps checkedAt
    vi.setSystemTime(new Date("2026-12-18T10:10:00Z"));
    const hb = await handleFetch(
      ingestRequest("live", '{"notices":[999]}', {
        baseEtag: ETAG_1,
        etag: ETAG_1,
        generatedAt: "2026-12-18T10:10:00Z",
      }),
      env,
    );
    expect(hb.status).toBe(200);
    expect(await hb.json()).toMatchObject({
      unchanged: true,
      generatedAt: "2026-12-18T10:00:00Z",
      checkedAt: "2026-12-18T10:10:00Z",
    });

    // 304 for exact, weak, list, and wildcard If-None-Match
    for (const inm of [ETAG_1, `W/${ETAG_1}`, `${ETAG_2}, ${ETAG_1}`, "*"]) {
      const res304 = await handleFetch(
        new Request("https://worker.example/v1/live", { headers: { "If-None-Match": inm } }),
        env,
      );
      expect(res304.status).toBe(304);
      expect(await res304.text()).toBe("");
      expect(res304.headers.get("ETag")).toBe(ETAG_1);
      expect(res304.headers.get("X-JobDedo-Checked-At")).toBe("2026-12-18T10:10:00Z");
      expect(res304.headers.get("Access-Control-Expose-Headers")).toContain("X-JobDedo-Checked-At");
    }

    // Mismatch returns 200 with unchanged original body
    const getMismatch = await handleFetch(
      new Request("https://worker.example/v1/live", { headers: { "If-None-Match": ETAG_2 } }),
      env,
    );
    expect(getMismatch.status).toBe(200);
    expect(await getMismatch.text()).toBe(body1);

    // Update with matching baseEtag succeeds
    vi.setSystemTime(new Date("2026-12-18T10:15:00Z"));
    const body2 = '{"notices":[1,2]}';
    const upd = await handleFetch(
      ingestRequest("live", body2, {
        baseEtag: ETAG_1,
        etag: ETAG_2,
        contentHash: HASH_2,
        generatedAt: "2026-12-18T10:15:00Z",
      }),
      env,
    );
    expect(upd.status).toBe(200);
    expect(await upd.json()).toMatchObject({ unchanged: false, etag: ETAG_2 });

    expect(db.auditRows.map((r) => r.result)).toEqual([
      "ok_inserted",
      "ok_unchanged",
      "ok_updated",
    ]);
  });

  it("returns 409 on stale baseEtag (even when submitted etag equals current) and on insert race", async () => {
    const db = new FakeD1Database();
    const env = makeEnv(db);
    await handleFetch(ingestRequest("live", '{"v":1}', { etag: ETAG_1 }), env);
    await handleFetch(
      ingestRequest("live", '{"v":2}', { baseEtag: ETAG_1, etag: ETAG_2, contentHash: HASH_2 }),
      env,
    );

    const stale = await handleFetch(
      ingestRequest("live", '{"v":2}', { baseEtag: ETAG_1, etag: ETAG_2 }),
      env,
    );
    expect(stale.status).toBe(409);
    expect(stale.headers.get("ETag")).toBe(ETAG_2);
    expect(stale.headers.get("X-JobDedo-Checked-At")).toBe("2026-12-18T10:05:00Z");
    expect(await stale.json()).toEqual({
      error: "etag_mismatch",
      currentEtag: ETAG_2,
      checkedAt: "2026-12-18T10:05:00Z",
    });

    // Unique constraint race on bootstrap insert -> 409
    const db2 = new FakeD1Database();
    db2.failNextInsertUnique = true;
    const race = await handleFetch(ingestRequest("curated", "{}", { etag: ETAG_1 }), makeEnv(db2));
    expect(race.status).toBe(409);
    expect(race.headers.get("ETag")).toBe(ETAG_3);
  });

  it("rejects unauthorized, misconfigured, and invalid ingest requests safely", async () => {
    const db = new FakeD1Database();
    const env = makeEnv(db);

    const missingAuth = await handleFetch(ingestRequest("live", "{}", { auth: null }), env);
    expect(missingAuth.status).toBe(401);
    expect(missingAuth.headers.get("WWW-Authenticate")).toBe("Bearer");

    const wrongAuth = await handleFetch(ingestRequest("live", "{}", { auth: "Bearer nope" }), env);
    expect(wrongAuth.status).toBe(401);
    expect(db.auditRows).toHaveLength(0); // unauthenticated probes do not write audit rows

    const misconf = await handleFetch(
      ingestRequest("live", "{}"),
      makeEnv(db, { INGEST_SECRET: "short" }),
    );
    expect(misconf.status).toBe(503);

    const badName = await handleFetch(ingestRequest("unknown", "{}"), env);
    expect(badName.status).toBe(400);

    const badType = await handleFetch(ingestRequest("live", "{}", { contentType: "text/plain" }), env);
    expect(badType.status).toBe(415);

    const badEtag = await handleFetch(ingestRequest("live", "{}", { etag: "weak" }), env);
    expect(badEtag.status).toBe(400);

    const badHash = await handleFetch(ingestRequest("live", "{}", { contentHash: "short" }), env);
    expect(badHash.status).toBe(400);

    const badDate = await handleFetch(
      ingestRequest("live", "{}", { generatedAt: "2026-02-30T00:00:00Z" }),
      env,
    );
    expect(badDate.status).toBe(400);

    const badBase = await handleFetch(ingestRequest("live", "{}", { baseEtag: "bad" }), env);
    expect(badBase.status).toBe(400);

    const notObj = await handleFetch(ingestRequest("live", "[1,2,3]"), env);
    expect(notObj.status).toBe(400);

    const bigHeader = await handleFetch(
      ingestRequest("live", "{}", { contentLength: String(MAX_BODY_BYTES + 1) }),
      env,
    );
    expect(bigHeader.status).toBe(413);

    // Multi-byte UTF-8 body exceeding byte cap even though char count is smaller
    const emojiBody = `{"x":"${"🚀".repeat(500_000)}"}`;
    expect(emojiBody.length).toBeLessThan(MAX_BODY_BYTES);
    expect(new TextEncoder().encode(emojiBody).byteLength).toBeGreaterThan(MAX_BODY_BYTES);
    const bigUtf8 = await handleFetch(ingestRequest("live", emojiBody), env);
    expect(bigUtf8.status).toBe(413);
    expect(db.snapshots.size).toBe(0);
    expect(db.auditRows.every((r) => r.result === "rejected")).toBe(true);
  });

  it("returns manifest metadata without bodies for all four snapshots and 404 when missing", async () => {
    const db = new FakeD1Database();
    const env = makeEnv(db);
    expect((await handleFetch(new Request("https://worker.example/v1/live"), env)).status).toBe(404);

    for (const [name, alias] of [
      ["live", "/live.json"],
      ["curated", "/curated.json"],
      ["news", "/news-feed.json"],
      ["android-feed", "/android-feed.json"],
    ] as const) {
      await handleFetch(ingestRequest(name, `{"n":"${name}"}`), env);
      const res = await handleFetch(new Request(`https://worker.example${alias}`), env);
      expect(res.status).toBe(200);
    }

    const man = await handleFetch(new Request("https://worker.example/v1/manifest"), env);
    expect(man.status).toBe(200);
    const json = (await man.json()) as { snapshots: Record<string, Record<string, unknown>> };
    expect(Object.keys(json.snapshots).sort()).toEqual(["android-feed", "curated", "live", "news"]);
    expect(json.snapshots.news.url).toBe("/v1/news");
    expect(json.snapshots["android-feed"].url).toBe("/v1/android-feed");
    expect(json.snapshots.live.body).toBeUndefined();
  });

  it("maps crons to workflows and handles GitHub dispatch failures without throwing", async () => {
    const db = new FakeD1Database();
    const env = makeEnv(db);
    const calls: Array<{ url: string; init: RequestInit }> = [];
    const fakeFetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({ url: String(input), init: init ?? {} });
      return new Response(null, { status: 204 });
    });

    await dispatchWorkflowForCron(CRON_FAST, env, fakeFetch as unknown as typeof fetch);
    await dispatchWorkflowForCron(CRON_ENRICH, env, fakeFetch as unknown as typeof fetch);
    await dispatchWorkflowForCron(CRON_FULL, env, fakeFetch as unknown as typeof fetch);
    await dispatchWorkflowForCron("1 2 3 4 5", env, fakeFetch as unknown as typeof fetch);

    expect(calls.map((c) => c.url)).toEqual([
      "https://api.github.com/repos/owner/repo/actions/workflows/fast-watch.yml/dispatches",
      "https://api.github.com/repos/owner/repo/actions/workflows/enrich.yml/dispatches",
      "https://api.github.com/repos/owner/repo/actions/workflows/refresh-data.yml/dispatches",
    ]);
    for (const c of calls) {
      const h = new Headers(c.init.headers);
      expect(h.get("Authorization")).toBe(`Bearer ${TEST_DISPATCH_VALUE}`);
      expect(h.get("X-GitHub-Api-Version")).toBe("2022-11-28");
      expect(h.get("User-Agent")).toBe("JobDedo-Worker");
      expect(c.init.body).toBe(JSON.stringify({ ref: "main" }));
    }

    const logSpy = vi.spyOn(console, "log").mockImplementation(() => {});
    const failFetch = vi.fn(async () => new Response("bad credentials", { status: 401 }));
    await expect(
      dispatchWorkflowForCron(CRON_FAST, env, failFetch as unknown as typeof fetch),
    ).resolves.toBeUndefined();
    expect(logSpy.mock.calls.flat().join(" ")).not.toContain(TEST_DISPATCH_VALUE);
  });

  it("handles scheduled entrypoint and keeps helper checks exact", async () => {
    const db = new FakeD1Database();
    const env = makeEnv(db, { GITHUB_DISPATCH_TOKEN: "" });
    const waitUntil = vi.fn();
    worker.scheduled!(
      { cron: CRON_FAST, scheduledTime: Date.now(), noRetry() {} } as ScheduledController,
      env,
      { waitUntil, passThroughOnException() {} } as unknown as ExecutionContext,
    );
    expect(waitUntil).toHaveBeenCalledTimes(1);
    await waitUntil.mock.calls[0][0];

    expect(constantTimeEqual("abc", "abc")).toBe(true);
    expect(constantTimeEqual("abc", "abd")).toBe(false);
    expect(constantTimeEqual("abc", "abcd")).toBe(false);
    expect(etagMatches(`W/${ETAG_1}`, ETAG_1)).toBe(true);
    expect(etagMatches(`${ETAG_2}, ${ETAG_1}`, ETAG_1)).toBe(true);
    expect(etagMatches("*", ETAG_1)).toBe(true);
    expect(etagMatches(ETAG_2, ETAG_1)).toBe(false);
  });

  it("never calls JSON.parse on request bodies in src/index.ts", () => {
    const src = readFileSync(resolve(process.cwd(), "src/index.ts"), "utf-8");
    expect(src).not.toContain("JSON.parse(");
  });
});
