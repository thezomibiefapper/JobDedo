export interface Env {
  DB: D1Database;
  INGEST_SECRET?: string;
  GITHUB_DISPATCH_TOKEN?: string;
  GITHUB_REPO?: string;
  GITHUB_REF?: string;
  FAST_WORKFLOW?: string;
  ENRICH_WORKFLOW?: string;
  FULL_WORKFLOW?: string;
}

export type SnapshotName = "live" | "curated" | "news" | "android-feed";

export const MAX_BODY_BYTES = 1_800_000;
export const MAX_METADATA_HEADER = 256;
const MIN_SECRET_LENGTH = 32;
const DISPATCH_TIMEOUT_MS = 10_000;

export const CRON_FAST = "*/5 * * * *";
export const CRON_ENRICH = "3,13,23,33,43,53 * * * *";
export const CRON_FULL = "7 * * * *";

const SNAPSHOT_NAMES = new Set<string>(["live", "curated", "news", "android-feed"]);
const SNAPSHOT_PATHS: Record<string, SnapshotName> = {
  "/v1/live": "live",
  "/live.json": "live",
  "/v1/curated": "curated",
  "/curated.json": "curated",
  "/v1/news": "news",
  "/news-feed.json": "news",
  "/v1/android-feed": "android-feed",
  "/android-feed.json": "android-feed",
};

const ETAG_RE = /^"[0-9a-f]{64}"$/;
const CONTENT_HASH_RE = /^[0-9a-f]{16,64}$/;
const ISO_Z_RE = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$/;
const REPO_RE = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;
const WORKFLOW_FILE_RE = /^[A-Za-z0-9_.-]+\.(yml|yaml)$/;

const encoder = new TextEncoder();

export function nowIsoZ(date: Date = new Date()): string {
  return date.toISOString().replace(/\.\d{3}Z$/, "Z");
}

function isValidIsoZ(value: string | null): value is string {
  if (!value || value.length > MAX_METADATA_HEADER || !ISO_Z_RE.test(value)) {
    return false;
  }
  const ms = Date.parse(value);
  if (Number.isNaN(ms)) return false;
  return nowIsoZ(new Date(ms)) === value;
}

function isSnapshotName(value: string | null): value is SnapshotName {
  return value !== null && SNAPSHOT_NAMES.has(value);
}

function commonHeaders(extra: Record<string, string> = {}): Headers {
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-cache",
    "X-Content-Type-Options": "nosniff",
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Expose-Headers":
      "ETag, X-JobDedo-Checked-At, X-JobDedo-Generated-At, X-JobDedo-Content-Hash",
    ...extra,
  });
  return headers;
}

function jsonResponse(
  data: unknown,
  status: number,
  extraHeaders: Record<string, string> = {},
): Response {
  const body = JSON.stringify(data);
  return new Response(body, {
    status,
    headers: commonHeaders(extraHeaders),
  });
}

/** Length-checked constant-time string comparison over UTF-8 bytes. */
export function constantTimeEqual(a: string, b: string): boolean {
  const bytesA = encoder.encode(a);
  const bytesB = encoder.encode(b);
  const maxLen = Math.max(bytesA.byteLength, bytesB.byteLength);
  let diff = bytesA.byteLength ^ bytesB.byteLength;
  for (let i = 0; i < maxLen; i++) {
    diff |= (bytesA[i] ?? 0) ^ (bytesB[i] ?? 0);
  }
  return diff === 0;
}

export function etagMatches(ifNoneMatch: string, currentEtag: string): boolean {
  const parts = ifNoneMatch.split(",");
  for (const rawPart of parts) {
    const token = rawPart.trim();
    if (!token) continue;
    if (token === "*") return true;
    const normalized = token.startsWith("W/") ? token.slice(2).trim() : token;
    if (normalized === currentEtag) return true;
  }
  return false;
}

