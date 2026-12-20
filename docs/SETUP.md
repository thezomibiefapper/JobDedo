# JobDedo Zero-Cost Live Delivery: Setup & Operations

This project runs on **$0/month with no credit card**, using **Cloudflare Workers Free + D1 Free** and **GitHub Actions Free + GitHub Pages Free**.

> **Rejected prior art:** Do **not** apply or use `extras/cloudflare-backend.patch` (old 6-hour scraping loop, duplicate scraper, placeholder D1 id). Use the implementation documented in [`docs/ZERO_COST_CLOUDFLARE_GITHUB_IMPLEMENTATION.md`](ZERO_COST_CLOUDFLARE_GITHUB_IMPLEMENTATION.md).

## Architecture

- **Primary edge (Cloudflare Worker + D1 Free):** `cloudflare-worker/` stores four prebuilt snapshots (`live`, `curated`, `news`, `android-feed`) as raw text strings with semantic ETags, `X-JobDedo-Checked-At` heartbeats, constant-time Bearer ingest auth, `baseEtag` optimistic locking (409 on stale writes), and 3 UTC cron triggers dispatching GitHub workflows.
- **Compute lanes (GitHub Actions Free):**
  - `fast-watch.yml` (Worker cron `*/5 * * * *`, GitHub fallback `*/15 * * * *`): conditional listing scans of healthy tier-1 sources, publishes `live` and `android-feed`.
  - `enrich.yml` (Worker cron `3,13,23,33,43,53 * * * *`, GitHub fallback `23,53 * * * *`): reads pending official notice PDFs/pages, rebuilds `curated`, publishes `live`, `curated`, and `android-feed`.
  - `refresh-data.yml` (Worker cron `7 * * * *`, GitHub fallback `17 * * * *`): full scan + news verification + enrichment + curation, publishes all four snapshots to the Worker, then updates the `data` branch (GitHub Pages fallback) and `main` offline website fallback assets (`website/src/data/generated/live.fallback.json`, `website/src/data/news-feed.json`). Android syncs internally on-device and receives no bot commits.
  - `watchdog.yml` (`*/30 * * * *`): checks `/health`, `/v1/manifest` ages/sizes/ETags, `GITHUB_DISPATCH_TOKEN_EXPIRES_AT`, and Worker dispatch trigger source; opens/closes the separate `delivery-watchdog` issue.
- **Clients:**
  - **Android (primary target):** WorkManager 15-minute periodic remote-only sync + immediate foreground sync (30 s debounce) reading `/v1/android-feed` with persisted per-URL ETag/304 caching and GitHub Pages fallback.
  - **Website:** polls `/v1/live` (60 s visible / 5 min hidden) and `/v1/curated` (5 min visible / 15 min hidden) with per-URL ETag/304 caching and GitHub Pages fallback.

## Placeholders (never commit real ids, tokens, or keystores)

| Placeholder | Where set |
|---|---|
| `<WORKER_BASE_URL>` | GitHub repo variable `JOBDEDO_WORKER_URL` (no trailing slash), website `VITE_LIVE_DATA_URL`/`VITE_CURATED_DATA_URL`, Android `JOBDEDO_FEED_URL` |
| `<D1_DATABASE_ID>` | Local deployment copy of `cloudflare-worker/wrangler.jsonc` (keep placeholder in git) |
| `<GITHUB_OWNER>/<GITHUB_REPO>` | `cloudflare-worker/wrangler.jsonc` `vars.GITHUB_REPO` |
| `<INGEST_SECRET>` | Worker secret `INGEST_SECRET` and GitHub secret `JOBDEDO_INGEST_SECRET` (`openssl rand -hex 32`) |
| `<GITHUB_DISPATCH_TOKEN>` | Worker secret `GITHUB_DISPATCH_TOKEN` only (fine-grained PAT, this repo only, Actions read/write, Metadata read-only, expiry <= 90 days) |
| `GITHUB_DISPATCH_TOKEN_EXPIRES_AT` | GitHub repo variable (`YYYY-MM-DD`) for watchdog rotation reminders |
| `<FALLBACK_FEED_URL>` | Android `JOBDEDO_FEED_FALLBACK_URL` (`https://<owner>.github.io/<repo>/android-feed.json`) |

