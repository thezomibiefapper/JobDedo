# JobDedo Zero-Cost Live Delivery — Implementation Guide

**Status:** implementation specification, not implemented yet. This guide is for an implementation agent. It assumes the repository is at or near commit `64b612a` (hourly GitHub Actions pipeline, `data`-branch fallback, static website polling GitHub Pages, Android `JobScheduler` hourly sync).

**Primary target: Android.** The Android app is the main product and is intended for Google Play release. The website is kept in sync from the same snapshots, but every design choice below must be evaluated first against the Android foreground/background experience and Play policy.

**Non-negotiable constraint:** **$0/month, no credit card**, running only on **Cloudflare Free + GitHub Free** (plus the existing static website host on its free tier, e.g. Cloudflare Pages Free or GitHub Pages). Do not introduce Oracle, VPS, Firebase/FCM, Cloudflare Queues, R2, Workers Paid, paid APIs, paid D1, or any service that requires a card. Do not use `extras/cloudflare-backend.patch` as-is: it is an old, reviewed-and-rejected patch (6-hour scraping loop, expired PAT assumptions, duplicate scraper, placeholder D1 id). Build from this document instead.

## 0. Contract, limits and honest promises

### 0.1 Placeholders used throughout

The implementation agent must not invent real account values. Use these placeholders in code/docs and have the operator fill them during rollout:

| Placeholder | Meaning | Where it goes |
|---|---|---|
| `<WORKER_SUBDOMAIN>` / `<WORKER_BASE_URL>` | `https://jobdedo-data.<subdomain>.workers.dev` (or custom domain) | Wrangler output, GitHub variable `JOBDEDO_WORKER_URL`, website build env, Android build env |
| `<D1_DATABASE_ID>` | Cloudflare D1 database id | `cloudflare-worker/wrangler.jsonc` |
| `<GITHUB_OWNER>/<GITHUB_REPO>` | Public GitHub repository containing workflows | `wrangler.jsonc` vars |
| `<INGEST_SECRET>` | 32+ random bytes; hex/base64url | Worker secret `INGEST_SECRET`, GitHub secret `JOBDEDO_INGEST_SECRET` |
| `<GITHUB_DISPATCH_TOKEN>` | Fine-grained GitHub PAT, Actions read/write, scoped to this repo, expiry <= 90 days | Worker secret `GITHUB_DISPATCH_TOKEN` |
| `<FALLBACK_FEED_URL>` | GitHub Pages URL for `android-feed.json`, e.g. `https://<owner>.github.io/<repo>/android-feed.json` | Android Gradle property/build config |
| `<WEBSITE_LIVE_URL>` | `<WORKER_BASE_URL>/v1/live` | Website build env `VITE_LIVE_DATA_URL` |
| `<WEBSITE_CURATED_URL>` | `<WORKER_BASE_URL>/v1/curated` | Website build env `VITE_CURATED_DATA_URL` |
| `<ANDROID_FEED_URL>` | `<WORKER_BASE_URL>/v1/android-feed` | Android Gradle property `JOBDEDO_FEED_URL` |

No real token, database id, keystore, or account-specific hostname may be committed.

### 0.2 What "within one hour" means — and what it does not mean

- **Reachable official source:** an entry in `website/src/data/sources.json` that is `enabled=true`, `tier=1`, and currently returns readable content to the GitHub runner. It does **not** mean all 72 registry rows or all 46 enabled tier-1 rows. At the audit date (2026-12-18) only 19 of 46 enabled tier-1 sources were `ok` and only about 13 were actually yielding notices; 27 were failing and 18 were paused. See Appendix A. The architecture improves delivery latency; it does not make blocked or broken official sites reachable.
- **Website:** a notice that appears on a healthy source's listing should be discovered by the fast lane on its next due check (normally <= 15 min after the source changes, plus the 5-minute Worker trigger and GitHub Actions start-up), stored in D1, and visible to an open website tab within about one more minute (visible-tab live poll). Typical total: a few minutes; worst normal case well under an hour. Fallback (Worker down or over quota) degrades to the static GitHub Pages snapshots, refreshed by the full pipeline's GitHub schedule every 3 hours (so backup data can be up to about 3 hours old plus run time). The fallback never claims to be fresh on the Worker's schedule.
- **Android background:** WorkManager's minimum periodic interval is **15 minutes**, and Android may defer execution because of Doze, App Standby buckets, battery savers, or OEM task killers. **Normal expectation: 15–40 minutes after the Worker snapshot changes; not a hard real-time guarantee.** No FCM and no always-running foreground service are used.
- **Android foreground:** opening the app, returning to it, or pressing refresh triggers an immediate remote-feed sync. There is no 15-minute wait in the foreground.
- **Curated/calendar view:** notice document enrichment and curated rebuilding run in the enrichment lane (roughly every 10 minutes) and the full pipeline (hourly). A notice with unreadable PDF/dates will appear in Live without dates and honestly has no curated deadline; never guess dates.
- **Old Android installs:** existing installed versions keep their old behaviour (raw `news_feed.json` hourly from `main`, hour-plus JobScheduler, on-device scraping). New latency requires a Play Store update. The web fallback and data branch stay live during rollout.

### 0.3 Free-tier budget and hard ceilings

Verify current Cloudflare docs at rollout time; treat these as design limits and do not design past them.

| Service | Free-plan ceiling | How this design stays inside it |
|---|---|---|
| Cloudflare Workers | 100,000 requests/day; 10 ms CPU/invocation; 128 MB memory; 50 subrequests/invocation; free `workers.dev` URL | Worker reads one D1 row and returns prebuilt text. It never parses, hashes, or transforms snapshot JSON. No per-request GitHub dispatch. |
| Cloudflare Cron Triggers | 5 triggers per account; changes can take up to 15 min to propagate; times UTC | 3 triggers: fast `*/5 * * * *`, enrich `3,13,23,33,43,53 * * * *`, full `7 * * * *`. |
| Cloudflare D1 | 5 GB storage, 5M rows read/day, 100k rows written/day, 500 MB per database, 50 queries/invocation, ~2 MB max row | Four small snapshot rows (hundreds of KB total) plus tiny audit rows. Row-size cap set to 1.8 MB. No hot indexes. |
| GitHub Actions (public repo) | Free standard runners; schedules can be delayed, minimum 5 min | Computes/validates snapshots, commits fallback; Worker cron is primary trigger, GitHub `schedule` is backup. |
| GitHub Pages / existing static host | Free static serving | Keeps fallback `live.json`/`curated.json`/`android-feed.json`; no build-per-request. |

**Worker request budget examples** (all count against 100k/day, including 304s):
- Website live poll: visible tab every 60 s, hidden at most every 5 min. One always-visible tab ~= 1,440 requests/day. Curated poll is 5 min visible / 15 min hidden (~288/day). A typical 10-minute session is ~10–12 requests. 100k/day supports roughly 7,000–8,000 such visits/day, or only ~55–60 tabs open 24/7. Cloudflare will reject requests after the cap; the clients then fall back to GitHub Pages (refresh by the full lane; up to ~3 h old when Worker cron is unavailable) and keep cached data.
- Android: one conditional GET per remote sync; every 15 min = 96 requests/day/device plus foreground syncs. 100k/day supports about 1,000 always-syncing devices. This is the first quota to watch when the Play Store release grows. Do not add extra polling, health calls, or analytics against the Worker. If the cap is hit, Android falls back to `<FALLBACK_FEED_URL>` and retains its local Room data; fallback data is refreshed by the full lane's GitHub schedule (up to ~3 hours old when Worker cron/PAT is also unavailable), and publishing to the Worker also resumes only after the quota resets.
- If the free Worker quota is consistently exceeded, the only zero-cost mitigations are lower client poll/sync frequency, better use of ETag/304, or static GitHub Pages fallback. There is no paid overage allowed under this project constraint.

**Other hard truths:**
- GitHub `workflow_dispatch` requires a valid fine-grained PAT in the Worker. PATs expire (set <= 90 days). When expired, Worker-triggered fast/enrich/full runs stop; GitHub `schedule` fallbacks continue (fast 15 min fallback, full 3 h fallback). Set a calendar reminder and rotate the token; add a watchdog (section 6).
- Do not bypass `robots.txt`, WAFs, CAPTCHAs, or access controls to reach blocked sources. Cloudflare/GitHub cannot legally guarantee delivery from a site that blocks automated access. Source remediation is a separate, manual workstream (Appendix A).
- `checkedAt` means "a pipeline lane last successfully validated and published this snapshot"; it does **not** mean every source is healthy. Per-source health remains in the snapshot and on the Sources page.

## 1. Target architecture

### 1.1 Components and responsibilities

```
Official sources (reachable tier-1 listings/pages)
        │ conditional GETs (ETag/Last-Modified, robots-respecting)
        ▼
GitHub Actions (compute only)
  ├─ fast-watch.yml   every ~5 min via Worker cron (+15 min GH fallback)
  │    conditional listing scans → merge new links into latest live → publish live + android-feed
  ├─ enrich.yml       every ~10 min via Worker cron (+30 min GH fallback)
  │    read pending notice PDFs → merge docDates/docInfo → rebuild curated + android-feed
  └─ refresh-data.yml hourly via Worker cron (+3 h GH fallback)
       full scan + news verify + enrichment + curation → publish all snapshots
        │ authenticated POST /v1/ingest (raw prebuilt JSON + semantic ETag + baseEtag)
        ▼
Cloudflare Worker Free (edge, stateless)
  ├─ GET /v1/live /v1/curated /v1/news /v1/android-feed /v1/manifest /health
  ├─ If-None-Match → 304 + fresh checkedAt without body
  ├─ POST /v1/ingest?name=...&baseEtag=... → D1 conditional write (optimistic lock)
  └─ cron scheduled handler → GitHub workflow_dispatch (fine-grained PAT)
        │
        ▼
Cloudflare D1 Free: snapshots(body text, etag, content_hash, generated_at, checked_at, size) + ingest_runs audit

Consumers:
  Website (Cloudflare Pages/static): GET /v1/live + /v1/curated; ETag/304; 60 s live poll when visible;
          falls back to GitHub Pages if Worker fails. Freshness from X-JobDedo-Checked-At.
  Android (Play Store build): WorkManager 15 min remote-only sync + immediate foreground sync;
          GET /v1/android-feed with persisted ETag/If-None-Match; falls back to GitHub Pages android-feed.json.
          No FCM, no WebSocket, no on-device scraping in the periodic path.

Fallback path (kept working):
  hourly full job → data branch (GitHub Pages live.json / curated.json / android-feed.json / ...)
                 → main branch snapshot assets/fallbacks for old app versions and bundled offline seed.
```

### 1.2 Source of truth and lanes

- **Primary source of truth while healthy:** D1 snapshots served by the Worker. The `data` branch and `main` snapshot remain the offline/fallback copies and are written by the full pipeline.
- **Lanes:**
  1. **Fast lane** (`fast-watch.yml`): scans due healthy tier-1 listing pages using the existing `scanner.scan_source` (conditional GET + parser + dedupe IDs). It never verifies news, never reads documents, never curates. It publishes `live` and `android-feed` (including heartbeat when unchanged).
  2. **Enrichment lane** (`enrich.yml`): starts from the latest `live` and `curated`, runs `pipeline.enrich.enrich_notices` on pending documents, rebuilds `curated` and `android-feed`, and publishes `live`, `curated`, `android-feed`. It does not scan sources or news.
  3. **Full lane** (`refresh-data.yml`): existing `refresh_data.py run` (due source scan, news verification, doc enrichment, curate), then publishes `live`, `curated`, `news`, `android-feed`, then updates the `data` branch and `main` fallback snapshot. It is the repair lane for everything.
- **Fallback schedules (GitHub `schedule`)** ensure the system still moves if Worker cron/PAT fails. Worker cron is primary because GitHub schedules are frequently delayed.
- **Concurrency:** lanes may overlap; do not rely on GitHub concurrency groups alone to prevent lost writes. Every publish uses `baseEtag` optimistic locking (section 1.4). Within a lane use `cancel-in-progress: false` and a lane-specific group.

### 1.3 Snapshot endpoint and file contract

| Logical name | File in `_data` | Primary GET | Legacy alias | Content |
|---|---|---|---|---|
| `live` | `live.json` | `/v1/live` | `/live.json` | Existing pipeline live snapshot (notices, sources, news, stats) plus fast/enrich updates |
| `curated` | `curated.json` | `/v1/curated` | `/curated.json` | Existing curated layer (board, notices, families-derived UI data, etc.) |
| `news` | `news-feed.json` | `/v1/news` | `/news-feed.json` | Existing verified news feed |
| `android-feed` | `android-feed.json` | `/v1/android-feed` | `/android-feed.json` | New combined feed for Android (official live notices + verified news), section 3.3 |

`GET /v1/manifest` returns metadata for all four: `name`, `etag`, `contentHash`, `generatedAt`, `checkedAt`, `size`, `url`. `/health` returns `{ok:true, service:"jobdedo-data", time:"..."}` after a trivial D1 check.

### 1.4 ETag, checkedAt and optimistic concurrency (critical)

**Semantic ETag.** The payload's `generatedAt`/scan timestamps change every run. Using the whole body as the ETag would force ~150–250 KB downloads on every poll/sync. Instead Python computes a strong ETag from a *semantic view* of the snapshot after removing only the volatile fields listed below: `semantic_etag(name, doc) = '"' + sha256(canonical_json(semantic_view(name, doc))) + '"'`. The Worker stores and returns this ETag; it does not compute or validate JSON semantics.

Explicit volatile fields removed before hashing (do **not** just strip every key ending in `At`; test that meaningful changes alter the ETag):

| Snapshot | Fields excluded from semantic ETag |
|---|---|
| `live` | top-level `generatedAt`, `lastChangeAt`, `checkedAt`; `notices[].lastSeenAt`; `sources[].lastAttemptAt`, `sources[].lastSuccessAt`, `sources[].lastChangeAt`; `news.lastCheckedIst`; `news.items[].checkedAt`, `news.items[].firstSeenAt`, `news.items[].lastVerifiedAt` |
| `curated` | top-level `generatedAt`, `lastChangeAt`, `checkedAt`; `notices[*].last_verified_at`, `notices[*].docCheckedAt`; `notices[*].history[*].changedAt`; `notices[*].revisions[*].changed_at`; nested source `seen_at` fields |
| `news` | top-level `generatedAt`, `lastChangeAt`, `lastCheckedIst`; `items[].checkedAt`, `items[].firstSeenAt`, `items[].lastVerifiedAt` |
| `android-feed` | top-level `generatedAt`, `lastChangeAt`; `items[].checkedAt`, `items[].firstSeenAt`, `items[].lastVerifiedAt` |

Everything else is semantic: notice add/remove/title/URL/kind/docDates/docInfo, news verification status/items, source status/itemsSeen, curated dates/board/events, android-feed items. Tests must prove that adding `docDates`, changing a news item's `verificationStatus`, or a source changing `ok→failing` changes the ETag, while only changing `generatedAt`/`lastSeenAt`/`checkedAt` does not.

**checkedAt.** Updated by the Worker to its own current UTC time on every authenticated, validated ingest that either creates/changes a snapshot or successfully heartbeats an unchanged ETag. It is served in `X-JobDedo-Checked-At` on both 200 and 304 responses and stored in D1. It is never derived from client clocks. Clients use it for freshness; the body's old `generatedAt` may remain old when nothing semantic changed.

**Ingest contract (exact):**
- `POST /v1/ingest?name=live` (or `curated|news|android-feed`), raw JSON body (no multipart, no JSON wrapper).
- Required headers: `Authorization: Bearer <INGEST_SECRET>`, `Content-Type: application/json`, `X-JobDedo-Etag: "<64 hex>"`, `X-JobDedo-Content-Hash: <16–64 hex>`, `X-JobDedo-Generated-At: YYYY-MM-DDTHH:MM:SSZ`.
- Optional query `baseEtag=<URL-encoded quoted ETag>`. Omit only for bootstrap when the snapshot does not exist yet.
- Body size <= 1,800,000 bytes; must start with `{` and end with `}` after trimming (Worker does not parse it). Invalid -> 400/413/415.
- If no `baseEtag`: insert if missing; if existing, replace when ETag differs or heartbeat when same.
- If `baseEtag` is supplied: perform an atomic conditional `UPDATE ... WHERE name=? AND etag=?` (body update if ETag differs, or `checked_at`/`updated_at` heartbeat if ETag is the same as the submitted one). If `meta.changes === 0`, return **409** with `ETag` (current, if any) and `X-JobDedo-Checked-At`, JSON `{error:"etag_mismatch", currentEtag, checkedAt}`. A stale base is always 409 even if the submitted ETag happens to equal current.
- Response 200 JSON `{ok:true, name, etag, contentHash, generatedAt, checkedAt, unchanged, size}`. On unchanged ETag the Worker updates `checked_at`/`updated_at` and **keeps the old body and generated_at** (saves bandwidth, preserves last semantic change time).
- Every authenticated attempt writes one `ingest_runs` audit row; unauthenticated probes do not write.

**Why optimistic locking matters.** A fast run can add a notice to `live` while the hourly full run is scanning sources for 5–10 minutes, and enrichment can update dates concurrently. Without locking, the slower full run would overwrite the fast notice. With `baseEtag` the slower run gets 409; its publisher must fetch the latest snapshot, union/merge its changes without dropping the other lane's notices, recompute derived outputs, and retry (max 3–4 attempts with short backoff). Detailed merge rules are in section 3.5.

## 2. Cloudflare Worker + D1 (primary read/write edge)

### 2.1 Files to create

```
cloudflare-worker/
  package.json                 # wrangler + vitest + typescript, lockfile committed
  tsconfig.json
  wrangler.jsonc
  migrations/0001_init.sql
  src/index.ts
  test/worker.test.ts
```

Keep this project independent from `website/` and `scripts/`; no Cloudflare Queues/R2/KV/Pages Functions.

### 2.2 `wrangler.jsonc` (fill placeholders at deployment, never commit real ids/tokens)

```jsonc
{
  "name": "jobdedo-data",
  "main": "src/index.ts",
  "compatibility_date": "2026-12-01",
  "d1_databases": [
    {
      "binding": "DB",
      "database_name": "jobdedo-data",
      "database_id": "<D1_DATABASE_ID>",
      "migrations_dir": "migrations"
    }
  ],
  "triggers": {
    // UTC. 3 triggers total (free plan allows 5 per account).
    "crons": [
      "*/5 * * * *",                 // fast lane
      "3,13,23,33,43,53 * * * *",    // enrichment lane
      "7 * * * *"                    // full lane
    ]
  },
  "vars": {
    "GITHUB_REPO": "<GITHUB_OWNER>/<GITHUB_REPO>",
    "GITHUB_REF": "main",
    "FAST_WORKFLOW": "fast-watch.yml",
    "ENRICH_WORKFLOW": "enrich.yml",
    "FULL_WORKFLOW": "refresh-data.yml"
  }
}
```

Secrets (never in `vars` or the repo): `INGEST_SECRET`, `GITHUB_DISPATCH_TOKEN`. Set via `wrangler secret put`.

### 2.3 Migration `migrations/0001_init.sql`

No extra indexes: both lookups use the primary key, and avoiding indexes saves write CPU/storage. Do not add a `watch_sources` table in v1: fast-watch derives per-source validators and attempt state from the `live` snapshot's `sources[]` rows, so a second source-state table would duplicate and drift. Add it later only if an independently stored lease is proven necessary.

```sql
CREATE TABLE IF NOT EXISTS snapshots (
  name TEXT PRIMARY KEY CHECK (name IN ('live', 'curated', 'news', 'android-feed')),
  body TEXT NOT NULL,
  etag TEXT NOT NULL,
  content_hash TEXT NOT NULL,
  generated_at TEXT NOT NULL,
  checked_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  size INTEGER NOT NULL CHECK (size >= 0 AND size <= 1800000)
);

CREATE TABLE IF NOT EXISTS ingest_runs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  result TEXT NOT NULL,          -- ok_inserted | ok_updated | ok_unchanged | conflict | rejected
  etag TEXT,
  base_etag TEXT,
  bytes INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL
);
```

### 2.4 `src/index.ts` — exact HTTP/cron behaviour

Implement with the Workers module format (`export default { fetch, scheduled }`) and TypeScript `Env` typing. Keep all snapshot work as strings; **never `JSON.parse` or `JSON.stringify` a snapshot body in the Worker**, and never hash a snapshot body in the Worker. Everything in `fetch` must fit comfortably in 10 ms CPU.