async function writeAudit(
  db: D1Database,
  name: string,
  result: "ok_inserted" | "ok_updated" | "ok_unchanged" | "conflict" | "rejected",
  etag: string | null,
  baseEtag: string | null,
  bytes: number,
  createdAt: string,
): Promise<void> {
  try {
    await db
      .prepare(
        "INSERT INTO ingest_runs (name, result, etag, base_etag, bytes, created_at) VALUES (?, ?, ?, ?, ?, ?)",
      )
      .bind(name, result, etag, baseEtag, bytes, createdAt)
      .run();
  } catch (err) {
    console.log(
      JSON.stringify({
        event: "audit_write_failed",
        name,
        result,
        error: err instanceof Error ? err.message.slice(0, 120) : "unknown",
      }),
    );
  }
}

function logIngest(name: string, result: string, bytes: number): void {
  console.log(JSON.stringify({ event: "ingest", name, result, bytes }));
}

function isUniqueConstraintError(err: unknown): boolean {
  const message = err instanceof Error ? err.message : String(err);
  return /unique constraint|primary key|already exists/i.test(message);
}

interface SnapshotRow {
  body: string;
  etag: string;
  content_hash: string;
  generated_at: string;
  checked_at: string;
  size: number;
}

interface SnapshotMetaRow {
  name: string;
  etag: string;
  content_hash: string;
  generated_at: string;
  checked_at: string;
  size: number;
  updated_at: string;
}

async function handleGetSnapshot(
  request: Request,
  env: Env,
  name: SnapshotName,
): Promise<Response> {
  const isHead = request.method === "HEAD";
  const ifNoneMatch = request.headers.get("If-None-Match");

  if (ifNoneMatch !== null) {
    const meta = await env.DB.prepare(
      "SELECT etag, checked_at FROM snapshots WHERE name = ?",
    )
      .bind(name)
      .first<{ etag: string; checked_at: string }>();
    if (!meta) {
      return jsonResponse({ error: "not_found" }, 404);
    }
    if (etagMatches(ifNoneMatch, meta.etag)) {
      return new Response(null, {
        status: 304,
        headers: commonHeaders({
          ETag: meta.etag,
          "X-JobDedo-Checked-At": meta.checked_at,
        }),
      });
    }
  }

  const row = await env.DB.prepare(
    "SELECT body, etag, content_hash, generated_at, checked_at, size FROM snapshots WHERE name = ?",
  )
    .bind(name)
    .first<SnapshotRow>();
  if (!row) {
    return jsonResponse({ error: "not_found" }, 404);
  }

  const headers = commonHeaders({
    ETag: row.etag,
    "X-JobDedo-Content-Hash": row.content_hash,
    "X-JobDedo-Generated-At": row.generated_at,
    "X-JobDedo-Checked-At": row.checked_at,
    "Content-Length": String(row.size),
  });
  return new Response(isHead ? null : row.body, {
    status: 200,
    headers,
  });
}

async function handleManifest(env: Env): Promise<Response> {
  const res = await env.DB.prepare(
    "SELECT name, etag, content_hash, generated_at, checked_at, size, updated_at FROM snapshots ORDER BY name",
  ).all<SnapshotMetaRow>();
  const rows = res.results ?? [];
  const snapshots: Record<
    string,
    {
      name: string;
      etag: string;
      contentHash: string;
      generatedAt: string;
      checkedAt: string;
      updatedAt: string;
      size: number;
      url: string;
    }
  > = {};
  for (const row of rows) {
    snapshots[row.name] = {
      name: row.name,
      etag: row.etag,
      contentHash: row.content_hash,
      generatedAt: row.generated_at,
      checkedAt: row.checked_at,
      updatedAt: row.updated_at,
      size: row.size,
      url: `/v1/${row.name}`,
    };
  }
  return jsonResponse({ generatedAt: nowIsoZ(), snapshots }, 200);
}

async function handleHealth(env: Env): Promise<Response> {
  try {
    await env.DB.prepare("SELECT 1 AS ok").first<{ ok: number }>();
    return jsonResponse({ ok: true, service: "jobdedo-data", time: nowIsoZ() }, 200);
  } catch {
    return jsonResponse({ ok: false, error: "storage_unavailable" }, 503);
  }
}

