# JobDedo Android Feed Worker (Standalone 5-Minute Backend)

An independent Cloudflare Worker owned by `android-app/` that fetches verified live RSS feeds and fast official Indian government portals **every 5 minutes** (`*/5 * * * *`), completely separate from the website and GitHub Actions.

The website (or any future client) can pull directly from this Worker later via `GET /v1/android-feed`.

## Endpoints
- `GET /v1/android-feed` (alias `/android-feed.json`) — returns `schemaVersion: 1` JSON matching `AndroidFeedContract.kt`, with `ETag`, `304 Not Modified`, and `X-JobDedo-Checked-At`.
- `GET /health` — health and freshness metadata.
- `POST /v1/refresh` — manual refresh (`Authorization: Bearer <REFRESH_SECRET>`).

## Deploy (2 minutes on Cloudflare free tier)
```bash
cd android-app/feed-worker
npx wrangler login
npx wrangler kv namespace create ANDROID_FEED_KV
# Paste the returned id into wrangler.jsonc -> kv_namespaces[0].id
npx wrangler secret put REFRESH_SECRET   # >= 24 random chars
npx wrangler deploy
```

Then trigger the first snapshot and pass the Worker URL when building the Android release:
```bash
curl -X POST -H "Authorization: Bearer <REFRESH_SECRET>" https://<your-worker>.workers.dev/v1/refresh
cd ..
./gradlew bundleRelease -PJOBDEDO_FEED_URL=https://<your-worker>.workers.dev/v1/android-feed
```

## Live Deployment
- **Worker URL:** `https://jobdedo-android-feed.albertgomez601.workers.dev`
- **Feed endpoint:** `https://jobdedo-android-feed.albertgomez601.workers.dev/v1/android-feed` (alias `/android-feed.json`)
- **Health endpoint:** `https://jobdedo-android-feed.albertgomez601.workers.dev/health`
- **KV namespace:** `ANDROID_FEED_KV` (`e56305da69464b1299e62c0586ad5c0b`)
- **Cron schedule:** `*/5 * * * *` (independent of GitHub Actions and the website's Cloudflare account)
- Wired as the default `JOBDEDO_FEED_URL` in `android-app/app/build.gradle.kts` (override with `-PJOBDEDO_FEED_URL=...`).

## Notes
- Android also retains **direct on-device fallback** if the Worker is unreachable or stale: 7 live RSS feeds + 26 official portals **every 5 minutes while open** and **every 15 minutes in the background via WorkManager** (Android's OS-enforced minimum periodic interval).
- This Worker delivers a true 24/7 **5-minute edge feed** with tiny `304` responses to save battery and mobile data.