**Constants/validation**
- `MAX_BODY_BYTES = 1_800_000`; `MAX_METADATA_HEADER = 256`; names = `live|curated|news|android-feed`; paths map:
  - `/v1/live` and `/live.json` -> `live`
  - `/v1/curated` and `/curated.json` -> `curated`
  - `/v1/news` and `/news-feed.json` -> `news`
  - `/v1/android-feed` and `/android-feed.json` -> `android-feed`
  - `/v1/ingest` and `/ingest` -> ingest handler
  - `/v1/manifest`, `/health` -> dedicated handlers
- Timestamps: generate `nowIsoZ()` with `new Date().toISOString().replace(/\.\d{3}Z$/, "Z")` so it matches the project's `YYYY-MM-DDTHH:MM:SSZ` regexes. Validate incoming header timestamps with the same strict regex and real `Date.parse`.
- ETag regex: `^"[0-9a-f]{64}"$`; content-hash regex `^[0-9a-f]{16,64}$`.

**Common response headers (all GET/HEAD/OPTIONS; and error responses where useful)**
```
Content-Type: application/json; charset=utf-8
Cache-Control: no-cache
X-Content-Type-Options: nosniff
Access-Control-Allow-Origin: *
Access-Control-Expose-Headers: ETag, X-JobDedo-Checked-At, X-JobDedo-Generated-At, X-JobDedo-Content-Hash
```
`OPTIONS` returns 204 with `Access-Control-Allow-Methods: GET, OPTIONS`, `Access-Control-Allow-Headers: If-None-Match`, `Access-Control-Max-Age: 86400`. Do not enable browser CORS for ingest beyond what's needed; ingest is server-to-server. Set `Content-Length` on 200 responses when convenient; 304 has no body.

**GET snapshot handler**
1. If `If-None-Match` is present:
   - `SELECT etag, checked_at FROM snapshots WHERE name = ?`.
   - If no row -> 404 `{error:"not_found"}`.
   - Match header against current ETag: split by commas, trim; `*` matches; strip leading `W/` for comparison; exact strong match otherwise. If matched -> **304** with `ETag: <etag>`, `X-JobDedo-Checked-At: <checked_at>`, common headers, empty body.
2. `SELECT body, etag, content_hash, generated_at, checked_at, size FROM snapshots WHERE name = ?`; 404 if missing.
3. 200 with raw `body`; headers `ETag`, `X-JobDedo-Content-Hash`, `X-JobDedo-Generated-At`, `X-JobDedo-Checked-At`, common headers. Never wrap or transform the body.

**GET `/v1/manifest`**
- `SELECT name, etag, content_hash, generated_at, checked_at, size, updated_at FROM snapshots ORDER BY name`; build small JSON metadata. URLs map to the canonical `/v1/<name>` path (for `news`, still `/v1/news`). Do not select bodies. Return 200 with `generatedAt: nowIsoZ()` and the entries; no ETag requirement on manifest.

**GET `/health`**
- Run `SELECT 1` against D1 to verify the binding; 200 `{ok:true, service:"jobdedo-data", time:nowIsoZ()}` or 503 with generic error. No snapshot data or secrets.

**POST ingest handler** (route `/v1/ingest` or `/ingest`)
1. Parse `name` from query; reject unknown/missing with 400.
2. Check `Authorization` header equals `Bearer ${env.INGEST_SECRET}` using a length-checked constant-time comparison. If `env.INGEST_SECRET` is missing/too short, return 503 `{error:"server_misconfigured"}`. Missing/wrong auth -> 401 with `WWW-Authenticate: Bearer` and generic `{error:"unauthorized"}`. Do not log secrets.
3. Validate headers: `Content-Type` starts with `application/json`; `X-JobDedo-Etag`, `X-JobDedo-Content-Hash`, `X-JobDedo-Generated-At` exist and match regexes. Optional `baseEtag` query value must be empty/absent or match the ETag regex after URL decoding.
4. Reject declared `Content-Length > MAX_BODY_BYTES` with 413. Read body text once; measure UTF-8 byte length (e.g. `new TextEncoder().encode(body).byteLength`); > cap -> 413. Trim and require it starts `{` and ends `}`; otherwise 400. Do not parse JSON.
5. Compute `now = nowIsoZ()`.
6. Conditional write logic (use D1 prepared statements and `.bind`; `meta.changes` from `run()`):
   - Let `base = baseEtag` (decoded query value or `undefined`).
   - If `base === undefined` (bootstrap/unconditional):
     - `SELECT etag FROM snapshots WHERE name=?`.
     - No row -> `INSERT INTO snapshots (name,body,etag,content_hash,generated_at,checked_at,updated_at,size) VALUES (?,?,?,?,?,?,?,?)`; result `ok_inserted`.
     - Row exists and `row.etag === etag` -> `UPDATE snapshots SET checked_at=?, updated_at=? WHERE name=?` (body/generated_at/etag unchanged); result `ok_unchanged`.
     - Row exists and different -> update body/etag/content_hash/generated_at/checked_at/updated_at/size where name; result `ok_updated`.
     - Race on insert (unique constraint): catch, re-read, return 409 with current metadata rather than 500.
   - If `base !== undefined`:
     - When submitted `etag === base` (heartbeat): `UPDATE snapshots SET checked_at=?, updated_at=? WHERE name=? AND etag=?` with `(now, now, name, base)`.
     - Otherwise: `UPDATE snapshots SET body=?, etag=?, content_hash=?, generated_at=?, checked_at=?, updated_at=?, size=? WHERE name=? AND etag=?`.
     - If `meta.changes === 1`: heartbeat -> `ok_unchanged`; body update -> `ok_updated`.
     - If `meta.changes === 0`: `SELECT etag, checked_at FROM snapshots WHERE name=?`; respond **409** with `{error:"etag_mismatch", currentEtag: row?.etag ?? null, checkedAt: row?.checked_at ?? null}` plus `ETag` and `X-JobDedo-Checked-At` when row exists. Do not perform an unconditional overwrite.
7. After a successful write/heartbeat, insert an `ingest_runs` row (`name`, result, `etag`, `base_etag`, `bytes`, `now`). Log structured one-line JSON (`name`, result, bytes, no body/token) via `console.log`. Response 200 `{ok:true, name, etag, contentHash, generatedAt, checkedAt: now, unchanged, size}`. On conflict log `conflict` audit row where feasible and return 409. On unexpected D1 error return 500 generic `{error:"storage_error"}` without leaking SQL/body.
8. Never return the body in an ingest response. One D1 statement per request except the final audit insert; well under 50 queries/invocation.

**Scheduled handler (cron -> GitHub `workflow_dispatch`)**
- Map `controller.cron` exactly to the workflow file: `"*/5 * * * *"` -> `env.FAST_WORKFLOW`; `"3,13,23,33,43,53 * * * *"` -> `env.ENRICH_WORKFLOW`; `"7 * * * *"` -> `env.FULL_WORKFLOW`. Unknown cron: log and return without action.
- `fetch("https://api.github.com/repos/" + env.GITHUB_REPO + "/actions/workflows/" + workflowFile + "/dispatches", { method:"POST", headers:{ Authorization:"Bearer " + env.GITHUB_DISPATCH_TOKEN, Accept:"application/vnd.github+json", "X-GitHub-Api-Version":"2022-11-28", "User-Agent":"JobDedo-Worker", "Content-Type":"application/json" }, body: JSON.stringify({ref: env.GITHUB_REF}), signal: AbortSignal.timeout(10_000) })`.
- Use `ctx.waitUntil(...)`; for every dispatch attempt log one structured line (matched cron, workflow file, HTTP status, duration; on non-2xx include truncated response text, never the token) and never log snapshot bodies. Do not retry in the Worker beyond the single fetch; if GitHub is down the GitHub fallback schedule still fires.
- Verify `GITHUB_REPO`, `GITHUB_REF`, workflow names and secrets are configured; if missing, log misconfiguration and return.

### 2.5 Worker tests (Vitest, no paid/miniflare dependency required for unit tests)

Structure `src/index.ts` so routing and DB calls go through exported/injectable helpers where practical. Unit-test with a small in-memory fake D1 (`prepare().bind().first()/run()/all()`) or a mock D1 object:
- CORS preflight + exposed headers on 200 and 304; no-cache/nosniff.
- GET 304 on matching ETag (including weak/list/`*` forms) returns no body and current `checkedAt`; 200 on mismatch; 404 missing; legacy alias maps to same handler.
- Ingest: 401 missing/wrong token; 415/400/413 invalid inputs; successful insert, update, heartbeat, audit row; unchanged ETag does not replace body/generatedAt but bumps checkedAt; stale `baseEtag` -> 409 with currentEtag; race/zero-row update; no JSON.parse/stringify calls over the body (code-review check).
- Manifest excludes bodies and has all four URL mappings; health checks D1 failure -> 503.
- Scheduled handler maps each cron to the right workflow and sends the expected GitHub API request headers/body; non-2xx is logged and does not throw.

Run: `cd cloudflare-worker && npm ci && npm test && npx wrangler deploy --dry-run --outdir dist`.

### 2.6 Operator deployment runbook (no card)

Run these locally as the operator; the implementation agent cannot provision the account.