async function conflictResponse(
  env: Env,
  name: SnapshotName,
  etag: string | null,
  baseEtag: string | null,
  bytes: number,
  now: string,
): Promise<Response> {
  const current = await env.DB.prepare(
    "SELECT etag, checked_at FROM snapshots WHERE name = ?",
  )
    .bind(name)
    .first<{ etag: string; checked_at: string }>();
  await writeAudit(env.DB, name, "conflict", etag, baseEtag, bytes, now);
  logIngest(name, "conflict", bytes);
  const extra: Record<string, string> = {};
  if (current) {
    extra.ETag = current.etag;
    extra["X-JobDedo-Checked-At"] = current.checked_at;
  }
  return jsonResponse(
    {
      error: "etag_mismatch",
      currentEtag: current?.etag ?? null,
      checkedAt: current?.checked_at ?? null,
    },
    409,
    extra,
  );
}

async function handleIngest(request: Request, env: Env, url: URL): Promise<Response> {
  if (request.method !== "POST") {
    return jsonResponse({ error: "method_not_allowed" }, 405, { Allow: "POST" });
  }

  const name = url.searchParams.get("name");
  if (!isSnapshotName(name)) {
    return jsonResponse({ error: "invalid_name" }, 400);
  }

  const configuredSecret = env.INGEST_SECRET;
  if (!configuredSecret || configuredSecret.length < MIN_SECRET_LENGTH) {
    return jsonResponse({ error: "server_misconfigured" }, 503);
  }

  const authHeader = request.headers.get("Authorization") ?? "";
  const expectedAuth = `Bearer ${configuredSecret}`;
  if (!constantTimeEqual(authHeader, expectedAuth)) {
    return jsonResponse({ error: "unauthorized" }, 401, {
      "WWW-Authenticate": "Bearer",
    });
  }

  const now = nowIsoZ();
  const rawBaseEtag = url.searchParams.get("baseEtag");
  const baseEtag = rawBaseEtag === null || rawBaseEtag === "" ? null : rawBaseEtag;
  const contentType = (request.headers.get("Content-Type") ?? "").toLowerCase();
  if (!contentType.startsWith("application/json")) {
    await writeAudit(env.DB, name, "rejected", null, baseEtag, 0, now);
    logIngest(name, "rejected", 0);
    return jsonResponse({ error: "unsupported_media_type" }, 415);
  }

  const etag = request.headers.get("X-JobDedo-Etag");
  const contentHash = request.headers.get("X-JobDedo-Content-Hash");
  const generatedAt = request.headers.get("X-JobDedo-Generated-At");

  if (
    !etag ||
    etag.length > MAX_METADATA_HEADER ||
    !ETAG_RE.test(etag) ||
    !contentHash ||
    contentHash.length > MAX_METADATA_HEADER ||
    !CONTENT_HASH_RE.test(contentHash) ||
    !isValidIsoZ(generatedAt)
  ) {
    await writeAudit(env.DB, name, "rejected", etag, baseEtag, 0, now);
    logIngest(name, "rejected", 0);
    return jsonResponse({ error: "invalid_metadata_headers" }, 400);
  }

  if (baseEtag !== null && (baseEtag.length > MAX_METADATA_HEADER || !ETAG_RE.test(baseEtag))) {
    await writeAudit(env.DB, name, "rejected", etag, baseEtag, 0, now);
    logIngest(name, "rejected", 0);
    return jsonResponse({ error: "invalid_base_etag" }, 400);
  }

  const declaredLenHeader = request.headers.get("Content-Length");
  if (declaredLenHeader !== null) {
    const declaredLen = Number(declaredLenHeader);
    if (Number.isFinite(declaredLen) && declaredLen > MAX_BODY_BYTES) {
      await writeAudit(env.DB, name, "rejected", etag, baseEtag, declaredLen, now);
      logIngest(name, "rejected", declaredLen);
      return jsonResponse({ error: "payload_too_large" }, 413);
    }
  }

  const body = await request.text();
  const byteLength = encoder.encode(body).byteLength;
  if (byteLength > MAX_BODY_BYTES) {
    await writeAudit(env.DB, name, "rejected", etag, baseEtag, byteLength, now);
    logIngest(name, "rejected", byteLength);
    return jsonResponse({ error: "payload_too_large" }, 413);
  }

  const trimmed = body.trim();
  if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
    await writeAudit(env.DB, name, "rejected", etag, baseEtag, byteLength, now);
    logIngest(name, "rejected", byteLength);
    return jsonResponse({ error: "body_must_be_json_object" }, 400);
  }

  try {
    let result: "ok_inserted" | "ok_updated" | "ok_unchanged";
    let unchanged = false;
    let responseGeneratedAt = generatedAt;
    let responseContentHash = contentHash;
    let responseSize = byteLength;

    if (baseEtag === null) {
      const existing = await env.DB.prepare(
        "SELECT etag, content_hash, generated_at, size FROM snapshots WHERE name = ?",
      )
        .bind(name)
        .first<{ etag: string; content_hash: string; generated_at: string; size: number }>();

      if (!existing) {
        try {
          await env.DB.prepare(
            "INSERT INTO snapshots (name, body, etag, content_hash, generated_at, checked_at, updated_at, size) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
          )
            .bind(name, body, etag, contentHash, generatedAt, now, now, byteLength)
            .run();
          result = "ok_inserted";
        } catch (err) {
          if (isUniqueConstraintError(err)) {
            return await conflictResponse(env, name, etag, null, byteLength, now);
          }
          throw err;
        }
      } else if (existing.etag === etag) {
        await env.DB.prepare(
          "UPDATE snapshots SET checked_at = ?, updated_at = ? WHERE name = ?",
        )
          .bind(now, now, name)
          .run();
        result = "ok_unchanged";
        unchanged = true;
        responseGeneratedAt = existing.generated_at;
        responseContentHash = existing.content_hash;
        responseSize = existing.size;
      } else {
        await env.DB.prepare(
          "UPDATE snapshots SET body = ?, etag = ?, content_hash = ?, generated_at = ?, checked_at = ?, updated_at = ?, size = ? WHERE name = ?",
        )
          .bind(body, etag, contentHash, generatedAt, now, now, byteLength, name)
          .run();
        result = "ok_updated";
      }
    } else if (etag === baseEtag) {
      const updateRes = await env.DB.prepare(
        "UPDATE snapshots SET checked_at = ?, updated_at = ? WHERE name = ? AND etag = ?",
      )
        .bind(now, now, name, baseEtag)
        .run();
      if ((updateRes.meta?.changes ?? 0) !== 1) {
        return await conflictResponse(env, name, etag, baseEtag, byteLength, now);
      }
      result = "ok_unchanged";
      unchanged = true;
      const kept = await env.DB.prepare(
        "SELECT content_hash, generated_at, size FROM snapshots WHERE name = ?",
      )
        .bind(name)
        .first<{ content_hash: string; generated_at: string; size: number }>();
      if (kept) {
        responseGeneratedAt = kept.generated_at;
        responseContentHash = kept.content_hash;
        responseSize = kept.size;
      }
    } else {
      const updateRes = await env.DB.prepare(
        "UPDATE snapshots SET body = ?, etag = ?, content_hash = ?, generated_at = ?, checked_at = ?, updated_at = ?, size = ? WHERE name = ? AND etag = ?",
      )
        .bind(body, etag, contentHash, generatedAt, now, now, byteLength, name, baseEtag)
        .run();
      if ((updateRes.meta?.changes ?? 0) !== 1) {
        return await conflictResponse(env, name, etag, baseEtag, byteLength, now);
      }
      result = "ok_updated";
    }

    await writeAudit(env.DB, name, result, etag, baseEtag, byteLength, now);
    logIngest(name, result, byteLength);
    return jsonResponse(
      {
        ok: true,
        name,
        etag,
        contentHash: responseContentHash,
        generatedAt: responseGeneratedAt,
        checkedAt: now,
        unchanged,
        size: responseSize,
      },
      200,
      {
        ETag: etag,
        "X-JobDedo-Checked-At": now,
        "X-JobDedo-Generated-At": responseGeneratedAt,
        "X-JobDedo-Content-Hash": responseContentHash,
      },
    );
  } catch {
    logIngest(name, "storage_error", byteLength);
    return jsonResponse({ error: "storage_error" }, 500);
  }
}