## Rollout sequence

1. **Create D1 & apply schema:**
   ```bash
   cd cloudflare-worker
   npm install
   npx wrangler login
   npx wrangler d1 create jobdedo-data
   # Put printed database_id and GITHUB_REPO in your local wrangler.jsonc (do not commit the real database_id)
   npx wrangler d1 migrations apply jobdedo-data --remote
   ```
2. **Deploy Worker without triggers first**, then set secrets:
   - Temporarily comment out/omit `triggers` in your local `wrangler.jsonc`.
   - `npx wrangler deploy`
   - `npx wrangler secret put INGEST_SECRET`
   - `npx wrangler secret put GITHUB_DISPATCH_TOKEN`
3. **Configure GitHub Variables/Secrets:**
   - Variables: `JOBDEDO_WORKER_URL`, `GITHUB_DISPATCH_TOKEN_EXPIRES_AT` (optional pause switches: `REFRESH_ENABLED`, `SNAPSHOT_ENABLED`, `FAST_WATCH_ENABLED`, `ENRICH_ENABLED`).
   - Secret: `JOBDEDO_INGEST_SECRET` (same value as Worker `INGEST_SECRET`).
4. **Bootstrap snapshots:** manually run **Actions → Refresh data** (`mode=live`) once so all four snapshots exist in D1 and fallback files commit to `data` and `main`. Verify `GET /health`, `GET /v1/manifest`, 304 behavior, and unauthenticated `POST /v1/ingest?name=live` returning 401.
5. **Enable crons:** uncomment the 3 `triggers.crons` entries in `wrangler.jsonc`, re-run `npx wrangler deploy`, and verify `workflow_dispatch` runs appear in Actions and `delivery-watchdog` passes.
6. **Cut over website:** set `VITE_LIVE_DATA_URL=<WORKER_BASE_URL>/v1/live` and `VITE_CURATED_DATA_URL=<WORKER_BASE_URL>/v1/curated` in Cloudflare Pages (or your static host) build environment and redeploy.
7. **Ship Android release:** see [`android-app/README.md`](../android-app/README.md) for upload keystore signing, placeholder URL guard, Internal Testing verification, and staged Play Store rollout.

## Weekly D1 audit & token rotation

```bash
cd cloudflare-worker
npx wrangler d1 execute jobdedo-data --remote --command \
  "SELECT name, etag, content_hash, generated_at, checked_at, size, updated_at FROM snapshots ORDER BY name;"
npx wrangler d1 execute jobdedo-data --remote --command \
  "SELECT name, result, COUNT(*) AS n FROM ingest_runs WHERE created_at >= strftime('%Y-%m-%dT%H:%M:%SZ','now','-1 day') GROUP BY name, result ORDER BY n DESC;"
```

- Rotate `GITHUB_DISPATCH_TOKEN` before the 14-day watchdog warning (create replacement first, `wrangler secret put GITHUB_DISPATCH_TOKEN`, update `GITHUB_DISPATCH_TOKEN_EXPIRES_AT`, confirm `workflow_dispatch` runs succeed, then revoke old token).
- Emergency stop: set `FAST_WATCH_ENABLED=false`, `ENRICH_ENABLED=false`, `REFRESH_ENABLED=false`, `SNAPSHOT_ENABLED=false` in GitHub repo variables and/or remove `triggers.crons` and redeploy Worker.

## Honest delivery limits

- Latency work improves delivery for **reachable** healthy tier-1 official sources; it does not bypass `robots.txt`, WAFs, CAPTCHAs, or 403/404 sites (see [`docs/SOURCE_REVIEW_LOG.md`](SOURCE_REVIEW_LOG.md)).
- Website visible tabs normally see healthy-source notices within a few minutes (60 s live poll); GitHub Pages fallback refreshes hourly when Worker cron is unavailable.
- Android foreground open/refresh syncs immediately; background WorkManager sync (15 min minimum) is best-effort under Doze, App Standby, battery savers, and OEM task killers (no FCM or foreground service is used).
- Watch the Cloudflare Workers Free cap (100,000 requests/day, including 304s).