1. Create/login to a Cloudflare account on the Free plan. Do not add a payment method. Install Node 22+.
2. `cd cloudflare-worker && npm install` (lockfile committed); `npx wrangler login`.
3. `npx wrangler d1 create jobdedo-data` -> copy the printed `database_id` into your local deployment copy of `wrangler.jsonc` replacing `<D1_DATABASE_ID>` (keep the committed template's placeholder). Set `GITHUB_REPO` in `vars`.
4. `npx wrangler d1 migrations apply jobdedo-data --remote`.
5. Generate the ingest secret: `openssl rand -hex 32`; store it in your password manager and later (step 7) paste it into `npx wrangler secret put INGEST_SECRET` and GitHub secret `JOBDEDO_INGEST_SECRET`.
6. Create the fine-grained GitHub PAT: resource owner = repo owner, repository access = only this repo, Repository permissions: **Actions: Read and write**, **Metadata: Read-only** (automatic), expiration <= 90 days. Record the expiry date. Do not use a classic all-repo token.
7. `npx wrangler deploy` to create the Worker. For the initial production rollout, deploy first with `triggers` omitted/commented as described in sections 7.3–7.4 so crons do not fire before snapshots are seeded; enable triggers and redeploy after bootstrap. Confirm the output URL is `https://jobdedo-data.<subdomain>.workers.dev` (this is `<WORKER_BASE_URL>`). Keep the account on Workers Free; do not add a paid plan or route that requires one. Once the Worker exists, set its secrets: `npx wrangler secret put INGEST_SECRET` (paste step 5 value) and `npx wrangler secret put GITHUB_DISPATCH_TOKEN` (paste step 6 token). (Deploying first avoids Wrangler versions that cannot attach a secret before the script exists.)
8. Copy the resulting base URL (no trailing slash) into GitHub Actions repository variable `JOBDEDO_WORKER_URL` and into the website/Android build env placeholders.
9. Smoke-check: `curl -sS https://<worker>/health` -> 200 JSON; `curl -sS -o /dev/null -w '%{http_code}' https://<worker>/v1/live` -> 404 before bootstrap; unauthenticated POST to `/v1/ingest?name=live` -> 401. Cron changes can take up to 15 minutes to start firing; check `wrangler tail` and GitHub Actions runs.

## 3. Python pipeline and GitHub Actions

### 3.1 New Python modules and shared helpers

Add these without changing existing `scripts/refresh_data.py` subcommand behavior except as explicitly described:

- **`scripts/pipeline/worker.py`** — HTTP client using stdlib `urllib.request` (no new dependency):
  - `WorkerError`, `WorkerConflict(WorkerError)` carrying `current_etag`, `checked_at`, `status`.
  - `WorkerClient(base_url, secret=None, timeout=15)`:
    - `fetch_response(path, if_none_match=None) -> FetchReply(status, headers, body_bytes)`; treat 304 as a normal reply; 404 for GET returns `None` where appropriate; retry GET on network/5xx twice with small backoff; never log secret.
    - `get_snapshot(name, if_none_match=None) -> SnapshotReply | None` (validates that 200 body parses as JSON? Leave validation to snapshot module; at least checks non-empty/<=2MB).
    - `manifest() -> dict`.
    - `ingest(name, body: bytes, *, etag, content_hash, generated_at, base_etag: str | None)` -> `IngestReply`; raise `WorkerConflict` on 409; URL-encode query via `urlencode({"name": name, **({"baseEtag": base_etag} if base_etag is not None else {})})`. Do not automatically retry POST on 409; a network-error retry with the same baseEtag is safe because the caller's conflict loop resolves a subsequent 409.
  - Base URL/secret come from env `JOBDEDO_WORKER_URL` (strip trailing slash) and `JOBDEDO_INGEST_SECRET`; support explicit args for tests. Never read secrets from files committed to git.
- **`scripts/pipeline/snapshots.py`** — pure snapshot logic:
  - `SNAPSHOT_FILES = {"live":"live.json", "curated":"curated.json", "news":"news-feed.json", "android-feed":"android-feed.json"}`.
  - `canonical_json(obj)` (sorted keys, separators `(",", ":")`, UTF-8) and `semantic_view(name, doc)` + `semantic_etag(name, doc)` using the exact exclusion table in section 1.4. Deep-copy before removing; validation that all four names are supported.
  - `snapshot_content_hash(name, doc)`: `live` uses existing `pipeline.outputs.content_hash(doc)` semantics for `doc["contentHash"]`; for other snapshots reuse existing `contentHash` field when present or a deterministic sha256[:16] of the semantic view for diagnostics. Do not conflate this 16-hex `contentHash` with the 64-hex `etag`.
  - `encode_snapshot(doc) -> bytes` using existing `pretty_json` (UTF-8); reject if `len(encoded_bytes) > MAX_SNAPSHOT_BYTES` with `MAX_SNAPSHOT_BYTES = 1_800_000`. This is the **UTF-8 encoded byte length**, not `len(str)` (character count), matching Worker `TextEncoder().encode(body).byteLength`; non-ASCII titles can add bytes. Lower `pipeline.outputs.MAX_CURATED_BYTES` to 1_800_000 as well (or enforce the encoded snapshot check in every lane before publish), and update website caps accordingly.
  - `validate_android_feed(doc) -> list[str]`; `build_android_feed(live, generated_at) -> dict`; `canonicalize_url(raw)` matching `ExamNormalizer.canonicalizeUrl` (scheme/host lowercase, strip trailing slash unless root, drop fragment, drop `utm_*`,`fbclid`,`gclid`,`mc_cid`,`mc_eid`,`amp`,`ref`, keep other query order, drop default ports); `merge_live(base, ours, latest, now)` and merge helpers for enrichment (section 3.5).
- **`scripts/pipeline/fast_watch.py`** — fast lane logic; **`scripts/pipeline/publish.py`** — baseline pull, android-feed build, publish/conflict loop used by all lanes; **`scripts/refresh_data.py`** adds subcommands `pull`, `fast-watch`, `enrich`, `publish` and keeps existing `run`, `snapshot`, `validate`, `curate` intact. All new subcommands read env defaults (`JOBDEDO_WORKER_URL`, `JOBDEDO_INGEST_SECRET`) and accept explicit flags for tests.

New env vars for Python/Actions: `JOBDEDO_WORKER_URL`, `JOBDEDO_INGEST_SECRET` (secret), `JOBDEDO_REQUIRE_WORKER` (`"true"` in fast/enrich; in full, if `false`/unset and Worker vars absent, skip Worker publishing with a warning and keep legacy behavior). Do not write secrets into reports or logs.

### 3.2 Snapshot build, publish and pull commands

Proposed CLI contract (return 0 success, 1 config/crash/hard failure, 2 validation gate held, 3 success with warnings; match existing conventions where applicable):

```
python scripts/refresh_data.py pull   --data-dir _data --state-file _worker_state.json
python scripts/refresh_data.py fast-watch --repo-root . --budget-seconds 240 [--now ISO]
python scripts/refresh_data.py enrich --repo-root . --budget-seconds 300 --doc-limit 12 [--now ISO]
python scripts/refresh_data.py publish --data-dir _data --state-file _worker_state.json --mode full|fast|enrich
python scripts/refresh_data.py publish --data-dir _data --state-file _worker_state.json --mode repair   # manual ops
```

**`pull`**: fetch `/v1/manifest`; then for each of `live`, `curated`, `news` fetch `GET /v1/<name>` without conditional header if manifest says it exists (or with current cached ETag; a 304 means data branch copy already has content). Compare validity: write Worker copy into `<data-dir>/<file>` only if it validates (`validate_live`, `validate_curated`, JSON object for news) and is at least as new semantically as the data-branch file (compare semantic ETag or `generatedAt`; prefer Worker copy because it may include fast/enrich updates). Save baselines `{name: {"etag": ..., "generatedAt": ..., "contentHash": ...}}` plus `pulledAt` into the state file (mode 0600). If Worker returns 404 for a snapshot, baseline for it is `null` (bootstrap). If Worker is unreachable: with `JOBDEDO_REQUIRE_WORKER=true` exit 1; otherwise log warning, keep existing `_data`, write state with baselines derived from existing `_data` only where safe (or null) and continue legacy. Never overwrite a valid local file with an invalid Worker response.

**`publish`**: reads `_data/<file>` (builds `android-feed.json` from `live.json` if missing/stale), validates each snapshot, computes ETags, and publishes to Worker:
- Order: `live`, `curated`, `news`, `android-feed` for full; `live`, `curated`, `android-feed` for enrich; `live`, `android-feed` for fast.
- For each name, read baseline ETag from state; send POST with `baseEtag` when baseline is non-null, else no base (bootstrap). If 409: invoke the mode-specific conflict resolver (section 3.5), update local files, recompute ETags/derived snapshots, update base to current, retry that name up to 4 times total with 200–800 ms jittered backoff. If still conflict, exit 1 (never overwrite).
- Always publish even when semantic ETag is unchanged (heartbeat) so `checkedAt` on every served snapshot moves with each successful lane run.
- For 200 responses, record returned ETag/checkedAt in state; persist updated `_data` files for conflict merges. At end, write `_data/android-feed.json` when built. If `JOBDEDO_WORKER_URL`/secret absent in full mode and `JOBDEDO_REQUIRE_WORKER != true`, skip publishing with warning and still update data branch fallback.
- `--mode repair`: publish current `_data` snapshots after manual repair; validates first; uses manifest baselines.

**Full pipeline hook points in `refresh-data.yml`:**
1. After `data_branch.sh prepare _data`, run `pull` if `JOBDEDO_WORKER_URL != ''` (needs secret; if pull fails hard, fail before touching data).
2. Run existing `refresh_data.py run ...` unchanged. Gate exit codes 2 mean do not publish anything.
3. If mode live and `refresh code` is 0 or 3, run `publish --mode full` (id  `publish`, `continue-on-error: true` so fallback commits still happen).
4. Keep existing data branch commit and main snapshot step guarded by refresh success; if publish failed, still commit the data-branch fallback with the fresh generated data, then fail the job at the end so operators are alerted. If publish succeeded but fallback commit fails, treat as warning/retry next run (Worker primary is current; old docs next run pulls Worker baseline).
5. `run_refresh` itself does not need Worker knowledge: because `pull` replaced `_data/live.json` and `_data/curated.json` with the latest Worker-backed baseline, existing `previous` handling preserves fast/enrich notices and dates whenever no concurrent write happens; the conflict loop covers concurrent writes. Ensure `pull` runs before `run`.
6. Update `run_snapshot` (or a post-step in `publish`) so `_data/android-feed.json` is copied to `android-app/app/src/main/assets/android_feed.json`; keep existing `news_feed.json` for old Android versions. `json_paths.py android` must emit both paths. `run_snapshot`'s Android interval remains 2 h; snapshot due check should include the new asset. The data-branch commit incl. `android-feed.json` gives `<FALLBACK_FEED_URL>`.

### 3.3 `android-feed` schema and mapping (contract with Android)

Top-level:
```json
{
  "schemaVersion": 1,
  "generatedAt": "2026-12-18T10:05:00Z",
  "contentHash": "0123456789abcdef",
  "items": [ /* official notices first, then verified news */ ]
}
```
Validation (`validate_android_feed`): object, schemaVersion 1, ISO-Z generatedAt, contentHash nonempty, items list length <= 600; each item object with non-empty `id`, `title`, http(s) `official_url` <= 2048 chars, `verificationStatus` in `{OFFICIAL_SOURCE, DOUBLE_VERIFIED, TRIPLE_VERIFIED}`, valid `item_type` in `{official_notice, verified_news}`, valid optional `published_at` (`YYYY-MM-DD`), dates entries `{stage in existing DOC_STAGES or known Android stages, date YYYY-MM-DD real calendar day, confidence in official|reported|expected, note <= 140}`; cap list lengths. Exclude `UNVERIFIED_HELD` always.

Build order and dedupe:
1. Iterate `live["notices"]` (already bounded <= 500). Use canonical URL as key; skip duplicate canonical URLs (keep first/newest as in live). Item mapping:
   - `item_type`: `"official_notice"`; `id`: `"official:" + notice["id"]`; `title`: notice title; `official_url`: notice url; `published_at`: `notice.publishedOn` if valid date else `notice.firstSeenAt[:10]`; `category`: `"Official Notice"`; `kind`: wire kind from live (`notification|admit_card|result|answer_key|corrigendum|other`); `summary`: `"Official notice from <sourceName>. Verify directly on the official website."`; `verificationStatus`: `"OFFICIAL_SOURCE"`; `source_id`, `source_name`; `dates`: map `docDates[]` to `{stage,date,confidence,note}` (note default `""`); `vacancies` from `docInfo.vacancies`, `advt_no` from `docInfo.advtNo`; omit nulls.
   - Do **not** send `family_id=sourceId`; Android identifies the family from title + source. No guessing of dates from title ranges.
2. Iterate `live["news"]["items"]` (verified feed items; accept only `verificationStatus` in `{TRIPLE_VERIFIED, DOUBLE_VERIFIED}`). Canonicalize officialUrl; if already seen from official notices, skip (official notice wins). Mapping: `item_type:"verified_news"`, `id:"news:"+item["id"]`, `title`, `official_url`, `published_at` omit (Android falls back to `checkedAt`), `category`, `kind` only if present and a known Android kind (`job|exam|admit_card|answer_key|result|corrigendum`), `summary` (item.summary or `"<conductingBody> · <category> (<status>). Verify directly on the official portal."`), `verificationStatus` preserved (`TRIPLE_VERIFIED`/`DOUBLE_VERIFIED`), `conductingBody`, `checkedAt` (item's human IST string, <= 60 chars), `googleCrossChecked`, `officialPortalLive`. Max 80 news items.
3. `contentHash` = sha256[:16] of canonical semantic view minus `generatedAt`/`contentHash` per existing helper conventions. Finishing validation enforces size <= 1.8 MB.

Android mapping (section 5): official `OFFICIAL_SOURCE` and news `TRIPLE_VERIFIED`/`DOUBLE_VERIFIED` are pre-verified; `UNVERIFIED_HELD` skipped; wire kind `notification`/`other` maps to null so existing `ExamNormalizer.classifyKind` chooses `job`/`exam`; `admit_card`/`result`/`answer_key`/`corrigendum`/`job`/`exam` pass through; dates become `ExtractedDate(stage,eventDate,note,needsReview = confidence != "official")`.

### 3.4 Fast lane algorithm (`fast-watch`)

Workflow runs a single Python process on `ubuntu-24.04`, `timeout-minutes: 10`; no data-branch checkout needed (Worker is baseline; if Worker unavailable fail cleanly; GitHub Pages/static fallback path remains available but is only updated by the full lane's 3-hourly GitHub schedule or a manual dispatch).

1. **Load baseline:** `WorkerClient.get_snapshot("live")`; require 200 valid `live.json` via `validate_live`; if 404/missing -> actionable error ("bootstrap with a full manual run first"). Keep baseline ETag. Load registry from `website/src/data/sources.json` via existing `load_registry`.
2. **Select due sources** (only `enabled=true`, `tier=1`):
   - `ok` or `pending` (including newly healthy): due when `lastAttemptAt` is absent or >= 15 minutes ago (use a small tolerance, e.g. 14 min, like existing `TOLERANCE_MIN`). Optional registry override `fast_watch: false` or `fast_cadence_minutes` (>=15) for unusually sensitive sites; default 15.
   - `failing`/`degraded`: do not hammer every 15 min. Due only using existing retry ladder (`retry_minutes(consecutiveFailures, registry_cadence_minutes)`, minimum 15 min; e.g. min(registry cadence, 55/175/355 min ladder)). Paused/disabled/tier!=1 never selected.
   - Sort by oldest `lastAttemptAt`; cap concurrency 4–6 and total run budget 240 s. If none due, still heartbeat snapshots (`live`, `android-feed`) if baseline is valid: publish unchanged ETags with base ETags so `checkedAt` moves, then exit 0.
3. **Fetch:** reuse `scanner.scan_source(src, fetcher, prev_status, now)` and `scan_many` with a `Fetcher(timeout=15, per_host_gap=2.0, retries=1, respect_robots=True, tls_fallback=gov suffix rule, deadline=start+budget)`. `scan_source` already sends conditional `ETag`/`Last-Modified` only when `lastSuccessAt` exists, handles 304 as `unchanged`, hashes body, parses with the source parser, applies same-site/title filters, and returns candidate notices. Do not add an alternative scraper.
   - Note: fast lane intentionally does not enforce long cadences for healthy sources so new listings are found quickly; conditional GETs and robots/rate limits still apply. Failing sites keep backoff.
   - If a source returns 304, `scan_source` gives `unchanged=True` and an empty notices list; propagate status (lastAttemptAt/lastSuccessAt updated, failures reset).
4. **Merge baseline + outcomes:** `merge_notices(baseline["notices"], outcomes, now, first_scan_sources)` with `first_scan_sources` = sources that had no prior `lastSuccessAt`; merge source rows using outcome status via `derive_state(src, st)` and update only scanned sources (unscanned sources keep baseline rows). Preserve existing notice fields; fast scan candidates have no docs. Recompute `stats` as in `run_refresh` (tier-1 enabled counts; `noticesTotal`, `newLast24h`, `newsItems`), set `generatedAt=iso_z(now)`, set `contentHash = content_hash(live)`; if `contentHash` changed set `lastChangeAt=now`, else keep baseline `lastChangeAt`. `live.news` stays baseline (fast lane does not verify news).
5. **Validate:** `validate_live(live)` empty; size <= 1.8 MB; URLs same-site (reuse `outputs.check_gates`? Do not apply drop-volume/cold-start gates to a pure additive fast merge except schema/URL/date/size; if fast scan produced a major source collapse, `scan_source` already fails the source and leaves previous notices untouched. Reject the publish if validation fails; do not crash-loop. If all selected sources fail with INFRA_FAILURES and baseline existed, still allow heartbeat only if pipeline itself worked? Safer: if every attempted source failed at network/infra level, treat as runner incident and exit non-zero without heartbeat so freshness flags delayed.
6. **Build android-feed** from merged live (`build_android_feed`), validate.
7. **Publish** `live` then `android-feed` with base ETags from baseline/current manifest, using conflict loop:
   - On live 409: fetch latest live from Worker; call `merge_live(base=baseline_live, ours=merged_live, latest=latest_live, now)` unioning fast notices/status into latest; recompute stats/contentHash/lastChangeAt; rebuild android-feed; retry with latest ETag. On android-feed 409: fetch latest live and latest android-feed; ensure our newly added fast notices are in latest live (union again and republish live only if changed, using its current ETag), rebuild android-feed from final live, retry with current android-feed ETag. Max 4 attempts. Fail non-zero if unresolved (never overwrite).
   - If no semantic change, same-ETag POST acts as heartbeat.
8. **Outputs:** update baseline ETag state only in memory/file; no data-branch/main commits from fast lane. Print compact report (sources scanned, 304 count, new notices, publish result) to step summary. Do not print secrets/bodies.

### 3.5 Conflict merge rules (all lanes must be idempotent and union-safe)

Implement in `snapshots.py` with tests simulating interleavings.

- **Notice identity:** notice `id` (deterministic from sourceId/url/title/linkKind). Secondary dedupe guard: same `(sourceId, canonicalize_url(url))` or same canonical URL from same source -> keep the record with richer doc fields. Never drop a notice that exists in `latest` unless it violates TTL (30 days) or caps (60/source, 500 total) after union.
- **`merge_live(base, ours, latest, now)`:**
  1. Start with deep copy of `latest` notices map by id.
  2. For each notice in `ours`: if id absent in latest, add it (if latest doesn't already have same source+canonical URL under a different id, merge into that instead). If present, merge:
     - Preserve `firstSeenAt` = earliest valid; `lastSeenAt` = latest; `backfill` = both/original; title/url/kind/publishedOn/source fields: prefer latest unless empty; sourceName latest.
     - Enrichment fields (`docDates`, `docInfo`, `docChecked`, `docError`, `docAttempts`, `docVersion`, `docAmbiguous`): choose the record with the higher `docVersion` then higher `docAttempts`/`docChecked`; if `ours` has successful `docDates`/`docInfo` (non-empty) and latest has none/stale, take ours' fields; if latest has richer/newer enrichment and ours only rescanned listing, keep latest enrichment. Never erase non-empty docDates/docInfo from latest due to a fast scan. For enrichment lane merge, combine date maps by `(stage,date)` preferring higher confidence and newer checkedAt; keep max attempts.
     - Other fields: prefer `ours` for fields the full scan owns (e.g., `publishedOn` updates) only if latest did not modify more recently; simplest safe rule: latest scalar fields win except enrichment, and any notice only in ours is added. For fast lanes, latest scalars are usually identical.
  3. Merge source rows by source id: choose the row with newer `lastAttemptAt`; for same timestamp prefer healthy outcome; preserve `etag`/`lastModified`/`contentHash`/history from the newer successful scan; never mark a source ok based only on an older scan. Sources only present in latest stay; ours rows with newer attempts replace.
  4. Merge `news`: choose the news object with newer `generatedAt`/`lastCheckedIst`; if ours is full lane with fresh news, keep ours; if ours is fast/enrich, keep latest. (Fast/enrich should pass baseline news through; they don't change it.)
  5. Recompute stats (`sources*` from merged source rows; `noticesTotal`, `newLast24h` based on non-backfill firstSeenAt >= now-24h, `newsItems`), sort notices using existing `merge_notices` comparator, apply 30-day TTL and caps, recompute `contentHash = outputs.content_hash(live)` and `lastChangeAt` = now if content hash changed else latest's value (or ours). Set `generatedAt = iso_z(now)`.
  6. Validate with `validate_live` and snapshot size; abort on failure.
- **Curated after live merge:** full conflict/in-flight merge must recompute `curated` from merged live using `curate_live(merged_live, families, now, base_notices/board/events/recent, overrides, previous_curated=latest_curated)` so both fast notices and enrich dates appear; do not merge curated blobs field-by-field. Preserve latest curated from Worker via `pull`/GET before rebuilding. Validate with `validate_curated` and `check_curated_gates` against latest curated (but gate failures must not overwrite; append stale override notes; if gate holds after a union, stop and report rather than reducing data).
- **Enrichment conflict:** if an enrich publish gets 409 on live, fetch latest live, merge enrichment from our result onto latest (`doc*` fields only, by notice id; skip notices absent in latest unless our enrichment result adds nothing else). If latest already has richer/fresher doc fields, keep latest. Rebuild curated + android-feed and retry. Enrichment must never alter `notices` membership, source statuses, or news.
- **`android-feed` conflicts:** always rebuild from final live (and latest news embedded in live) before posting; if 409 on android-feed, read latest live, union our live additions if missing, republish live with current base if changed, rebuild feed, retry. Never patch android-feed items separately.
- **Ordering and partial failure:** publish live first, then derived snapshots; a crash between posts leaves a valid older derived snapshot until next lane/heartbeat repairs. Because publishes are idempotent and conflict-checked, the next run converges; never force-unconditional overwrite of an existing snapshot.

### 3.6 Enrichment lane algorithm (`enrich`)

1. Fetch latest `live` and `curated` from Worker (require both; 404 -> instruct bootstrap). Validate. Copy `.nojekyll` not needed; no data-branch writes.
2. Load registry (`load_registry`) to get source hosts/domains; create a Fetcher (`timeout=25`, per-host gap 2.0, deadline ~budget, TLS fallback as existing runner uses for gov suffixes). Call `enrich_notices(live["notices"], by_id, fetcher, now, limit=doc_limit)` from `pipeline.enrich`; this mutates matching notices in place with `docDates`/`docInfo`/`docChecked`/`docAttempts`/`docError`/`docVersion` and respects `DOC_KINDS`, verified TLS, max attempts, budget deadline. Do not re-run source scanning or news verification.
3. Update live envelope: `generatedAt=iso_z(now)`, leave `stats` counts/contentHash as they are (existing `content_hash(live)` intentionally excludes doc dates; semantic ETag includes them so changed dates alter ETag). Write `_data/live.json` (or temp workdir).
4. Rebuild curated with `curate_live` using the merged live, existing base files from repo (`families.json`, `notices.json`, `board.json`, `events.json`, `recent.json`, `overrides.json`), and `previous_curated` = latest curated fetched; validate + `check_curated_gates` from `pipeline.outputs`; if gates fail, do not publish curated (keep previous) and exit non-zero unless it is purely no-change; if no notices needed enrichment and no dates changed, still heartbeat live, curated, android-feed.
5. Build `android-feed` from live, validate; publish in order `live`, `curated`, `android-feed` with merge-on-conflict (section 3.5); heartbeat all three even when ETags unchanged. No `news` publish.
6. Exit codes: 0 success; 2 curated gate held; 1 config/invalid/Worker failure.

### 3.7 Full lane workflow modifications

Modify `.github/workflows/refresh-data.yml` only as needed:
- Keep triggers: `workflow_dispatch` inputs; change GitHub `schedule` from `"17 * * * *"` to a fallback at every 3 hours, e.g. `"41 */3 * * *"` (Worker full cron at `:07` is the hourly primary). Document in comments.
- Add env for pull/publish steps: `JOBDEDO_WORKER_URL: ${{ vars.JOBDEDO_WORKER_URL }}`, `JOBDEDO_INGEST_SECRET: ${{ secrets.JOBDEDO_INGEST_SECRET }}`.
- Steps: after "Prepare the data branch" add "Pull latest published snapshots" (if Worker URL non-empty; `python scripts/refresh_data.py pull --data-dir _data --state-file _worker_state.json`; on failure default to fail, which avoids stale overwrite). Keep "Refresh data" exactly; on `mode=live` + code 0/3 add "Publish snapshots to Worker" (`id: publish`, continue-on-error: true, env `JOBDEDO_REQUIRE_WORKER: "true"` when URL set else `"false"`). Publish step needs a single clean `python scripts/refresh_data.py publish --data-dir _data --state-file _worker_state.json --mode full`; it handles android-feed build and conflict merges and writes final `_data` files.
- After publish, keep "Publish the data branch" and "Keep main in sync" guarded by refresh success (they must run even if Worker publish failed, so fallback is fresh). Keep the existing final failure step for refresh code 1/2/empty, and extend it to also fail when `steps.publish.outcome == 'failure'` (publish is attempted for mode live with refresh code 0 or 3). Exit code 3 remains a non-failing warning that opens/updates the `data-refresh` issue, as today. Mirror errors and Worker publish result into the existing issue step.
- `run_snapshot` changes as in 3.2; existing 2 h Android interval and 12 h web fallback limits can stay (they throttle GitHub Pages/Cloudflare builds); new Android fast path comes from Worker, not main snapshot.
- Update `.github/workflows/ci.yml`: paths-ignore add `android-app/app/src/main/assets/android_feed.json`; add jobs/steps for Python tests (already), website tests (already), new Worker tests (`working-directory: cloudflare-worker`, node 22, `npm ci`, `npm test`, `npx wrangler deploy --dry-run --outdir dist`), shell script syntax; optionally Android build job if repo's existing Google Services setup allows (see 5.9).

### 3.8 New GitHub Actions workflows

Pin third-party actions with full commit SHAs in the same style as existing workflows; use `ubuntu-24.04`, Python 3.12, `scripts/requirements.txt` for runtime-only lanes (no pytest needed in fast/enrich). Keep `permissions: contents: read` for fast/enrich. All jobs need `JOBDEDO_WORKER_URL` repository variable and `JOBDEDO_INGEST_SECRET` secret; set `JOBDEDO_REQUIRE_WORKER: "true"`.

**`.github/workflows/fast-watch.yml`**
```yaml
name: Fast watch
on:
  workflow_dispatch:
  schedule:
    - cron: "*/15 * * * *"   # fallback only; Worker cron dispatches every 5 min
permissions:
  contents: read
concurrency:
  group: jobdedo-fast-watch
  cancel-in-progress: false
jobs:
  fast-watch:
    if: vars.FAST_WATCH_ENABLED != 'false'
    runs-on: ubuntu-24.04
    timeout-minutes: 10
    steps:
      - uses: actions/checkout@<pinned-sha> # v6.1.0 used elsewhere
      - uses: actions/setup-python@<pinned-sha>
        with: { python-version: "3.12", cache: pip, cache-dependency-path: scripts/requirements.txt }
      - run: python -m pip install --disable-pip-version-check -r scripts/requirements.txt
      - env:
          JOBDEDO_WORKER_URL: ${{ vars.JOBDEDO_WORKER_URL }}
          JOBDEDO_INGEST_SECRET: ${{ secrets.JOBDEDO_INGEST_SECRET }}
          JOBDEDO_REQUIRE_WORKER: "true"
        run: python scripts/refresh_data.py fast-watch --repo-root . --budget-seconds 240
```
Optionally mirror failures into an issue using a small `notify` step or extend `scripts/ci/notify_issue.sh`; do not expose the ingest secret or full bodies.

**`.github/workflows/enrich.yml`**
```yaml
name: Enrich notice documents
on:
  workflow_dispatch:
  schedule:
    - cron: "23,53 * * * *"   # fallback only; Worker cron dispatches every 10 min
permissions:
  contents: read
concurrency:
  group: jobdedo-enrich
  cancel-in-progress: false
jobs:
  enrich:
    if: vars.ENRICH_ENABLED != 'false'
    runs-on: ubuntu-24.04
    timeout-minutes: 12
    steps:
      - uses: actions/checkout@<pinned-sha>
      - uses: actions/setup-python@<pinned-sha>
        with: { python-version: "3.12", cache: pip, cache-dependency-path: scripts/requirements.txt }
      - run: python -m pip install --disable-pip-version-check -r scripts/requirements.txt
      - env:
          JOBDEDO_WORKER_URL: ${{ vars.JOBDEDO_WORKER_URL }}
          JOBDEDO_INGEST_SECRET: ${{ secrets.JOBDEDO_INGEST_SECRET }}
          JOBDEDO_REQUIRE_WORKER: "true"
        run: python scripts/refresh_data.py enrich --repo-root . --budget-seconds 300 --doc-limit 12
```
Enrichment does PDF/page reads (up to 12 docs × timeout 25 s); keep the timeout under 12 min and budget 300 s so it never overlaps the next enrich trigger excessively. Requests target official sources only, through the existing robots/TLS-aware fetcher.

**Workflow concurrency note:** fast/enrich/full have distinct groups and may overlap (by design). Worker optimistic locking and union merges are mandatory; do not merge all three into one concurrency group because GitHub keeps at most one running + one pending per group and can cancel pending dispatches.

**Bootstrap order:** deploy Worker/migration/secrets; land workflows + Python changes; run `Refresh data` manually (workflow_dispatch live) with Worker env set so the full lane seeds all four snapshots; check `/v1/manifest` and `/v1/android-feed`; only then enable Worker crons / fast-watch. If Worker snapshots do not exist, fast lane must fail clearly, not create partial authoritative state.

### 3.9 Python tests to add (`scripts/tests/`)

Add pytest tests (no new deps) covering:
- `test_snapshots.py`: semantic ETag unchanged under volatile timestamp mutations (generatedAt/lastSeenAt/lastAttemptAt/news checkedAt); ETag changes when adding a notice, adding `docDates`, changing `docInfo`, changing source status, changing a news item verificationStatus/title/URL, or changing curated date/board; all four snapshot types; canonical JSON key-order independence.
- `test_android_feed.py`: official notices mapped first, verified news only (`UNVERIFIED_HELD` excluded), canonical URL dedupe (official wins over news), wire-kind mapping, optional fields, invalid dates/URLs dropped or validation fails, empty/invalid icon; cap; size validation; canonicalize_url vectors matching Android semantics.
- `test_worker_client.py`: fake HTTP server/client for 200/304/404/409/auth/413; URL-encoded baseEtag; no secret in errors/logs; manifest parsing; retry behavior.
- `test_publish_merge.py`: lost-update simulation: baseline B0; fast adds notice A -> etag E1; full starts from B0 adds notice F, publish gets 409; conflict resolution produces E2 containing A+F+docs+news, sorted/capped/valid; symmetric fast-vs-full; enrichment merge preserves fast notice and enriched dates; heartbeat same etag keeps body; curated recomputation after live merge; repeated conflict >4 fails without overwriting.
- `test_fast_watch.py`: due selection (healthy 15 min, failing retry ladder, paused/disabled/tier2 excluded, `fast_watch:false` honored); 304 updates source timestamps and yields heartbeat; new link merged without dropping baseline notices; all-source infra failure doesn't heartbeat; first-scan backfill flag; news unchanged; validation failure aborts publish.
- `test_enrich_cli.py`: no source/news scraping; doc pass limit; curated gate failure prevents curated publish; unchanged heartbeat works.
- `test_workflows.py` or shell assertions: workflow YAML parses, cron strings match Worker mapping, secret names referenced, no secrets echoed; `bash -n scripts/ci/*.sh`.

## 4. Website implementation

### 4.1 Build configuration

- Keep `DEFAULT_LIVE_URL` / `DEFAULT_CURATED_URL` pointing at the existing GitHub Pages fallback (so dev/unconfigured builds still work).
- Add `website/.env.example`:
  ```
  VITE_LIVE_DATA_URL=https://<WORKER_SUBDOMAIN>/v1/live
  VITE_CURATED_DATA_URL=https://<WORKER_SUBDOMAIN>/v1/curated
  ```
- Set these variables in the static host's production/preview build environment (e.g. Cloudflare Pages Free project settings). They are public; never put ingest secrets there. Rebuild/deploy the site after setting.
- Existing code reads `(import.meta as ...).env?.VITE_LIVE_DATA_URL` / `VITE_CURATED_DATA_URL`; preserve that pattern and keep the GitHub Pages URLs as fallback targets when env is set.

### 4.2 `website/src/lib/live.ts`

Replace `fetchLiveJson`, cache handling, store state, and polling as follows:

1. **Response type and helper.** Introduce an internal `fetchSnapshot` returning `{ kind: "ok", raw, etag, checkedAt, generatedAtFromHeader } | { kind: "not-modified", etag, checkedAt }`, with timeout `AbortController` (8 s), `cache: "no-cache"`, `credentials:"omit"`, `referrerPolicy:"no-referrer"`, `Accept: application/json`, and `If-None-Match` only when an ETag is stored **for that exact URL**. Treat `res.status === 304` as success before `res.ok` check, bounded response size, JSON parse for 200 only. Size caps everywhere mean **UTF-8 encoded bytes** (`new TextEncoder().encode(text).byteLength` or `Content-Length`), not JS `text.length` (UTF-16 code units), to match the Worker's 1,800,000-byte cap; enforce before/while reading the body. For fallback URLs without `X-JobDedo-Checked-At`, effective checkedAt is body `generatedAt` (content publish time), never the HTTP `Date` header.
2. **ETag/checkedAt headers.** Validate `X-JobDedo-Checked-At` as strict ISO-Z and not more than 60 min in the future (same tolerance idea as existing future check); if invalid/missing ignore it. On 200/304 read `ETag` (trim, <=256 chars). On 304 require an existing cached data/body and stored ETag for that URL; update `checkedAt` and `lastFetchMs`, set status `ok`, clear error; no JSON parse and no body read.
3. **Cache envelope (`jobdedo.live.v2`).** Store `{ v: 2, savedAt, entries: { [url]: { etag, checkedAt, body } } }` or equivalent; cap to primary+fallback URLs; migration: if v2 missing, read old `jobdedo.live.v1` raw body as body with no etag (keep `CACHE_KEY` export or add new key but tests reference it — update tests). Validate cached body with `parseLive` as before. Never send one endpoint's ETag to the other.
4. **Store state/deps.** Extend `LiveState` with `checkedAt: string | null` (or `checkedAtMs`) and `endpoint: "primary" | "fallback" | null` (keep `origin`, `status`, `lastFetchMs`, `error`). Initial bundled seed has `checkedAt: state.data.generatedAt` (null for seed). `fetchImpl`, `url`, `fallbackUrl` deps remain for tests. Primary failure (network/HTTP non-2xx/invalid JSON/oversize/304-without-cache) tries fallback once with fallback's own ETag; if fallback succeeds set `endpoint:"fallback"` and `checkedAt` from fallback header or body generatedAt; if both fail keep current data, emit error. On primary success set `endpoint:"primary"`. Newest-wins: accept a 200 only if `parseLive` is valid and `stamp(parsed) >= stamp(current data)`; if the network returns an older body, keep the newer current data and its `checkedAt`/origin (clear the network error but do not claim newer content arrived), and cover this in tests. For 304 use the stored body from that exact URL and update `checkedAt`.
5. **Freshness function.** Change `freshness(checkedAt, nowMs)` to use effective checkedAt (fallback to `data.generatedAt` for bundled/legacy). New thresholds given fast lane + hourly fallback: `fresh <= 15 min`, `delayed <= 60 min`, `stale > 60 min`, no timestamp -> unknown. Export `freshness` signature in a backwards-compatible way or update tests/callers; document thresholds. `useLiveData` returns `{...state, checkedAt, freshness, refresh}` with `freshness = freshness(state.checkedAt ?? state.data.generatedAt, nowMs)`.
6. **Polling.** `VISIBLE_POLL_MS = 60_000`, `HIDDEN_POLL_MS = 300_000`. First mount refresh immediately. On interval tick: if document visible, call refresh every tick (store's inflight guard prevents overlap); if hidden, refresh only if `Date.now() - (state.lastFetchMs ?? 0) >= HIDDEN_POLL_MS`. On `visibilitychange` -> visible: refresh immediately if last fetch >30 s ago (or none). Do not poll when hidden except the 5-min heartbeat; cleanup listeners? Module singleton lives for app lifetime, but tests should allow creating stores without starting timers. Polling starts from `useLiveData` as today.
7. **Fallback/freshness UI:** `FreshnessChip` (section 4.4) uses `checkedAt`; if `endpoint === "fallback"` or `origin === "bundled"/"cache"` while status error, show fallback/saved wording. All labels must still be derived only from publisher timestamps; never show "checked just now" merely because a fetch attempt failed.

### 4.3 `website/src/lib/curated.ts` and `data.ts`

- Apply the same conditional-GET/cache/304/fallback design to curated:
  - Add ETag per URL + checkedAt/envelope cache `jobdedo.curated.v3` (or v2) storing `{etag, checkedAt, body}`; validate cached/200 body with `parseCurated` as today; 200 size cap 1.8 MB measured as UTF-8 encoded bytes (align with Worker max); fallback URL uses its own ETag and checkedAt = body `generatedAt`.
  - Expose `checkedAt` and `endpoint` in `CuratedState`; do not treat fallback body generatedAt as fresh pipeline liveness — same rules as live.
  - Poll: `CURATED_POLL_MS = 5 * 60_000` visible, hidden 15 min; immediate refresh on mount; visibility refresh if >30 s and visible; keep `syncDay()` minute timer for IST date rollover. Budget-safe rationale: live gives immediate notice visibility; curated/calendar/board updates within 5 min of the enrichment/full publish, and total Worker requests per visible tab are ~1,440 + 288/day. (If product later wants curated every 60 s, account for 100k/day cap first.)
- `website/src/lib/data.ts`: wiring only — `getCuratedStore` reads `VITE_CURATED_DATA_URL`, passes Worker URL as primary and `DEFAULT_CURATED_URL` as fallback; no store singleton/timer duplication. Keep exported module variables synced via `onUpdate`.
- Tests in `website/src/lib/live.test.ts` / `curated.test.ts` (vitest) to add:
  - 200 response caches body + ETag; subsequent request sends `If-None-Match`; 304 with updated `X-JobDedo-Checked-At` keeps body, sets status ok, updates checkedAt/freshness, does not call JSON parse; future/invalid checkedAt rejected.
  - Primary non-ok/timeout/invalid JSON falls back to GitHub Pages URL; fallback 304 uses fallback ETag; error keeps existing data/checkedAt; ETags are not sent across endpoints.
  - Freshness thresholds (fresh <=15, delayed <=60, stale >60, unknown); `FreshnessChip` displays checkedAt/fallback text; polling uses visible/hidden intervals (use fake timers or test exported constants/helper).
  - Curated: 304/cache validation, size cap, fallback, checkedAt.

### 4.4 `website/src/components/Fresh.tsx`

- `useLiveData()` now supplies `checkedAt`-based `freshness`. Keep `relativeTime`/IST formatting. Suggested text:
  - fresh: `Live data · checked ${freshness.label}`
  - delayed: `Updates delayed · last checked ${freshness.label}`
  - stale: `Updates paused · last checked ${freshness.label}`
  - unknown: `Automatic updates starting soon`
  - If `status === "error" && origin !== "network"` append ` · showing saved data`; if `endpoint === "fallback"` show ` · backup source` (once data is shown) so operators/users can tell fallback is active.
- `title` may include source endpoint; never leak secrets (only base URL labels).

### 4.5 Website acceptance and rollout

- `cd website && npm ci && npm run lint && npm test && npm run build` must pass.
- Verify in browser DevTools Network: first `GET /v1/live` 200 with ETag/checkedAt; next visible minute 304 (empty response), FreshnessChip updates relative time without download; live change arrives within about one poll; curated within about 5 min.
- Block the Worker domain in DevTools/network: site falls back to GitHub Pages, keeps rendering, shows delayed/backup state honestly; restore.
- Deploy the rebuilt static site after Worker is seeded (otherwise site shows 404/fallback until bootstrap; fallback protects).

## 5. Android implementation (primary target, Play Store release)

Android is the main consumer of this pipeline. Existing code already has Room, `FeedIngestor`, `JobAlertRepository`, `ThemePreferences`, `JobScheduler`-based `BackgroundFeedSyncService`, and a foreground scan in `JobAlertViewModel`. The change is: **WorkManager periodic remote-feed-only sync + immediate foreground remote sync, with persisted ETag/304 and a GitHub Pages static fallback.** Do not add FCM, WebSockets, foreground services, exact alarms, or on-device scraping in the periodic path.

### 5.1 Gradle/version catalog and manifest

- `android-app/gradle/libs.versions.toml`: add a WorkManager 2.x version, e.g. `work = "2.10.1"` (choose the latest stable 2.x that resolves with this project's compileSdk 36/AGP 9.1.1 during implementation; do not use alpha/beta), and:
  ```toml
  androidx-work-runtime-ktx = { group = "androidx.work", name = "work-runtime-ktx", version.ref = "work" }
  ```
  Add `implementation(libs.androidx.work.runtime.ktx)` in `android-app/app/build.gradle.kts`.
- Optional pure-JVM tests: add `junit = "4.13.2"` and `testImplementation("junit:junit:4.13.2")` only if writing pure-helper unit tests. Do not add Robolectric/Mockito just for this feature.
- `AndroidManifest.xml`: keep `INTERNET` and `ACCESS_NETWORK_STATE`; remove the `<service android:name="com.example.notify.BackgroundFeedSyncService" ...>` entry (WorkManager uses its own initializer/provider). Do not add foreground-service or exact-alarm permissions.
- Retire `BackgroundFeedSyncService.kt` (delete after removing the manifest entry/imports). On app start, cancel any legacy `JobScheduler` job id `7401` so users updating from the old app do not keep doing hourly on-device scraping; WorkManager will schedule the new job.

### 5.2 Feed URL configuration and bundled/fallback assets

- Add Gradle properties to `android-app/app/build.gradle.kts` (values from env/Gradle properties, never hardcoded real URLs):
  ```kotlin
  val feedUrl = (project.findProperty("JOBDEDO_FEED_URL") as String?)
      ?.trim().orEmpty().ifBlank { "https://REPLACE_ME.workers.dev/v1/android-feed" }
  val fallbackFeedUrl = (project.findProperty("JOBDEDO_FEED_FALLBACK_URL") as String?)
      ?.trim().orEmpty().ifBlank { "https://thezomibiefapper.github.io/JobDedo/android-feed.json" }
  // escape quotes/backslashes when writing buildConfigField
  defaultConfig {
      buildConfigField("String", "FEED_URL", "\"${feedUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
      buildConfigField("String", "FEED_FALLBACK_URL", "\"${fallbackFeedUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
      // bump versionCode/versionName for the Play release, e.g. 2 / "1.1.0"
  }
  ```
  Document `JOBDEDO_FEED_URL` and `JOBDEDO_FEED_FALLBACK_URL` in `android-app/README.md`/`.env.example` as build-time values. Add a release guard task or CI check that fails if `BuildConfig.FEED_URL` still contains `REPLACE_ME` in a release build. Never commit a real keystore.
- `ThemePreferences.kt`: replace the hardcoded `DEFAULT_REMOTE_CATALOG_URL` constant with `BuildConfig.FEED_URL` and add `DEFAULT_FALLBACK_CATALOG_URL = BuildConfig.FEED_FALLBACK_URL` (import `com.example.BuildConfig`). Keep user-override preference `remote_json_catalog_url` behavior; default is Worker feed for fresh installs/new version.
- Add persisted ETag/checkedAt cache keyed by URL in DataStore (e.g. one string key `feed_etag_cache_json`, bounded to <=4 URLs):
  ```kotlin
  suspend fun getFeedCache(url: String): Pair<String?, String?>   // etag, checkedAt
  suspend fun putFeedCache(url: String, etag: String?, checkedAt: String?)
  ```
  Parse/store JSON `{"<url>":{"etag":"...","checkedAt":"..."}}` with `org.json`; ignore corrupt JSON and clear it. Never send one URL's ETag to another URL.
- Bundled offline asset: add `android-app/app/src/main/assets/android_feed.json` built from the same `build_android_feed` output. `ingestBundledFeed(context)` reads `android_feed.json` first and falls back to existing `news_feed.json` for older bundles. Update `FeedIngestor.ingestBundledNewsFeed` (rename or keep function name for minimal churn) to call `ingestJsonCatalogPayload(..., sourceName = "Verified Exam Feed")`. `run_snapshot` copies `_data/android-feed.json` to this asset; keep updating `news_feed.json` for old app versions.
- Fallback URL is the GitHub Pages `android-feed.json` (data branch, refreshed by the full lane; the Worker full cron runs hourly, while the GitHub fallback schedule runs every 3 hours when Worker cron is unavailable). Static raw GitHub `news_feed.json` remains for old app versions only.

### 5.3 `FeedIngestor.kt` changes

Keep existing DB model/tables; no Room migration is required for feed sync. Inspect current methods (`scanEnabledFeeds`, `fetchStaticJsonCatalog`, `ingestJsonCatalogPayload`, `ingestCandidate`, `parseFeedDate`, `ALL_OFFICIAL_DOMAINS_CSV`) and make these targeted changes:

1. **New remote-only API** in `FeedIngestor`:
   ```kotlin
   sealed class CatalogSyncResult {
       data class Updated(val seen: Int, val added: Int, val etag: String?, val checkedAt: String?) : CatalogSyncResult()
       data class NotModified(val etag: String?, val checkedAt: String?) : CatalogSyncResult()
   }
   suspend fun syncRemoteCatalog(url: String, ifNoneMatch: String?): CatalogSyncResult =
       withContext(Dispatchers.IO) { ... }
   ```
   - Build `Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "JobDedo-Android/${BuildConfig.VERSION_NAME}")`; add `If-None-Match` only when `ifNoneMatch` nonblank (<=256 chars).
   - Use the existing OkHttp client timeouts or a shared client in companion; wrap `execute().use`.
   - `code == 304`: do not read body/parse; return `NotModified(response.header("ETag") ?: ifNoneMatch, validCheckedAt(response.header("X-JobDedo-Checked-At")))`; insert one `ScanRunEntity(sourceId="android-feed" or "static-json", status="ok", httpStatus=304, itemsSeen=0, itemsNew=0, error=null)`.
   - `code !in 200..299`: insert failed scan run; throw `IOException("HTTP $code")` (the repository will try fallback).
   - `200`: reject declared `Content-Length > 2_000_000`; read body bounded to <= 2,000,000 bytes (stream loop, not `string().take(...)` which reads the whole body). Parse/validate JSON; require root object, `schemaVersion == 1`, `items` JSONArray with length <= 600; malformed/invalid -> throw `IOException("invalid android feed")` without updating ETag/DB. Call `ingestJsonCatalogPayload` and only after successful ingest return `Updated(seen, added, etag, checkedAt)` so ETag is persisted only for a fully accepted payload. Update/insert successful `ScanRunEntity`.
   - Remove the in-memory-only `lastStaticJsonEtag` dependency for the new path; keep legacy `scanEnabledFeeds`/`fetchStaticJsonCatalog` untouched for optional manual full scan if desired, but do not call it from periodic/foreground workflows.
2. **Payload parsing (`ingestJsonCatalogPayload`)**:
   - Validate root shape as above (add a pure helper returning parsed data or throwing, to keep ETag persistence safe). Skip items with blank title/URL; skip `verificationStatus.equals("UNVERIFIED_HELD", true)`. Accept item URIs only `https://` or `http://` (reject javascript/data/file); cap URL length 2048.
   - `verificationStatus == "OFFICIAL_SOURCE"` is pre-verified; `TRIPLE_VERIFIED`/`DOUBLE_VERIFIED` remain pre-verified; set `isPreVerified` for all three.
   - Wire `kind` mapping:
     ```kotlin
     val wireKind = obj.optCleanString("kind")?.lowercase(Locale.ROOT)
     val kindOverride = when (wireKind) {
         "job", "exam", "admit_card", "result", "answer_key", "corrigendum" -> wireKind
         else -> null   // notification/other/unknown -> let ExamNormalizer.classifyKind decide
     }
     ```
   - `category`: pass `listOfNotNull(category)`; for official items category is `"Official Notice"`. Do not pass `family_id` unless present (our feed does not set it for official notices, so `identifyFamilyAndPaper(title, "android-feed" or source_id)` derives the family from the title; do not set familyId=sourceId).
   - `summary`: use item `summary` or existing fallback; include conducting body/category/verification only if summary absent so official summaries stay clean.
   - `published_at`: parse `published_at`/`publishedAt`/`checkedAt` as today with `parseFeedDate`; ensure `YYYY-MM-DD` works (it does via `LocalDate.parse(trimmed.take(10))`). Do not crash on weird values; null is fine.
   - `dates[]`: read `stage`, `date` (or `event_date`), `confidence`, `note`; create `ExtractedDate(stage,eventDate,note,needsReview = confidence != "official")`; skip invalid dates. Existing `ingestCandidate` hardcodes `confidence = if (isOfficialSource) "official" else "reported"` and sets `needsReview = ed.needsReview || !isOfficialSource`. Change the mapping so structured dates keep their own confidence (`official`/`reported`/`expected`): source trust and date certainty are different things. In particular, a `reported`/`expected` date from an official notice must remain `needsReview = true` in `NoticeDateEntity` (both new-insert and update paths), while an explicit `official` date can be treated as verified. Keep existing extraction by `ExamNormalizer.extractDatesAndStages` only when `candidate.structuredDates` is empty.
   - Meta fields: `vacancies`, `qualification`, `advt_no`, `location`, `application_mode`, `salary_hint`, `age_limit_hint` mapped to existing overrides.
   - Official items must be accepted even when title is `admit_card`/`result`/`answer_key` (existing firewall would drop non-official ones): change the gate in `ingestCandidate` from `if (!isOfficialSource && !isRelevantJobOrExam(...))` to also trust pre-verified items: `if (!isOfficialSource && !candidate.preVerifiedOfficial && !isRelevantJobOrExam(...)) return false`. Pipeline already validates source domains and news verification; keep URL scheme checks.
   - For status: existing `status = if (isOfficialSource && (extractedDates.isNotEmpty() || candidate.preVerifiedOfficial)) "verified" else "reported"` works for official items (preVerified true) and verified news; `verifiedBy` uses `"auto:official"` for all preverified; optionally set if item_type verified_news `"auto:news"` but not necessary. Do not change Room schema.
3. **Dedupe:** existing `ingestCandidate` dedupes by canonical URL (with shallow-portal title similarity) and title similarity; retain. Because `android-feed` already dedupes official vs news by canonical URL and official items precede news, no duplicate notices expected. Ensure `ExamNormalizer.canonicalizeUrl` is used identically.
4. **Do not call `scanEnabledFeeds` from repository periodic/foreground paths.** It may remain for an explicit debug/manual deep scan, but remote feed is authoritative. No per-source RSS/HTML requests from the app in normal operation.

### 5.4 `JobAlertRepository.kt` changes

- Add a process-wide remote-sync mutex (companion object `private val remoteSyncMutex = Mutex()`) to serialize WorkManager/foreground syncs and avoid duplicate network requests.
- Add `suspend fun runRemoteFeedSync(onProgress: (String) -> Unit = {}): ScanSummary`:
  ```kotlin
  return remoteSyncMutex.withLock {
      val primary = themePreferences.getRemoteCatalogUrlOnce().trim()
      val fallback = ThemePreferences.DEFAULT_FALLBACK_CATALOG_URL.trim()
      val urls = listOf(primary, fallback).filter { it.startsWith("https://") && it.isNotBlank() }.distinct()
      var lastError: Exception? = null
      for (url in urls) {
          onProgress(if (url == primary) "Syncing live feed…" else "Trying backup feed…")
          val (etag, _) = themePreferences.getFeedCache(url)
          try {
              when (val res = ingestor.syncRemoteCatalog(url, etag)) {
                  is CatalogSyncResult.NotModified -> {
                      themePreferences.putFeedCache(url, res.etag ?: etag, res.checkedAt)
                      val label = "Up to date · ${IstTime.formatScanTime()}"
                      themePreferences.setLastScanLabel(label)
                      return@withLock ScanSummary(1, 1, 0, 0, IstTime.formatScanTime())
                  }
                  is CatalogSyncResult.Updated -> {
                      themePreferences.putFeedCache(url, res.etag, res.checkedAt)
                      val label = "Synced · ${IstTime.formatScanTime()}"
                      themePreferences.setLastScanLabel(label)
                      return@withLock ScanSummary(1, 1, res.seen, res.added, IstTime.formatScanTime())
                  }
              }
          } catch (e: CancellationException) { throw e }
          catch (e: Exception) { lastError = e; /* log via Log.w, no token */ }
      }
      throw lastError ?: IOException("No feed URL configured")
  }
  ```
  - If the primary succeeds, do not touch fallback. If primary fails (network/timeout/non-2xx/invalid body), try fallback with fallback's own cached ETag. If both fail, throw so WorkManager retries and foreground/UI shows an honest error; existing Room data remains.
  - `ScanSummary` remains existing fields; `sourcesChecked=1`, `sourcesSucceeded=1` for a successful primary or fallback sync (for UI simplicity); `itemsSeen`/`itemsNew` from payload. Update `JobAlertViewModel` wording to "Feed synced · X new notices (Y seen)" instead of "Checked N feeds".
  - `runLiveFeedScan(...)` becomes remote-only: call `runRemoteFeedSync` (do not call `ingestor.scanEnabledFeeds`). Both foreground/manual and WorkManager use the same remote path. If a future debug deep scan is kept, give it a separate name and never schedule it.
  - `ensureSeeded()` stays local-only; its bundled ingest should use `android_feed.json` via updated ingestor. WorkManager may call `ensureSeeded()` before remote sync (it is local and cheap; optionally make bundled ingest run only if DB empty to avoid parsing asset every 15 min — recommended: check a first-run flag or skip bundled ingest when `dao` already has notices).
- `FeedIngestor` constructor currently only takes `dao`; it will need `BuildConfig.VERSION_NAME` (accessible without context) and maybe no context. Keep constructor signature to minimize churn.

### 5.5 WorkManager worker and scheduling

Create e.g. `android-app/app/src/main/java/com/example/notify/FeedSyncWorker.kt` and `FeedSyncScheduler.kt`:

```kotlin
class FeedSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val repo = JobAlertRepository(applicationContext)
            runCatching { repo.ensureSeeded() }
            repo.runRemoteFeedSync()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FeedSyncWorker", "remote feed sync failed (attempt ${runAttemptCount + 1})")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

object FeedSyncScheduler {
    const val WORK_NAME = "jobdedo-feed-sync-v1"
    private const val LEGACY_JOB_ID = 7401
    fun schedulePeriodicSync(context: Context) {
        runCatching {
            (context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler)?.cancel(LEGACY_JOB_ID)
        }
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val request = PeriodicWorkRequestBuilder<FeedSyncWorker>(15, TimeUnit.MINUTES, 5, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
```
- 15 min repeat is WorkManager's minimum; 5 min flex; network `CONNECTED`; no battery-not-low constraint (we want freshness; exponential backoff 30 s on retry). Use unique periodic work `UPDATE` so app upgrades adjust constraints without duplicates. No initial delay needed. WorkManager auto-initializes via its startup provider; no custom `Application` needed.
- `MainActivity.onCreate` replaces `BackgroundFeedSyncService.schedulePeriodicSync(this)` with `FeedSyncScheduler.schedulePeriodicSync(this)`. Keep repository/viewModel construction. Make `viewModel` a property for lifecycle use.
- `MainActivity.onStart()` calls `viewModel.refreshRemoteFeedOnForeground()` (after `super.onStart()`). `JobAlertViewModel`:
  - `init` continues `repository.ensureSeeded()` then calls remote sync quietly (not full scraping).
  - `refreshRemoteFeedOnForeground()`: if a sync is already running return; if less than 30 s since this ViewModel's last remote sync attempt return; otherwise launch a quiet remote sync on `Dispatchers.IO` without toasts (only update `lastScanLabel` via DataStore; update error state silently or log). Opening the app after being backgrounded/killed triggers immediate sync (within first frame / network round-trip), satisfying "immediate on foreground refresh".
  - Existing manual `runLiveFeedScan()` button: call remote sync with the existing scanning indicator/toast; use `try/finally` to reset `_isScanning`. Refactor shared helper so foreground quiet sync and manual sync do not run concurrently (`_isScanning` guard or repository mutex).
- WorkManager limitations to document in code/README/Play listing: periodic work is inexact under Doze/App Standby and OEM battery managers; force-stopping the app blocks work until next launch; if the user denies background data, sync waits; foreground open/refresh is immediate. Do not promise real-time notification delivery.
- Existing `ReminderAlarmReceiver`/watch reminders remain unchanged; WorkManager sync only updates the notice database (users' saved watches/alerts logic untouched). This feature does not add push notifications.

### 5.6 Play Store release checklist (Android is the main deliverable)

Do these before rollout; they are release gates, not optional polish:
1. **Version:** bump `versionCode` (e.g. 1 -> 2) and `versionName` (e.g. `"1.0.0"` -> `"1.1.0"`) in `android-app/app/build.gradle.kts`.
2. **Release signing (current blocker):** the repo currently signs `release` with `debug.keystore` and hardcoded passwords. For Play, configure a real upload keystore via env/Gradle properties (`JOBDEDO_KEYSTORE_FILE`, `JOBDEDO_KEYSTORE_PASSWORD`, `JOBDEDO_KEY_ALIAS`, `JOBDEDO_KEY_PASSWORD`) or CI secret decoded outside git; never commit the keystore/passwords. Make the release build fail clearly if required signing properties are missing rather than silently using debug. Enroll in Play App Signing as appropriate.
3. **Feed URL guard:** release build must reject `REPLACE_ME`/`YOUR_WORKER` placeholders and must use `https://` for primary and fallback. Verify `BuildConfig.FEED_URL` points at `/v1/android-feed` and fallback at GitHub Pages `android-feed.json`.
4. **Play policy/data safety:** no new dangerous permissions, no foreground service, no exact alarm, no FCM. Background network sync via WorkManager is allowed; disclose background data use/network access as required, update privacy policy if it mentions data sources/endpoints. Confirm no secrets in the APK/AAB (feed URLs and ETags are public; ingest secret never goes into Android).
5. **Build & test:** `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` and `./gradlew :app:bundleRelease` (with signing env). Upload the AAB to Google Play Internal Testing first. Do a staged rollout only after internal testers verify foreground and background sync. Existing users need this update for fast delivery; old versions remain on the old hourly path.
6. **Device checks:** install from Internal Testing (not just adb debug), open app, verify foreground sync; background the app, trigger a staging feed change, wait for periodic sync under normal and Doze conditions; check battery/Play pre-launch report; verify no ANR/crash; `adb shell dumpsys jobscheduler | grep -i -A8 "com.aistudio.jobalert.xmqkvr"` shows the WorkManager job; `adb logcat -s FeedSyncWorker` shows sync attempts. Do not interpret Doze deferral as a bug; document it.
7. **Rollback plan:** halt rollout in Play Console if issues; the previous version continues to work with the old hourly fallback. Server-side, revert website build env or Worker routing independently without requiring an app update.

### 5.7 Android tests to add

- Pure unit tests (JUnit, optional small extraction) for wire-kind mapping, URL validation/canonicalization assumptions, `validCheckedAt` ISO parsing, and feed JSON validation failure cases if you extract parsing helpers that do not require Android runtime.
- Instrumented/manual test list in `android-app/README.md` or a test plan: ETag cached per URL; primary 304 path does not parse body/does not touch DB; primary failure falls back; both fail leaves DB intact and returns retry; fallback 304 works; bundled `android_feed.json` seeds official + news; old `news_feed.json` still accepted; WorkManager worker remote-only makes zero RSS/HTML requests (assert via OkHttp logs or test interceptor); foreground refresh debounced <30 s; legacy JobScheduler job 7401 canceled on upgrade.
- If the repo's existing Firebase/Google Services setup blocks local builds without `google-services.json`, do not modify Firebase as part of this task; document the local prerequisite and build in CI/internal pipeline with the existing team-provided config. Do not commit `google-services.json`.

## 6. Monitoring, operations, backups, rollback and quota guards

Everything in this section must also be $0/month: GitHub Issues/Actions, Cloudflare's free dashboard, D1 SQL through Wrangler, and Play Console. Do not add paid log drains, paid uptime monitors, analytics SDKs, or per-request telemetry against the Worker.

### 6.1 Signals and normal ranges

| Signal | Where to see it (free) | Normal | Investigate when | First action |
|---|---|---|---|---|
| Worker availability + D1 query | `GET /health` (watchdog below) | 200 `{ok:true}` | non-200, timeout, invalid JSON | Check `wrangler tail`, D1 binding/database id, Cloudflare status |
| `live`, `android-feed` heartbeat | `checkedAt` in `/v1/manifest` | advances on every fast/enrich/full run; normally ≤ 15 min old | > 35 min old | Check Worker cron/PAT, GitHub Actions, `ingest_runs` |
| `curated` heartbeat | `/v1/manifest` | advances on every enrich/full run; normally ≤ 15 min old | > 65 min old | Check enrich workflow runs, `enrich` errors, curated gates |
| `news` heartbeat | `/v1/manifest` | advances hourly via full lane; normally ≤ 70 min old | > 100 min old | Check full workflow, news verification failures, PAT |
| Snapshot sizes | `/v1/manifest` `size` | well below 1,800,000 bytes | approaching 1.8 MB or upload 413 | Inspect caps/dedupe; never silently truncate a valid feed |
| Ingest results | `ingest_runs` (SQL below) | mostly `ok_unchanged`, some `ok_updated`/`ok_inserted` | repeated `conflict`, `rejected`, or no successful result per snapshot | Read pipeline report; do not disable locking |
| Worker traffic/quota | Cloudflare dashboard → Workers metrics (free) | well under 100k requests/day | trend > 70% of daily allowance | Lower poll cadence via website deploy; review Android sync frequency for next release |
| D1 usage | Cloudflare dashboard → D1 metrics (free) | < 5M rows read/day, < 100k rows written/day, < 500 MB | trend > 70% or storage growing sharply | Check for request loops, duplicate clients, audit-row growth |
| Actions health | GitHub Actions run list + `data-refresh` issue | runs finish in budget; no repeated failures | repeated failures, long queues, many 409s | Read run summary/report; use manual `workflow_dispatch`; fix root cause |
| On-device sync | Android last-scan label, `ScanRunEntity`, logcat tag `FeedSyncWorker`, Play Console Android vitals | foreground sync immediate; periodic sync opportunistically every 15–40 min | crashes/ANRs, no sync at all, both endpoints failing | Follow section 5.7; workers may be deferred by Doze/OEM, but should not crash |

`checkedAt` is the Worker's publish/heartbeat time and IS reported in `/v1/manifest`; `generatedAt` can legitimately remain old when only a heartbeat occurred. Do not alert on an old body `generatedAt` if `checkedAt` is advancing.

Important distinction: if the Worker cron handler or `GITHUB_DISPATCH_TOKEN` breaks while the Worker itself is healthy, GitHub `schedule` fallbacks still run and publish to the Worker (fast every 15 min, enrich every 30 min, full every 3 hours). `/health` and heartbeats can therefore look partly healthy while enrichment/full work is late. Check both the workflow's trigger source and the token-expiry variable.

### 6.2 Zero-cost watchdog workflow

Add a small stdlib-only `scripts/ci/watchdog_check.py` and `.github/workflows/watchdog.yml` (optional before cutover, required for production operation). It uses requests to the public Worker and GitHub API only; it writes a short Markdown report to `_report/watchdog.md` and exits `0` (healthy) or `4` (needs attention). Do not call `/v1/live` or other bodies from the watchdog; `/v1/manifest` is enough and costs almost no Worker CPU.

Checks in `watchdog_check.py` (all thresholds are named constants; adjust only with a documented reason):

1. `JOBDEDO_WORKER_URL` is set and `https://`; `GET /health` with 10 s timeout returns 200 `{ok:true, service:"jobdedo-data"}`.
2. `GET /v1/manifest` returns all four names (`live`, `curated`, `news`, `android-feed`), each with valid `etag`, `checkedAt`, `size <= 1_800_000`, `etag` matching `^"[0-9a-f]{64}"$`.
3. Ages from `checkedAt` (UTC): `live`/`android-feed <= 35 min`, `curated <= 65 min`, `news <= 100 min`. These tolerances sit beyond normal cadence so schedule jitter does not page, but catch a dead lane.
4. `GITHUB_DISPATCH_TOKEN_EXPIRES_AT` repo variable is present as `YYYY-MM-DD`; fail if missing/expired or if it expires within 14 days (rotation reminder). This variable is not a secret.
5. **Worker-trigger check (recommended, 2 extra GitHub API calls):** read recent runs for `fast-watch.yml` using `https://api.github.com/repos/$GITHUB_REPOSITORY/actions/workflows/fast-watch.yml/runs?per_page=10` (the script reads `GITHUB_REPOSITORY`, not a hardcoded slug) with the workflow's `github.token` and `permissions: actions: read`. If there are at least 4 runs in the last 2 hours and none has `event == "workflow_dispatch"`, flag that Worker cron or the dispatch PAT is not triggering runs. Do not fail on a single GitHub API error; put an "unknown" line in the report instead.
6. Report the four snapshot timestamps/sizes, token expiry days remaining, and recent dispatch status. Never print the Worker URL secret (there is none) or any token; `gh` uses `GH_TOKEN` from the environment.

Extend `scripts/ci/notify_issue.sh` minimally so the watchdog owns a separate issue and never closes the full-refresh issue:
- Read `ISSUE_LABEL="${ISSUE_LABEL:-data-refresh}"`, `ISSUE_TITLE="${ISSUE_TITLE:-Data refresh needs attention}"`.
- Add case `4) echo "${ISSUE_MESSAGE:-The delivery watchdog found a stale or unreachable snapshot.}" ;;`.
- Keep throttling comments to every 6th UTC hour and close only the issue matching `ISSUE_LABEL` when `CODE=0`.
- Watchdog calls it with `CODE=4`, `ISSUE_LABEL=delivery-watchdog`, `ISSUE_TITLE="Delivery snapshots need attention"`, `ISSUE_MESSAGE="..."`, `REPORT_FILE=_report/watchdog.md`; on success `CODE=0` with the same label/title closes only that issue. (Full refresh keeps the defaults.)

`.github/workflows/watchdog.yml`:

```yaml
name: Delivery watchdog
on:
  schedule:
    - cron: "*/30 * * * *"
  workflow_dispatch:
permissions:
  contents: read
  issues: write
  actions: read
concurrency:
  group: jobdedo-watchdog
  cancel-in-progress: false
jobs:
  watchdog:
    runs-on: ubuntu-24.04
    timeout-minutes: 5
    steps:
      - uses: actions/checkout@d23441a48e516b6c34aea4fa41551a30e30af803 # v6.1.0
      - uses: actions/setup-python@a309ff8b426b58ec0e2a45f0f869d46889d02405 # v6.2.0
        with: { python-version: "3.12" }
      - name: Check snapshots and token expiry
        id: check
        env:
          JOBDEDO_WORKER_URL: ${{ vars.JOBDEDO_WORKER_URL }}
          GITHUB_DISPATCH_TOKEN_EXPIRES_AT: ${{ vars.GITHUB_DISPATCH_TOKEN_EXPIRES_AT }}
          GH_TOKEN: ${{ github.token }}
        run: |
          set +e
          mkdir -p _report
          python scripts/ci/watchdog_check.py > _report/watchdog.md
          rc=$?
          echo "code=$rc" >> "$GITHUB_OUTPUT"
          cat _report/watchdog.md
      - name: Mirror watchdog health into its own issue
        if: always()
        env:
          GH_TOKEN: ${{ github.token }}
          CODE: ${{ steps.check.outputs.code }}
          REPORT_FILE: _report/watchdog.md
          ISSUE_LABEL: delivery-watchdog
          ISSUE_TITLE: Delivery snapshots need attention
          ISSUE_MESSAGE: The zero-cost delivery watchdog found a stale, unreachable, or soon-expiring snapshot/token condition.
        run: bash scripts/ci/notify_issue.sh
      - name: Fail the watchdog run when attention is needed
        if: steps.check.outputs.code != '0'
        run: exit 1
```

Because GitHub `schedule` can be delayed and is disabled after 60 days without repository activity, the watchdog is a safety net, not the primary trigger. Keep the repo active (pushes/workflow runs count as activity if they occur; check GitHub's current inactivity policy at rollout). A manual `workflow_dispatch` of `Delivery watchdog` verifies it immediately.

### 6.3 Routine operations (first two weeks, then weekly)

**Daily during canary/first two weeks**
- Open the GitHub Issues list: `data-refresh` issue means a full/enrich/publish failure or hold; `delivery-watchdog` means stale snapshots/token expiry/Worker health.
- Check Cloudflare dashboard Worker requests, errors, CPU time, and D1 reads/writes/storage. Record the number in the rollout log so a request-budget trend is visible before the 100k cap.
- Open the website in DevTools → Network once and confirm primary responses are 200 then 304 with empty bodies, `X-JobDedo-Checked-At` advancing.
- Check Play Console → Internal testing feedback and Android vitals once the AAB is installed.

**Weekly / before risky changes**
- Run the read-only audit queries against remote D1 (these use Wrangler locally; no Worker request cost):

```bash
cd cloudflare-worker
npx wrangler d1 execute jobdedo-data --remote --command \
  "SELECT name, etag, content_hash, generated_at, checked_at, size, updated_at FROM snapshots ORDER BY name;"
npx wrangler d1 execute jobdedo-data --remote --command \
  "SELECT name, result, COUNT(*) AS n FROM ingest_runs WHERE created_at >= strftime('%Y-%m-%dT%H:%M:%SZ','now','-1 day') GROUP BY name, result ORDER BY n DESC;"
npx wrangler d1 execute jobdedo-data --remote --command \
  "SELECT id, name, result, etag, base_etag, bytes, created_at FROM ingest_runs ORDER BY id DESC LIMIT 30;"
```

- Review `/v1/live` source rows (or the Sources page) for newly failing/paused sources. Source remediation is Appendix A, not a reason to disable the pipeline or bypass a site.
- Check `GITHUB_DISPATCH_TOKEN_EXPIRES_AT`; rotate before the 14-day window. Keep a calendar reminder independent of the watchdog.
- Check GitHub Actions storage/artifacts: refresh reports are retained 7 days; remove any temporary fixture branch/artifact that contains test data. Do not upload `_worker_state.json` or other temporary workspace files as artifacts (it contains no secret, only public ETags, but keeping artifacts small and clean matters on the free plan).

**Audit-row growth:** normal traffic writes roughly 1,000–1,300 `ingest_runs` rows/day: fast 288 runs × 2 snapshots = 576, enrich 144 × 3 = 432, full 24 × 4 = 96, plus conflict/fallback rows. At ~150–250 bytes/row plus SQLite overhead that is roughly 70–120 MB/year, still inside the 500 MB per-database cap, but not negligible—monitor dashboard storage quarterly. The operator may prune rows older than 90 days in a maintenance window with `npx wrangler d1 execute jobdedo-data --remote --command "DELETE FROM ingest_runs WHERE created_at < strftime('%Y-%m-%dT%H:%M:%SZ','now','-90 days');"` (keeps roughly the last 90k–120k rows). Never prune from the Worker request path and never delete `snapshots`; do not run `VACUUM` routinely.

### 6.4 Secret and token rotation runbooks

**`GITHUB_DISPATCH_TOKEN` (Worker → GitHub `workflow_dispatch`)**
1. Create the replacement fine-grained PAT first (same repo, Actions read/write, Metadata read, expiry ≤ 90 days). Do not revoke the old one yet.
2. `cd cloudflare-worker && npx wrangler secret put GITHUB_DISPATCH_TOKEN` and paste the new token.
3. Update GitHub repo variable `GITHUB_DISPATCH_TOKEN_EXPIRES_AT` to the new expiry date.
4. Watch `npx wrangler tail` and GitHub Actions for the next fast/enrich triggers: runs should show event `workflow_dispatch`. Confirm `ingest_runs` gains new `ok_unchanged`/`ok_updated` rows from those runs.
5. Revoke the old PAT in GitHub only after at least one successful Worker-dispatched fast run and one Worker-dispatched enrich (or full) run. If you cannot verify quickly, revoke anyway if the old token is near expiry; fallback schedules still run.

If the token is already expired: do not disable fallbacks. Fast fallback (`*/15`), enrich fallback (`:23,:53`), and full fallback (`41 */3`) still run and still publish to the Worker using `JOBDEDO_INGEST_SECRET`. Data continues with degraded enrichment/full latency (up to ~3 h for news/full); rotate immediately. If GitHub is also unavailable, the last Worker snapshot and GitHub Pages fallback keep serving; clients retry/keep cached data.

**`INGEST_SECRET` (GitHub Actions → Worker POST)**
1. Generate `openssl rand -hex 32`.
2. `npx wrangler secret put INGEST_SECRET` (new value).
3. Immediately update GitHub Actions secret `JOBDEDO_INGEST_SECRET` to the same value.
4. There is a short window where in-flight publishes get 401; they fail without changing snapshots and the next fast/enrich/full run succeeds. Check `/v1/manifest` heartbeats resume within ~15 min. Never commit either value; do not put it in website or Android builds.

**Leaked secret:** treat as compromised and rotate immediately. The ingest secret cannot read data (GETs are public) but can overwrite snapshots only with valid auth; after rotation old secret fails. Review `ingest_runs` for unexpected results/bytes/timestamps and compare `snapshots` with the fallback data branch. There are no per-user accounts or private data in D1—only public feeds and audit metadata.

**Lost/missing secret:** Worker returns 503 `server_misconfigured` if `INGEST_SECRET` is absent; 401 if GitHub has a different value. Fix both sides from the password manager. Do not disable auth to "make it work".

### 6.5 Backups and restore

- **GitHub** is the primary backup of code and fallback data. The `data` branch and main snapshot are ordinary Git commits; do not force-push or rewrite them. A bad Worker snapshot never touches GitHub Pages unless a separate full publish commits it; conversely, fallback data persists even if Cloudflare/D1 is lost.
- **D1 export (optional, recommended monthly and before schema/migration work):**

```bash
cd cloudflare-worker
npx wrangler d1 export jobdedo-data --remote --output "../jobdedo-d1-$(date -u +%Y%m%dT%H%M%SZ).sql"
```

Keep the export in private operator storage (it contains public snapshot text plus audit metadata, no secrets). Do not commit it to the public repo. Verify the file is non-empty and contains `CREATE TABLE`/`INSERT INTO` lines.

- **Restore/rebootstrap:**
  1. If the existing D1 is intact, restore a specific table from the export only after inspecting it (`wrangler d1 execute --file`); usually unnecessary because snapshots are reproducible.
  2. If D1 is lost or corrupted: create a fresh D1 (or new database id), apply `0001_init.sql` via `wrangler d1 migrations apply`, put the new id in `wrangler.jsonc`, redeploy and reset secrets. Then run `Refresh data` manually with `mode=live` and Worker env: `pull` sees missing snapshots, the full lane rebuilds from the `data` branch/existing sources, and `publish` inserts with no `baseEtag`. Verify manifest and endpoints.
  3. While Cloudflare is down, the website/Android fall back to GitHub Pages; do not delete the data branch or change Android fallback URLs.
- A restore is not complete until `GET /v1/manifest` lists all four snapshots, `GET /v1/android-feed` validates (Android debug sync accepts it), and the website shows primary responses again.

### 6.6 Rollback and incident playbook

| Symptom | Likely cause | Safe action |
|---|---|---|
| Website/Android shows backup/fallback data; `/health` fails | Worker deploy/D1/account/network issue | Check Cloudflare status + `wrangler tail`; redeploy last good Worker version from Cloudflare dashboard/deploy history (`wrangler deployments list` / rollback per current Wrangler docs). Do not touch D1 data unless corrupt. Clients recover automatically. |
| `/v1/*` returns 404 after deploy | Migration not applied, D1 id wrong, or not bootstrapped | Apply migration, verify `database_id`, seed via manual full run. Do not fabricate snapshots by hand. |
| `publish` exits 1 after 4 conflicts | Concurrent writers with incompatible/very long-running change, or bug in merge | Leave `data` branch fallback update intact; read conflict report; run a single manual full run; if it persists, inspect ETag/merge logic and D1 audit rows—do not remove `baseEtag` or overwrite unconditionally. |
| Publish gets 401 repeatedly | `INGEST_SECRET` mismatch | Follow rotation runbook above. Fallback commits still update. |
| Publish gets 413 / gate 2 | Snapshot exceeded 1.8 MB or validation/gate held | Do not raise caps past Worker/D1 row limit or delete notices blindly. Inspect report; wait for TTL/caps to work or fix the upstream data issue; existing snapshot stays live. |
| Enrich fails/gates curated | Document/curated validation or source issue | Previous curated remains live; fast notices still appear in Live/android-feed. Fix enrichment cause; manual full run after fix. |
| Too many Worker requests / daily cap hit | Always-on tabs or many Android installs; abnormal polling loop | Cloudflare rejects after cap; clients fall back to GitHub Pages. Reduce website poll via deploy; for Android ship higher interval update; check for client bug/fleet growth. Never add a paid plan. |
| Bad Android release | Crash/ANR/sync bug in new build | Halt rollout in Play Console (stops further updates; installed users stay on that versionCode until a higher fixed version ships—Play does not downgrade). Server-side fallback still serves old/new clients. Ship a hotfix with higher versionCode. |
| Bad website env | Wrong Worker URL or bad deploy | In host settings change `VITE_LIVE_DATA_URL`/`VITE_CURATED_DATA_URL` back to GitHub Pages URLs (or unset) and redeploy; no Cloudflare changes required. |
| Need emergency stop of publishing | Bad release/runaway workflow | Set repo variables `FAST_WATCH_ENABLED=false`, `ENRICH_ENABLED=false`, `REFRESH_ENABLED=false`, `SNAPSHOT_ENABLED=false`, and/or remove Worker `triggers.crons` and redeploy. Last good Worker snapshots keep serving; static fallback remains. Fix before re-enabling. |
| Cron dispatch broken while Worker healthy | Expired/missing PAT, cron misconfig | Fallback schedules keep publishing; rotate PAT, confirm cron strings match `src/index.ts`, check `wrangler tail`. |

**Quota guard rules (hard):**
- Never add a Worker endpoint that triggers GitHub Actions, a per-request source fetch, a health/analytics ping, or JSON parsing/hashing of snapshot bodies. The Worker stays a D1 read/write proxy + cron dispatcher.
- Keep `MAX_SNAPSHOT_BYTES = 1_800_000` in Python, Worker body cap 1,800,000, and website curated/live byte caps ≤ 1.8 MB. Every cap check measures **UTF-8 encoded bytes**, not code points/characters: Python `len(s.encode("utf-8"))`, JS/TS `new TextEncoder().encode(s).byteLength`, Worker `TextEncoder`, Kotlin `body.toByteArray(Charsets.UTF_8).size` or the streamed byte count. `pipeline.outputs.MAX_CURATED_BYTES` (currently 2,000,000) must be lowered to 1,800,000 or the encoded snapshot-size validator must run in every lane before publish; a 2 MB curated body that passes validation will get 413 from the Worker. Prefer lowering the curated cap to 1,800,000, measuring encoded bytes, and updating tests/fixtures.
- Keep request intervals exactly as specified: website live 60 s visible / 5 min hidden, curated 5 min visible / 15 min hidden; Android Worker interval 15 min (WorkManager minimum), no extra polling inside the Worker sync path, foreground sync debounced 30 s. Any increase in frequency requires explicit quota math and an update to this guide.
- `304` responses still count against the 100k request cap. ETag only saves bandwidth/CPU/parse cost, not request count.

## 7. Ordered rollout runbook and acceptance tests

Do the phases in order. Try not to enable Worker crons, switch the website env, or submit the Play AAB until the preceding gate passes. The existing hourly pipeline, `data` branch, website, and Android builds must remain working throughout; every phase below is reversible without a paid resource.

**Android remains the primary release target.** Website cutover is phased before the Android Play rollout only because the Android release must point at a verified production Worker and fallback URL; the website is the secondary, synchronized consumer, not the main deliverable. Do not let website work delay or replace the Android Play Store gates in sections 5.6 and 7.6.

### 7.1 Phase 0 — Implement and verify locally/CI

1. Implement all code/files listed in Appendix D on a branch, keeping `extras/cloudflare-backend.patch` untouched (it is rejected prior art, not a base).
2. Run the non-network checks that match CI:
   ```bash
   python -m pip install -r scripts/requirements-dev.txt
   python -m pytest scripts/tests -q
   bash -n scripts/ci/*.sh
   cd cloudflare-worker && npm ci && npm test && npx wrangler deploy --dry-run --outdir dist
   cd ../website && npm ci && npm run lint && npm test && npm run build
   cd ../android-app && ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
   ```
   If the Android build needs the pre-existing team `google-services.json`, use the team's local/CI setup; do not commit it and do not modify Firebase as part of this work. Record any command that cannot run locally and make CI enforce it.
3. Run `bash scripts/ci/secret_scan.sh` or the CI secret check; confirm no real/placeholder-looking secrets or keystores were introduced and `.dev.vars`, `_data/`, `_report/`, `_worker_state.json`, `wrangler.staging.jsonc`, `*.jks`, `*.keystore` are gitignored as appropriate.
4. Do not merge/deploy website/Android changes yet. Existing website/Android keep using the old system until the new Worker is seeded and verified.

### 7.2 Phase 1 — Staging Worker, fixture branch and synthetic E2E (mandatory before production)

The purpose is to prove the full contract with controllable synthetic data, without polluting the real feed or needing an official site to publish a notice on demand. All resources are free.

**A. Staging Worker**
- Create a second D1 database `jobdedo-data-staging` on the same free account (`npx wrangler d1 create jobdedo-data-staging`).
- Create an untracked `cloudflare-worker/wrangler.staging.jsonc` copied from production config with: `name: "jobdedo-data-staging"`, the staging `database_id`, and **no `triggers`** (staging must never dispatch workflows). Put it in `.gitignore`; never commit its real id.
- Deploy and migrate:
  ```bash
  cd cloudflare-worker
  npx wrangler d1 migrations apply jobdedo-data-staging --remote --config wrangler.staging.jsonc
  npx wrangler deploy --config wrangler.staging.jsonc
  npx wrangler secret put INGEST_SECRET --config wrangler.staging.jsonc   # use a throwaway staging secret
  ```
- In your shell (not committed): `export E2E_WORKER_URL="https://jobdedo-data-staging.<subdomain>.workers.dev"` (exact URL printed by Wrangler) and `export E2E_INGEST_SECRET="<staging secret>"`. Verify `curl -sS "$E2E_WORKER_URL/health"` and an unauthenticated ingest returns 401.

**B. Fixture branch and registry**
- In the same public repo, create an orphan branch `fixture-e2e` containing a minimal copy of the real base website data JSON files that `run_refresh`/`curate_live` read (`families.json`, `notices.json`, `board.json`, `events.json`, `recent.json`, `overrides.json`, copied from `main`; these are just UI/curation baselines, not generated snapshots), plus:
  - `e2e/fixture/index.html`: an HTML list page linking to `notice.html` and later `notice-2.html`, with synthetic titles that pass `is_candidate_title` (e.g. `Recruitment Notification for Assistant Engineer Posts`).
  - `e2e/fixture/notice.html`: synthetic official-style detail page, clearly headed `SYNTHETIC E2E FIXTURE — NOT A REAL VACANCY`, containing explicit future dates relative to the test run (e.g. `Last date for submission of online application: <today+21 days>` and `Examination will be held on: <today+45 days>`).
  - `website/src/data/sources.json` containing only a valid fixture source (extra rows optional):
    ```json
    [{
      "id": "e2e-fixture",
      "name": "E2E Fixture Commission",
      "homepage": "https://raw.githubusercontent.com/<owner>/<repo>/fixture-e2e/e2e/fixture/index.html",
      "url": "https://raw.githubusercontent.com/<owner>/<repo>/fixture-e2e/e2e/fixture/index.html",
      "kind": "official",
      "tier": 1,
      "category": ["job"],
      "parser": "html-list",
      "cadence": "6h",
      "enabled": true
    }]
    ```
    `raw.githubusercontent.com` is public HTTPS, returns 404 for `/robots.txt` (which the existing Fetcher correctly treats as "no restrictions" per RFC 9309), and relative links stay on the same registrable domain. Do not point a fixture at a private, localhost, or non-HTTPS URL. This is a fixture on GitHub, not a bypass of any real site's controls. Allow up to ~5 minutes for raw CDN propagation after a fixture commit; do not measure production latency from the fixture branch.
- Worktree it locally: `git worktree add /tmp/opencode/jobdedo-fixture fixture-e2e`, and create fresh evidence directories `/tmp/opencode/e2e-data` and `/tmp/opencode/e2e-state.json` (not committed).

**C. E2E scenarios (run from the main checkout with the fixture worktree as `--repo-root`)**
Use staging env for every command: `JOBDEDO_WORKER_URL="$E2E_WORKER_URL"`, `JOBDEDO_INGEST_SECRET="$E2E_INGEST_SECRET"`, `JOBDEDO_REQUIRE_WORKER=true`. Never point these at production during synthetic tests.

1. **Bootstrap/full lane:** `pull` against empty staging manifest (expect 404/no baseline) → run `python scripts/refresh_data.py run --repo-root /tmp/opencode/jobdedo-fixture --data-dir /tmp/opencode/e2e-data --mode live --skip-news --only e2e-fixture` (optionally `--now <ISO>` for deterministic dates) → `publish --data-dir /tmp/opencode/e2e-data --state-file /tmp/opencode/e2e-state.json --mode full`. Pass: all four snapshots exist in `/v1/manifest`; `/v1/live` and `/v1/curated` validate; `/v1/android-feed` has `schemaVersion:1`, official notice first with `verificationStatus:"OFFICIAL_SOURCE"` and any docDates found; no `UNVERIFIED_HELD`; body sizes ≤ 1.8 MB; ETags are `"<64 hex>"`.
2. **Heartbeat + 304:** run `fast-watch --repo-root /tmp/opencode/jobdedo-fixture --budget-seconds 60` with no fixture change (and `enrich` if desired). Pass: report shows conditional GET/304 or unchanged; publish returns `unchanged:true`; `GET /v1/live` with that ETag returns 304, `Content-Length` absent/0, body download 0, `X-JobDedo-Checked-At` advanced, and the 200 body plus `generatedAt` are byte-identical to before. Check `/health` and raw REST calls.
3. **New notice through fast lane:** commit `notice-2.html` and add its link to `index.html` on `fixture-e2e`. Run `fast-watch`. Pass: the new notice appears in `/v1/live` with `firstSeenAt`/`lastSeenAt` and no fabricated dates; previous notices are still present; `news` is unchanged; `/v1/android-feed` contains both official notices; ETag changed; `lastChangeAt` changed. Build/run the website locally with `VITE_LIVE_DATA_URL="$E2E_WORKER_URL/v1/live"` and `VITE_CURATED_DATA_URL="$E2E_WORKER_URL/v1/curated"`; after one visible poll the second notice appears and subsequent polls are 304s. Install a debug Android build with `-PJOBDEDO_FEED_URL="$E2E_WORKER_URL/v1/android-feed"`; foreground open/refresh accepts the new notice, second sync is 304/no-op.
4. **Enrich + curated:** run `enrich --repo-root /tmp/opencode/jobdedo-fixture --budget-seconds 120 --doc-limit 4`. Pass: notice 2's live record gains `docChecked`/`docVersion`/`docDates` derived from `notice.html` (not guessed from the headline); `docDates` propagate to `android-feed.items[].dates` with `needsReview` implied for non-official confidence; `curated.json` and `/v1/curated` reflect the dates; `curated` ETag changes; no source/news scanning occurs. Publish order was `live`, `curated`, `android-feed`, with heartbeats even if unchanged.
5. **Lost-update/409 merge:** `pull` into `/tmp/opencode/e2e-a-data` with state `/tmp/opencode/e2e-a-state.json` at current ETag E1. Add notice 3 to fixture and run `fast-watch` normally, producing E2 (contains notice 3). In the stale A copy of `live.json`, add a valid fourth notice (e.g., duplicate notice 3 JSON with new deterministic `id`, title `Recruitment Notification for Junior Engineer Posts`, and new unique URL path), recompute `stats`/`contentHash`/`lastChangeAt` with the shared helper so the local snapshot is self-consistent, and remove its `android-feed.json` if stale. Run `publish --data-dir /tmp/opencode/e2e-a-data --state-file /tmp/opencode/e2e-a-state.json --mode fast`. Pass: first attempt gets 409, resolver fetches E2, unions both new notices, retries successfully; final live and android-feed contain notices 3 and 4 and all earlier notices; no notice was overwritten; audit table shows a `conflict` row followed by success. Also run the unit-level merge tests for fast-vs-full and enrich-vs-fast (section 3.9).
6. **Failure isolation/fallback:** (a) POST to staging with wrong Bearer → 401, snapshot unchanged; (b) POST body > 1.8 MB or non-object/truncated JSON → 413/400, snapshot unchanged and heartbeat not advanced; (c) send a stale `baseEtag` → 409 with current ETag/checkedAt and no write; (d) build a debug website/Android against an intentionally unreachable HTTPS primary (e.g. `https://staging-unreachable.invalid/...`) with a valid fallback URL (for Android, a fixture `e2e/android-feed.json` on the fixture branch as `JOBDEDO_FEED_FALLBACK_URL`); pass if fallback loads, its own ETag is used on the next request, and blocking both endpoints keeps existing cached/Room data with an honest delayed/error state; (e) point a debug Android client at a malformed feed body on both its primary and fallback (or make the fallback also unavailable) and confirm DB and persisted ETag for the tested URL are unchanged.
7. **Cleanup:** delete the staging Worker/D1 and `fixture-e2e` branch (or keep them clearly labeled staging) after evidence is attached to the rollout PR/issue. Confirm no staging URL/id/secret leaked into committed files.

### 7.3 Phase 2 — Production Worker and bootstrap

1. Provision production D1, migration, secrets and Worker as in section 2.6, **but deploy initially with `triggers` omitted/commented** in `wrangler.jsonc` (so no cron dispatches before snapshots exist). Set GitHub repository variable `JOBDEDO_WORKER_URL`, secret `JOBDEDO_INGEST_SECRET` (same value as Worker), variable `GITHUB_DISPATCH_TOKEN_EXPIRES_AT`; keep `FAST_WATCH_ENABLED`/`ENRICH_ENABLED`/`REFRESH_ENABLED` unset/true, `SNAPSHOT_ENABLED` true.
2. Ensure the new Python code and workflows are on `main` (three workflows `fast-watch.yml`, `enrich.yml`, modified `refresh-data.yml`; existing hourly workflow schedule now changed to the 3-hour fallback, so do not leave production unseeded for days).
3. Manually run **`Refresh data`** with `mode=live` once (Actions → Run workflow). This uses `pull` (empty Worker → no baseline), full `run` (scans due sources, verifies news, enriches, curates), `publish --mode full` (base null inserts all four), `data` branch commit, and main snapshot commit (`news_feed.json`, `android_feed.json`, website fallback). Pass: job green (or exit 3 acknowledged with a report), `/v1/manifest` has all four with sizes ≤ 1.8 MB, `/v1/android-feed` has official notices + verified news only, `data` branch and main contain the new fallback files.
4. Smoke-test production without synthetic writes:
   ```bash
   curl -sS "$WORKER/health"
   curl -sS "$WORKER/v1/manifest" | python -m json.tool
   curl -sS -D /tmp/opencode/live.h -o /tmp/opencode/live.json "$WORKER/v1/live"
   ETAG=$(grep -i '^etag:' /tmp/opencode/live.h | tr -d '\r' | cut -d' ' -f2-)
   curl -sS -o /dev/null -w '%{http_code} %{size_download}\n' -H "If-None-Match: $ETAG" "$WORKER/v1/live"   # expect 304 0
   curl -sS -o /dev/null -w '%{http_code}\n' -X POST "$WORKER/v1/ingest?name=live" -H 'Content-Type: application/json' -d '{}'  # expect 401
   ```
5. Do not run `publish --mode repair` again here: the workflow's publish step already published all snapshots. Verify the first manual `Refresh data` report shows publish succeeded and the fallback commits exist. If publish failed after refresh, fix Worker/secret and re-run the manual full workflow before enabling crons.

### 7.4 Phase 3 — Enable production crons and verify dispatch

1. Uncomment the three `triggers.crons` in `wrangler.jsonc` (exact strings `*/5 * * * *`, `3,13,23,33,43,53 * * * *`, `7 * * * *`) and `npx wrangler deploy`.
2. Watch `npx wrangler tail` (starter plan tail is free with limits; dashboard logs also work) for `:00/:05/:10…` UTC fast dispatches, `:03/:13/:23…` enrich, and `:07` full. In GitHub Actions, new runs of `Fast watch`/`Enrich notice documents`/`Refresh data` should show event `workflow_dispatch` and non-zero runs should publish heartbeats. Confirm `ingest_runs` receives `ok_unchanged` from scheduled fast runs.
3. Confirm the GitHub fallback schedules are listed (`gh workflow list`) and that a manual dispatch of each of the three workflows also succeeds (manual dispatch is the same code path the fallback uses).
4. Start the watchdog (`gh workflow run "Delivery watchdog"` once, then wait for its schedule). It should report healthy and close nothing.

### 7.5 Phase 4 — Website cutover

1. Set static-host build env for production: `VITE_LIVE_DATA_URL=https://<WORKER_SUBDOMAIN>/v1/live`, `VITE_CURATED_DATA_URL=https://<WORKER_SUBDOMAIN>/v1/curated`. Trigger a site deploy.
2. Verify in browser Network + console: first loads are 200 from the Worker; later visible live polls return 304 with `X-JobDedo-Checked-At` advancing; curated polls are ~5 min visible/15 min hidden; `FreshnessChip` shows fresh/checked wording using Worker time; no CORS errors.
3. Simulate primary failure (DevTools request blocking or offline Worker URL in a preview deploy): site must keep rendering, fall back to GitHub Pages, and show an honest backup/delayed message. Restore and confirm primary resumes. Do not leave the site on fallback if the primary is healthy.
4. Record the first real new notice observed after cutover: compare its `firstSeenAt`/`lastChangeAt` with Worker `checkedAt` and the open tab's poll. Do not inject fake notices into production.

### 7.6 Phase 5 — Android release and staged rollout

1. Configure real release signing and feed URLs per section 5.6; bump `versionCode`/`versionName`. Build the release AAB with production `JOBDEDO_FEED_URL=https://<WORKER_SUBDOMAIN>/v1/android-feed` and `JOBDEDO_FEED_FALLBACK_URL=<FALLBACK_FEED_URL>`; run the placeholder/HTTP guard so `REPLACE_ME`/invalid URLs fail the build. Confirm the AAB has no ingest secret, no debug signing, no new dangerous permissions, and no foreground service/JobScheduler entry for the old feed service.
2. Upload to **Google Play Internal Testing** and install via the Play link on at least one physical device (plus an emulator if available). Test: first launch seeds bundled `android_feed.json` only if DB empty; foreground refresh gets 200 then 304 with persisted ETag/checkedAt; a staging or production new notice appears on foreground; backgrounding the app lets WorkManager run (use WorkManager's test driver or a debug-only forced-run hook if needed; do not rely on `adb shell cmd jobscheduler run -f` alone because the job id is generated by WorkManager, and verify actual periodic behavior by waiting); old legacy JobScheduler job 7401 is canceled after upgrade; airplane mode/both endpoints blocked keeps old Room data and no crash; playback doesn't request RSS/HTML URLs.
3. Verify in Play Console that internal testing has no crash/ANR regressions and that Data safety answers match no new data collection. Keep the internal track build installed and observe for at least 24 hours with periodic WorkManager syncs before promoting to production track.
4. **Staged production rollout:** 5–10% → 25% → 50% → 100%, holding at least 24–48 h per step and checking Worker daily request trend, D1 row writes, watchdog, Play vitals, and sync logs. Stop/halt rollout and ship a hotfix if crash/ANR, request spike, or sync failures appear. Existing installs stay on their old version until updated; old `news_feed.json` and fallback keep working throughout.
5. After full rollout, recompute Worker request budget with actual device count and current poll cadences. If always-on tabs or devices would approach 100k/day, reduce website poll first (visible live 60 s → 2 min is a one-line config/deploy) and plan an Android interval change in the next release; never add a card or paid plan.

### 7.7 Acceptance test matrix (definition of "works")

| # | Check | How to verify | Pass criteria |
|---|---|---|---|
| 1 | Worker 304/200 contract | Worker unit tests + curl | 304 has empty body, current `ETag` + `X-JobDedo-Checked-At`; 200 returns exact stored body + all headers; aliases work; CORS exposes headers; 404 when missing |
| 2 | Worker ingest safety | Unit tests + curl | 401 without/wrong Bearer; 415/413/400 on bad content type/oversize/non-object; body never JSON-parsed/hashed in Worker; unchanged ETag keeps old body/generatedAt; stale `baseEtag` returns 409 with no write and audit row |
| 3 | Semantic ETag | `test_snapshots.py` | Volatile timestamp-only mutations keep ETag; semantic notice/docDates/source-status/news-status/curated changes alter it across all four snapshot types |
| 4 | Concurrency/lost update | `test_publish_merge.py` + staging scenario 5 | 409 resolver unions fast/full/enrich changes, rebuilds derived snapshots, retries ≤ 4; unresolved conflict exits non-zero without overwriting; no notice loss |
| 5 | Fast lane latency and scope | `test_fast_watch.py` + staging scenario 3 | Healthy tier-1 due every ~15 min, failing backed off, paused/tier-2 skipped; new link appears in live + android-feed within next run; no news/doc/curated work; unchanged source heartbeat works; all-infra failure does not falsely heartbeat |
| 6 | Enrichment lane | `test_enrich_cli.py` + staging scenario 4 | Pending docs only, budget/limit respected, docDates/docInfo merged safely, curated rebuilt and gate-protected, no source/news scanning |
| 7 | Full lane and fallback | Manual `Refresh data` + Actions run | Publishes all four + commits `data` and main fallback (`android-feed.json`, `news_feed.json`, website fallback); if publish fails, fallback commit still happens and job/issue alerts; no unconditional overwrite |
| 8 | `android-feed` contract | `test_android_feed.py` + staging | Official notices first with `OFFICIAL_SOURCE`, verified news only (`DOUBLE_VERIFIED`/`TRIPLE_VERIFIED`), held excluded, canonical dedupe official wins, wire kind mapping preserves valid kinds and leaves `notification`/`other` null for Android classification, cap ≤ 600 |
| 9 | Website live/curated behavior | `website` vitest + browser | Per-URL ETag/cache, 304 no parse/download, checkedAt freshness thresholds, primary→fallback with separate ETags, error keeps data and honest state, visible/hidden poll intervals ± bounded |
| 10 | Android foreground/background behavior | Android tests + Internal Testing device | Immediate foreground sync/debounce, WorkManager unique periodic ≥15 min with network constraint and backoff, persisted per-URL ETag, 304 no DB write, primary→fallback, both-fail keeps DB and retries, no RSS/HTML scraping in periodic path |
| 11 | Play release gates | AAB inspection + Play Console | Real upload key (not debug), version bumped, no placeholder URLs, no secrets in AAB, no new dangerous permissions/FGS/exact alarm/FCM, data safety/background disclosure updated, internal track tested, staged rollout |
| 12 | Security/log hygiene | secret scan + code review + logs | No tokens/secrets/keystore/real D1 id in git, reports, artifacts, URLs, Android APK/AAB; Worker errors/logs do not echo auth/body; ingest auth constant-time; fetch still robots/TLS/SSRF-safe |
| 13 | Quota/ops readiness | Dashboard + watchdog + `ingest_runs` SQL | Requests/D1 within budget with margin; watchdog and refresh issue channels work; token expiry date recorded; daily/weekly checks assigned; rollback steps rehearsed on staging |
| 14 | Honest source health | Sources page + `/v1/live` | Failed/paused rows remain visible with state/reason; baseline notices are not dropped when scans fail; docs/latency claims do not imply blocked sites are covered; manual intake (if implemented) requires verified official link and does not auto-trust issues |

## 8. Definition of done and explicit non-goals

**Done when:** all Phase 0 checks pass; staging E2E scenarios 1–6 pass; production Worker is seeded and all four snapshots serve 200/304 with valid ETags; Worker crons dispatch fast/enrich/full and fallbacks are configured; `publish` uses optimistic locking everywhere; website is cut over with live 60 s/curated 5 min polling and verified fallback; signed AAB is in Internal Testing with the WorkManager remote-only sync verified on device; Play staged rollout has started with quota/vitals monitoring; existing old-version and GitHub Pages fallbacks still work; watchdog/token rotation/backup/rollback runbooks are owned by an operator; and the source-remediation and manual-intake workstreams are tracked separately without blocking delivery.

**Not delivered / not promised:** access to the 27 failing or 18 paused tier-1 sources; real-time push notifications; guaranteed background execution at 15 minutes under Doze/App Standby/OEM battery savers; scraping or bypassing sites that block robots/WAF/403/login walls; a paid support SLA; Play Store approval itself (signing, policy, and review are external gates). Android foreground and website visible-tab delivery are the fast, reliable paths; background WorkManager is best-effort within the limits stated in section 0.2.

## Appendix A — Source health at audit time and remediation workstream

### A.1 Observed state (2026-12-18, at or near commit `64b612a`)

This is a snapshot of the existing pipeline's source health, included so nobody mistakes the latency work for a coverage fix. **Re-check live `/v1/live` source rows (or the website Sources page) after deployment; this table is historical evidence, not a permanent classification.**

Registry totals: 72 rows = 46 enabled tier-1 official sources + 6 enabled tier-2 discovery sources + 18 paused tier-1 official sources + 2 paused tier-2 discovery sources. (`load_registry`'s paused rows are exactly the `enabled:false` rows; "18 paused" in status reports refers to tier-1, while 8 discovery/tier-2 rows appear in the live snapshot as `discovery`, two of which are also disabled in the registry.)

Of the **46 enabled tier-1** sources in the observed live health:

| Result | Count | Source ids |
|---|---:|---|
| `ok` | 19 *(~13 actually yielded notices)* | healthy subset includes NTA/UGC/CSIR/GATE/CUET-type exam portals, NBEMS, CTET, AIIMS, RBI, ISRO, UPPSC, TNPSC, Kerala PSC, JPSC, ONGC, POWERGRID, SEBI, LIC, DSSSB; see caveat below |
| `robots_unreachable` | 19 | `ssc, ibps, rrb, drdo, indian-army, indian-navy, indian-airforce, coast-guard, mppsc, rpsc, gpsc, appsc, hpsc, uksc, bhel, esic, opsc, cgpsc, apsc-assam` |
| HTTP 403 | 4 | `upsc, neet, sci, apprenticeshipindia` |
| `parse_error` | 2 | `hal, mpsc-mh` |
| HTTP 404 | 1 | `sbi` |
| `redirect_blocked` | 1 | `kvs` |

**ID note:** the audit shorthand `uksc` does not match a current registry id; the registry has `ukpsc` (UKPSC, Uttarakhand). Confirm in live health whether the failing row is `ukpsc` (which makes the arithmetic 46 enabled − 27 failing = 19 ok). Do not guess from this table alone.

The **18 paused tier-1** rows are: `ncs, employment-news, bpsc, bel, ntpc, iocl, nabard, jipmer, wbpsc, kpsc-ka, tgpsc, ppsc, hppsc, jkssb, rssb, upsssc, tcs-nextstep, infosys-careers` (plus disabled tier-2 `adda247, careers360`). The six enabled tier-2 discovery sources are `testbook, freejobalert, sarkariresult, rojgarresult, indgovtjobs, vacancyjobalert`.

### A.2 Why the new architecture does not silently fix these rows

- `fast-watch` deliberately only selects `enabled=true, tier=1` rows. Paused and tier-2 rows are never fast-scanned; their status stays visible but no notices can be added by the fast lane.
- For a row marked `robots_unreachable` (robots.txt network error/5xx/429), `Fetcher` refuses to fetch the content for that run. For 403/404/redirect_blocked/parse_error, the existing fetcher/scanner fails the source by design. The fast lane's backoff selects failing rows using the existing `retry_minutes` ladder capped by registry cadence (`min(cadence, 55/175/355 minutes)` depending on consecutive failures). It does not retry them every 5 minutes or bypass protections.
- When a source fails, `merge_notices` keeps its previously stored notices (up to the 30-day TTL) instead of deleting them. So a transient failure does not blank the feed, but a permanently broken source gradually goes stale and produces no new notices.
- The fast lane reports a runner incident without heartbeating if all attempted sources fail at infrastructure level; it does not pretend everything is fresh.

### A.3 Remediation workstream (separate, manual, one source at a time)

For each failing/paused source, a maintainer works from the GitHub runner (the same environment as the pipeline) and records the outcome in a registry review log. **Hard rule:** never spoof browser/user-agent identity, rotate proxies/IPs, solve CAPTCHAs, disable TLS verification globally, or scrape around WAF/robots/login controls. Cloudflare/GitHub cannot guarantee delivery for a site that blocks the runner, and the project must not try to defeat that.

| Category | Investigation | Acceptable fix |
|---|---|---|
| `robots_unreachable` (19) | Fetch `https://<host>/robots.txt` from the runner; is it 5xx/429/network/TLS or a WAF block? Could be temporary; check history. | If robots.txt becomes reachable/valid, no code change is needed. If it consistently blocks datacenter runners, leave failing/backoff or move to paused with a reason. Only change the fetcher if it violates RFC 9309 (non-429 4xx = allow, 5xx/429 = unavailable); add a test for any change. |
| HTTP 403 (4) | Confirm whether the site blocks automated clients or the URL is stale; look for an official RSS/Atom/JSON notice endpoint published by the same body. | Switch the registry to an official feed/API URL that permits the bot per robots/terms, after testing with existing parser or a tested new parser. If no permitted automated endpoint exists, pause the row with reason. Never add UA spoofing/anti-bot evasion. |
| `parse_error` (2: `hal`, `mpsc-mh`) | Save a sanitized copy of the public listing page as a test fixture; see whether HTML structure, encoding, or selectors changed. | Update the parser/selector with tests and replay against the fixture; verify the live runner fetch yields plausible items before re-enabling. Do not lower title/safety filters to force items through. |
| HTTP 404 (`sbi`) | Open the official homepage from the runner/browser and locate the current notice/result/career page or feed. | Update both `url` and `homepage` in `sources.json` to the official HTTPS location; update `parser` only if the new page needs it; test with runner and add to review log. |
| `redirect_blocked` (`kvs`) | See where the URL redirects. The Fetcher blocks off-registrable-domain redirects and HTTPS→HTTP downgrades by design. | If the redirect target is an official HTTPS page/domain, update the registry URL to that final official URL after verifying. Do not disable redirect safety globally; if the target is HTTP-only or unrelated, keep blocked and pause with reason. |
| Paused tier-1 (18) | Each paused row has an earlier reason (blocked source, fragile/junk parser, low signal, etc.). Re-verify from the runner. | Re-enable one at a time only after a successful runner fetch/parse and a review of item quality. Keep `enabled:false` otherwise. Do not bulk-enable paused rows. |

**Paused/missing-state visibility:** the live snapshot includes every registry source with `status` (`ok`, `failing`, `degraded`, `pending`, `paused`, `discovery`) and `lastError`/`lastFailureKind`/`lastAttemptAt` as produced by `scanner`. Keep rendering that honestly on the Sources page; do not filter paused/failing rows out of the status view or relabel them as healthy. Optionally add non-breaking metadata to paused registry rows (extra JSON keys are preserved in `Source.raw` and tolerated by `load_registry`), e.g. `paused_reason`, `paused_since`, `last_reviewed`, and surface them in a separate docs/status table; changing `derive_state`/schema to carry them is optional and out of scope for the initial cutover. Record every review in `docs/SOURCE_REVIEW_LOG.md` (date, id, runner result, action), not in secrets or issue comments alone.

## Appendix B — Manual official-link intake via GitHub Issue (optional workstream)

Use this only for an official notice that a human can see in a browser but the automated pipeline cannot legally/technically fetch (for example a source stuck on `robots_unreachable`/403) — never to bypass a site. It is optional for the first cutover; the main delivery architecture works without it. If implemented, keep it **human-gated and optimistic-lock safe**; never auto-publish unverified public issue content.

**Issue form (`.github/ISSUE_TEMPLATE/official-notice.yml`):** ask for `source_id`, notice `title`, `official_url` (https only), `published_on` (`YYYY-MM-DD`, optional), explicit verified deadline(s) with stage/date/confidence/note (optional), vacancies/advt no (optional), a short evidence/description field, and a checkbox: "I verified this on the official website; this is not a guess." The form is only a request. A maintainer with write access reviews the official page, confirms the host belongs to the registry source, and applies labels `official-intake` + `verified-official`. Do not accept labels assigned by the reporter; public issue bodies are untrusted input.

**Automation guardrails (if implemented as `.github/workflows/manual-notice.yml` + `scripts/pipeline/manual_intake.py`):**
1. Trigger on `issues: labeled` only (or a maintainer-only `workflow_dispatch` with issue number). First check the label is `verified-official`, the issue is open, and the labeler/actor has write permission in this repo via GitHub API (`permission` in `admin|maintain|write`). Otherwise exit with a comment.
2. Parse the issue form fields defensively; reject oversized/markdown/HTML-laden titles, invalid dates, non-https or userinfo URLs, URLs not matching the source's registry domain(s) (`src.domains` via `registrable_domain` and hostname checks), or sources not in `sources.json`. Do not execute or render arbitrary issue HTML.
3. Build a notice using the same helpers as the scanner: deterministic `notice_id(src.id, url, title, "notice")`, `classify_kind`, cleaned title passing `is_candidate_title`, `sourceId/sourceName`, `url`, `linkKind:"notice"`, `publishedOn`, `dates` (headline-derived shape as in `_to_notice`), and human-verified `docDates` with explicit dates/confidence/note, `docChecked=now`, `docVersion=pipeline.enrich.DOC_VERSION`, `docInfo` only for verified `vacancies`/`advtNo`, `integrity:"verified-tls"`, `firstSeenAt=lastSeenAt=now`. Mark extras `manualEntry:true` and `manualVerifiedBy:"<maintainer login>"`; do not set a fake `family_id`. Do **not** change the source's health status (a manual notice is not proof the automated scan works) and do not touch `news`.
4. Pull the latest `live`/`curated` from the Worker, union the notice by `id` and canonical `(sourceId, canonical_url)` (if the scanner later finds the same notice, merge rather than duplicate; richer doc fields win per section 3.5), recompute stats/contentHash/lastChangeAt, and run `curate_live` to rebuild `curated` against the latest curated. Validate live/curated/android-feed and publish in order `live`, `curated`, `android-feed` through the shared conflict/retry publisher (max 4 attempts; on unresolved conflict fail and comment on the issue). Do not publish `news`.
5. The GitHub Pages/data-branch fallback is updated by the next full `Refresh data` run (manual dispatch it after success if immediate fallback is desired; the Worker is already current). Then comment on the issue with notice id/result and close it; add a label like `published`.
6. Never fetch the official URL inside this automation if the source is blocked by robots/403 (the human verification is the evidence). If the URL is fetchable and already allowed, normal scan/enrichment may follow; because `docChecked` is set, enrichment will not overwrite the human-verified dates. If a human-supplied claim later turns out wrong, publish a correction through the same intake (updated fields; do not edit JSON by hand) and document it.

**Minimal manual alternative (no automation):** a maintainer uses a one-off local script that applies the same validation/merge/publish logic, or waits for a permitted official feed. Do not hand-edit `live.json` and POST it without the merge checks, and never commit hand-edited generated snapshots to `main`/`data` as the source of truth. Manual notices age out under the existing 30-day TTL unless re-verified; keep the issue as the audit trail.

## Appendix C — Operator placeholders, secrets, variables and sign-off checklist

Fill these during rollout. Repo files must contain placeholders only; account-specific values stay in the operator's environment/dashboards or non-secret GitHub/Cloudflare variables.

| Item / placeholder | Where it lives | Who/how filled | How to verify | Never put in |
|---|---|---|---|---|
| Cloudflare account/Workers Free + D1 Free; no payment method | Cloudflare dashboard | Operator | Plan shows Free; billing has no card | — |
| `<WORKER_SUBDOMAIN>` / `<WORKER_BASE_URL>` | GitHub repo variable `JOBDEDO_WORKER_URL`; website build env; Android `JOBDEDO_FEED_URL` | Operator from `wrangler deploy` output (no trailing slash) | `curl "$JOBDEDO_WORKER_URL/health"` = 200 | Secrets/keystores; staging URL in production |
| `<D1_DATABASE_ID>` | Local deployment copy of `cloudflare-worker/wrangler.jsonc` (`database_id`); committed template keeps placeholder | Operator from `wrangler d1 create` | `wrangler d1 migrations apply` and deploy succeed; `/v1/manifest` works | Repo, docs, logs, Android/website |
| `GITHUB_REPO` (`<owner>/<repo>`) + `GITHUB_REF=main` | Worker `vars` in `wrangler.jsonc` | Operator (public repo slug is not secret) | `wrangler tail` shows successful dispatch target | — |
| `<INGEST_SECRET>` | Cloudflare Worker secret `INGEST_SECRET`; GitHub Actions secret `JOBDEDO_INGEST_SECRET` | Operator generates `openssl rand -hex 32`; paste in both | Unauth POST = 401; publish step succeeds; secret rotation works | Git, docs, reports, website env, Android, issue bodies |
| `<GITHUB_DISPATCH_TOKEN>` | Cloudflare Worker secret `GITHUB_DISPATCH_TOKEN` only | Operator-created fine-grained PAT: this repo only, Actions read/write, Metadata read-only, expiry ≤ 90 days | `wrangler tail` shows 204/2xx GitHub dispatch; Actions shows `workflow_dispatch` | Git, GitHub Actions secrets (not needed there), website, Android, logs |
| `GITHUB_DISPATCH_TOKEN_EXPIRES_AT` | GitHub repo variable, `YYYY-MM-DD` | Operator records the PAT expiry | Watchdog shows days remaining; 14-day warning works | Secrets |
| `<FALLBACK_FEED_URL>` | Android `JOBDEDO_FEED_FALLBACK_URL` build property/default `BuildConfig.FEED_FALLBACK_URL`; docs | Operator: `https://<owner>.github.io/<repo>/android-feed.json` | Backup request returns valid android-feed JSON; debug/device fallback tested | Ingest secret (there are none in this public URL) |
| `<WEBSITE_LIVE_URL>` / `<WEBSITE_CURATED_URL>` | Static host build env `VITE_LIVE_DATA_URL=https://<WORKER_SUBDOMAIN>/v1/live`, `VITE_CURATED_DATA_URL=.../v1/curated`; `.env.example` keeps placeholders | Operator in Cloudflare Pages/static host settings (or CI build env) | Browser Network shows 200 then 304 from Worker; fallback works when blocked | Any secret; ingest token |
| `<ANDROID_FEED_URL>` | Android Gradle property/env `JOBDEDO_FEED_URL`, release build config; default template placeholder | Operator/CI release build: `https://<WORKER_SUBDOMAIN>/v1/android-feed` | Internal-test build syncs 200/304 from production Worker | Secrets; staging URL in Play build |
| Signing: `JOBDEDO_KEYSTORE_FILE`, `JOBDEDO_KEYSTORE_PASSWORD`, `JOBDEDO_KEY_ALIAS`, `JOBDEDO_KEY_PASSWORD` | Local `gradle.properties`/env or CI encrypted secrets; keystore in secure storage/Play App Signing | Operator/Android release owner | `bundleRelease` succeeds; AAB signer is upload key, not debug; Play Console accepts upload | Git, docs, logs, Android source assets, artifacts |
| App version | `versionCode` (bump, e.g. 2), `versionName` (e.g. `1.1.0`) in `android-app/app/build.gradle.kts` | Android release owner | AAB manifest shows new version | — |
| Repo switches `REFRESH_ENABLED`, `SNAPSHOT_ENABLED`, `FAST_WATCH_ENABLED`, `ENRICH_ENABLED` | GitHub repo variables (unset = enabled unless workflow condition says otherwise) | Operator; set `"false"` to pause a lane | Setting false skips lane; unset restores | Secrets |
| Existing `JOBDEDO_PAGES_URL` override | GitHub repo variable (optional, existing behavior) | Operator if GitHub Pages URL differs | Report/pages links use override | Secrets |
| Local `.dev.vars`, `.env`, `_worker_state.json`, `_data/`, `_report/`, `wrangler.staging.jsonc` | Operator machine / CI workspace only | Created at runtime | `.gitignore` prevents staging; `git status` clean of them | Repo, artifacts |
| Play Console data safety/background disclosure, privacy policy | Play Console + policy page | Android release owner | Answers match no new data collection, WorkManager background network sync disclosed | — |
| Staging `E2E_WORKER_URL`, `E2E_INGEST_SECRET` | Local shell env only | Operator generates separate staging values | E2E passes; staging deleted/isolated | Committed files or production config |

**Rollout sign-off checklist**
- [ ] `extras/cloudflare-backend.patch` untouched and not applied.
- [ ] Staging E2E scenarios 1–6 passed; staging resources cleaned up or left isolated with no cron.
- [ ] Production Worker seeded via manual full run; `/v1/manifest` has 4 snapshots; unauth ingest = 401; 304 verified.
- [ ] Production crons enabled and observed dispatching `workflow_dispatch`; all three fallback schedules configured.
- [ ] Watchdog operational with separate `delivery-watchdog` issue; token expiry variable set; rotation calendar reminder created.
- [ ] Website deployed with Worker env; 304 behavior, freshness text, and fallback verified; no secrets in public env.
- [ ] Android release signs with upload key (not debug), bumped version, placeholder guard passed, AAB inspected, Internal Testing device checks passed.
- [ ] Staged Play rollout started with Worker request/D1 budget recorded and rollback/halt plan understood.
- [ ] `data` branch and main fallback (`news_feed.json`, `android_feed.json`, website fallback) still updated; old installs unaffected.
- [ ] Source-health limitations and Appendix A remediation owner communicated; manual intake, if used, requires maintainer-applied label and validation.

## Appendix D — File-by-file change checklist

Paths are relative to the repository root. "New" files need tests; "Modify" means minimal targeted change, not a rewrite. Keep line endings/style of each project (Python 3.12, TypeScript strict, Kotlin 2.x/Compose).

| Path | Action | Required change / acceptance |
|---|---|---|
| `.gitignore` | Modify | Ignore Worker build/deps/dev secrets (`cloudflare-worker/node_modules`, `dist`, `.wrangler`, `.dev.vars`, `wrangler.staging.jsonc`), `_data/`, `_report/`, `_worker_state.json`, `*.keystore`, `*.jks` (keep any existing entries). |
| `cloudflare-worker/package.json`, `package-lock.json` | New | Wrangler + TypeScript + Vitest tooling only; scripts `test`, `deploy`, `dev`; lockfile committed; no paid packages. |
| `cloudflare-worker/tsconfig.json` | New | Strict TS config suitable for Workers types. |
| `cloudflare-worker/wrangler.jsonc` | New | Config per section 2.2 with `<D1_DATABASE_ID>`, `<GITHUB_OWNER>/<GITHUB_REPO>` placeholders; exact 3 cron strings when enabled; no R2/KV/Queues/paid features. |
| `cloudflare-worker/migrations/0001_init.sql` | New | `snapshots` + `ingest_runs` tables per section 2.3; no `watch_sources`, no extra indexes. |
| `cloudflare-worker/src/index.ts` | New | Fetch/scheduled handlers per sections 2.4–2.5: GET aliases, 304, manifest, health, authenticated constant-time ingest, optimistic-lock 409, raw string storage (no snapshot JSON parse/stringify/hash), audit rows, cron→workflow mapping, CORS headers. |
| `cloudflare-worker/test/worker.test.ts` | New | In-memory fake D1 tests listed in section 2.5 plus scheduled mapping. |
| `scripts/pipeline/worker.py` | New | Stdlib Worker client: GET/conditional fetch, manifest, authenticated ingest with URL-encoded `baseEtag`, `WorkerConflict`, timeout/retry rules, env config, no secret logging. |
| `scripts/pipeline/snapshots.py` | New | Semantic view/ETag table per section 1.4, canonical JSON, snapshot encode/size guard (`1_800_000`), `validate_android_feed`, `build_android_feed`, `canonicalize_url`, merge helpers (`merge_live`, source/news merge, enrichment merge) per section 3.3/3.5. |
| `scripts/pipeline/fast_watch.py` | New | Fast-lane selection (healthy 15 min, failing retry ladder, paused/tier-2 excluded), scan via existing `scanner.scan_source`/`scan_many`, merge, validate, build feed, heartbeat/publish; no news/docs/curation. |
| `scripts/pipeline/publish.py` | New | Baseline pull/publish loop for modes `full`, `fast`, `enrich`, and `repair`; per-snapshot ETag/contentHash/generatedAt/baseEtag; 409 resolver (max 4 attempts, jittered backoff); rebuild android-feed after merges; curated rebuild helper for full/enrich/intake; state file (0600) of public baseline metadata. |
| `scripts/pipeline/manual_intake.py` | New (optional) | Appendix B validation/build/merge/publish helper; do not implement unless the manual-intake workstream is approved. |
| `scripts/refresh_data.py` | Modify | Add `pull`, `fast-watch`, `enrich`, `publish` (and optional `manual-notice`) subcommands with env defaults and flags from section 3.2; preserve `run`, `snapshot`, `validate`, `curate` behavior and exit codes. |
| `scripts/pipeline/outputs.py` | Modify | Lower `MAX_CURATED_BYTES` to 1,800,000 (and/or validate snapshot encoded size) so nothing that passes validation can be rejected by Worker's 1.8 MB body cap; all checks use UTF-8 encoded byte length, not character count; update tests accordingly. |
| `scripts/pipeline/runner.py` | Modify | `run_snapshot` copies `_data/android-feed.json` to `android-app/app/src/main/assets/android_feed.json` (new constant, 2 h min interval consistent with existing Android snapshot, include in `android` result and content-hash change check); keep `news_feed.json` for old installs; no change to run_refresh semantics beyond relying on pre-pulled `_data`. |
| `scripts/pipeline/scanner.py`, `fetcher.py`, `enrich.py`, `curate.py` | Reuse; modify only if a tested bug fix is required | Keep `scan_source`/`scan_many`, `retry_minutes`, `enrich_notices`, `curate_live`, `content_hash`, gates; do not add alternate scraper or bypass logic. If touching, add regression tests. |
| `scripts/ci/notify_issue.sh` | Modify | Parameterize `ISSUE_LABEL`/`ISSUE_TITLE`, add exit/message case `4` for watchdog; preserve existing defaults/throttling; update shell tests if any. |
| `scripts/ci/watchdog_check.py` | New | Stdlib checks from section 6.2: health, manifest presence/size/etag/checkedAt ages, token expiry, optional dispatch-trigger check; writes Markdown report; no secrets in output. |
| `scripts/ci/secret_scan.sh` | Modify only if needed | Ensure new sensitive patterns/paths (Worker secrets, staging config, keystore) are covered; test scan passes. |
| `scripts/ci/json_paths.py` | Verify | Already emits paths from `run_snapshot`'s `android`/`web` lists; ensure tests confirm both `news_feed.json` and `android_feed.json` are emitted/passed to `commit_main.sh`. |
| `.github/workflows/refresh-data.yml` | Modify | GitHub schedule → 3-hour fallback (`41 */3 * * *`); add `JOBDEDO_WORKER_URL`/`JOBDEDO_INGEST_SECRET` env; add `pull` after prepare, `publish --mode full` (continue-on-error) after refresh on live success codes 0/3; keep data/main commits even if publish fails; final failure/notify with publish outcome; preserve existing inputs/flags/report/issue behavior. |
| `.github/workflows/fast-watch.yml` | New | Per section 3.8: Worker URL + ingest secret + `JOBDEDO_REQUIRE_WORKER=true`, `contents: read`, 10 min timeout, `*/15` GitHub fallback schedule, no data branch writes. |
| `.github/workflows/enrich.yml` | New | Per section 3.8: 12 min timeout, budget 300 s/doc limit 12, `*/30` fallback (`23,53`), `contents: read`. |
| `.github/workflows/watchdog.yml` | New | Per section 6.2: 30 min schedule + dispatch, `actions: read`, `issues: write`, separate issue labels, fails non-zero on code 4. |
| `.github/workflows/manual-notice.yml` | New (optional) | Only with Appendix B; maintainer-gated intake, least permissions, shared publisher, comments result; no secrets echoed. |
| `.github/workflows/ci.yml` | Modify | paths-ignore adds `android-app/app/src/main/assets/android_feed.json`; keep Python/website tests; add Worker tests + `wrangler deploy --dry-run`, Python shell/workflow validation tests; Android compile/unit tests where repo's existing Google Services config permits. |
| `website/.env.example` | New | `VITE_LIVE_DATA_URL=https://<WORKER_SUBDOMAIN>/v1/live`, `VITE_CURATED_DATA_URL=https://<WORKER_SUBDOMAIN>/v1/curated` placeholders. |
| `website/src/lib/live.ts` + `live.test.ts` | Modify | Conditional GET with per-URL ETag, v2 cache envelope/per-URL checkedAt/endpoint, 304 no-parse, validated headers, primary→GitHub Pages fallback, freshness from checkedAt with thresholds 15/60 min, visible 60 s/hidden 5 min polling, visibility refresh; tests per section 4.2. |
| `website/src/lib/curated.ts` + `curated.test.ts` | Modify | Same conditional-GET/cache/fallback/checkedAt design (cache v2/v3 per section 4.3); max 1.8 MB; visible 5 min/hidden 15 min poll; tests. |
| `website/src/lib/data.ts` | Modify | Wire `VITE_CURATED_DATA_URL` primary + `DEFAULT_CURATED_URL` fallback into the curated store; keep existing exports in sync; no duplicate timers/stores. |
| `website/src/components/Fresh.tsx` | Modify | Freshness text from checkedAt/freshness; delayed/stale/unknown and backup/saved-data wording honestly per section 4.4. |
| `android-app/gradle/libs.versions.toml` | Modify | Add stable WorkManager 2.x version + `androidx-work-runtime-ktx`; optionally JUnit 4.13.2 for pure helper tests; no new runtime permissions/services. |
| `android-app/app/build.gradle.kts` | Modify | Add WorkManager dependency; bump `versionCode`/`versionName`; add `JOBDEDO_FEED_URL`/`JOBDEDO_FEED_FALLBACK_URL` build config with escaping; real release signing from env/properties with fail-fast if missing; reject `REPLACE_ME`/non-https in release; never debug keystore for release. |
| `android-app/app/src/main/AndroidManifest.xml` | Modify | Remove `BackgroundFeedSyncService` `<service>`; keep INTERNET/ACCESS_NETWORK_STATE; no foreground-service/exact-alarm/FCM additions. |
| `android-app/app/src/main/java/com/example/data/local/ThemePreferences.kt` | Modify | Defaults from `BuildConfig.FEED_URL`/`FEED_FALLBACK_URL`; persisted per-URL ETag/checkedAt cache (`getFeedCache`/`putFeedCache`) bounded/validated; keep user override + existing prefs. |
| `android-app/app/src/main/java/com/example/data/ingest/FeedIngestor.kt` | Modify | Add remote-only `syncRemoteCatalog(url, ifNoneMatch)` returning Updated/NotModified with bounded 2 MB streaming read, schema/size validation, 304 no-parse, ScanRun logging; extend payload mapping for OFFICIAL_SOURCE/pre-verified news, wire kind mapping, structured date confidence/needsReview preservation, meta, pre-verified firewall bypass; bundled ingest reads `android_feed.json` then `news_feed.json`; keep legacy scan methods only for explicit debug use. |
| `android-app/app/src/main/java/com/example/data/JobAlertRepository.kt` | Modify | Add `remoteSyncMutex`, `runRemoteFeedSync` primary→fallback per-URL ETag persistence, ScanSummary/lastScanLabel; `runLiveFeedScan` remote-only; keep `ensureSeeded` local; no Room schema change. |
| `android-app/app/src/main/java/com/example/notify/FeedSyncScheduler.kt` | New | Unique periodic WorkManager request (15 min, flex 5 min, CONNECTED, exponential backoff 30 s, ExistingPeriodicWorkPolicy.UPDATE), cancel legacy JobScheduler id 7401. |
| `android-app/app/src/main/java/com/example/notify/FeedSyncWorker.kt` | New | CoroutineWorker calling `ensureSeeded` + `runRemoteFeedSync`; retry ≤3 elapsed attempts then failure; cancellation rethrown; logs no secrets. |
| `android-app/app/src/main/java/com/example/notify/BackgroundFeedSyncService.kt` | Delete | Retire after removing manifest entry and all references (`grep -R BackgroundFeedSyncService` must be empty). |
| `android-app/app/src/main/java/com/example/MainActivity.kt` | Modify | Use `FeedSyncScheduler.schedulePeriodicSync(this)` (cancel legacy job); call foreground remote refresh from `onStart`; expose viewModel property. |
| `android-app/app/src/main/java/com/example/ui/viewmodel/JobAlertViewModel.kt` | Modify | Foreground remote sync with 30 s debounce and quiet state; manual refresh uses remote-only path with scanning indicator and honest "Feed synced" wording; no periodic scraping; keep reminders/Firebase untouched. |
| `android-app/app/src/main/assets/android_feed.json` | New (generated) | Built from the same `build_android_feed` output; shipped as offline seed and refreshed in main snapshot; no secrets. Keep `news_feed.json` for old installs. |
| `android-app/app/src/test/...` (pure helper tests) + docs | New/Modify | Tests for wire-kind mapping, URL/ETag/checkedAt validation; update Android README with build properties, signing gates, WorkManager/Doze limitations, manual test matrix; do not modify Firebase setup. |
| `scripts/tests/test_snapshots.py`, `test_android_feed.py`, `test_worker_client.py`, `test_publish_merge.py`, `test_fast_watch.py`, `test_enrich_cli.py`, `test_workflows.py` (or equivalent) | New | Cover sections 3.9, 4.x, 5.7, 6.2; fixture HTTP/client tests no real network; workflow YAML/cron/secret-name assertions. |
| `docs/SOURCE_REVIEW_LOG.md`, `docs/SETUP.md`/READMEs | New/Modify | Record Appendix A reviews; document operator runbook, placeholders, token rotation, Play release steps; explicitly note `extras/cloudflare-backend.patch` is rejected/not to be applied. |

No application code or configuration outside this list is required. The old `extras/cloudflare-backend.patch` and existing Firebase/Google Services setup are not modified. If implementation discovers a necessary deviation (e.g., WorkManager stable version or curated byte cap), update this guide and tests in the same PR with the reason—don't silently diverge.