export function resolveWorkflowForCron(cron: string, env: Env): string | null {
  switch (cron) {
    case CRON_FAST:
      return env.FAST_WORKFLOW ?? null;
    case CRON_ENRICH:
      return env.ENRICH_WORKFLOW ?? null;
    case CRON_FULL:
      return env.FULL_WORKFLOW ?? null;
    default:
      return null;
  }
}

export async function dispatchWorkflowForCron(
  cron: string,
  env: Env,
  fetchImpl: typeof fetch = fetch,
): Promise<void> {
  const workflowFile = resolveWorkflowForCron(cron, env);
  if (!workflowFile) {
    console.log(JSON.stringify({ event: "cron_ignored", cron }));
    return;
  }

  const repo = env.GITHUB_REPO ?? "";
  const ref = env.GITHUB_REF ?? "";
  const token = env.GITHUB_DISPATCH_TOKEN ?? "";
  if (
    !REPO_RE.test(repo) ||
    !ref ||
    !WORKFLOW_FILE_RE.test(workflowFile) ||
    !token
  ) {
    console.log(
      JSON.stringify({
        event: "cron_misconfigured",
        cron,
        workflow: workflowFile,
      }),
    );
    return;
  }

  const started = Date.now();
  const endpoint = `https://api.github.com/repos/${repo}/actions/workflows/${workflowFile}/dispatches`;
  try {
    const res = await fetchImpl(endpoint, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "JobDedo-Worker",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ ref }),
      signal: AbortSignal.timeout(DISPATCH_TIMEOUT_MS),
    });
    const durationMs = Date.now() - started;
    if (res.ok) {
      console.log(
        JSON.stringify({
          event: "cron_dispatched",
          cron,
          workflow: workflowFile,
          status: res.status,
          durationMs,
        }),
      );
    } else {
      let detail = "";
      try {
        detail = (await res.text()).slice(0, 200);
      } catch {
        detail = "";
      }
      console.log(
        JSON.stringify({
          event: "cron_dispatch_failed",
          cron,
          workflow: workflowFile,
          status: res.status,
          durationMs,
          detail,
        }),
      );
    }
  } catch (err) {
    const durationMs = Date.now() - started;
    console.log(
      JSON.stringify({
        event: "cron_dispatch_error",
        cron,
        workflow: workflowFile,
        durationMs,
        error: err instanceof Error ? err.message.slice(0, 160) : "unknown",
      }),
    );
  }
}

export async function handleFetch(request: Request, env: Env): Promise<Response> {
  const url = new URL(request.url);
  const path = url.pathname;

  if (path === "/v1/ingest" || path === "/ingest") {
    return handleIngest(request, env, url);
  }

  if (request.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "Cache-Control": "no-cache",
        "X-Content-Type-Options": "nosniff",
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Methods": "GET, OPTIONS",
        "Access-Control-Allow-Headers": "If-None-Match",
        "Access-Control-Max-Age": "86400",
        "Access-Control-Expose-Headers":
          "ETag, X-JobDedo-Checked-At, X-JobDedo-Generated-At, X-JobDedo-Content-Hash",
      },
    });
  }

  if (request.method !== "GET" && request.method !== "HEAD") {
    return jsonResponse({ error: "method_not_allowed" }, 405, {
      Allow: "GET, HEAD, OPTIONS",
    });
  }

  if (path === "/health") {
    const res = await handleHealth(env);
    return request.method === "HEAD"
      ? new Response(null, { status: res.status, headers: res.headers })
      : res;
  }

  if (path === "/v1/manifest") {
    const res = await handleManifest(env);
    return request.method === "HEAD"
      ? new Response(null, { status: res.status, headers: res.headers })
      : res;
  }

  const snapshotName = SNAPSHOT_PATHS[path];
  if (snapshotName) {
    return handleGetSnapshot(request, env, snapshotName);
  }

  return jsonResponse({ error: "not_found" }, 404);
}

const worker: ExportedHandler<Env> = {
  fetch(request: Request, env: Env): Promise<Response> {
    return handleFetch(request, env);
  },
  scheduled(controller: ScheduledController, env: Env, ctx: ExecutionContext): void {
    ctx.waitUntil(dispatchWorkflowForCron(controller.cron, env));
  },
};

export default worker;
