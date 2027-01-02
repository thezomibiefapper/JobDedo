# jobalert — The Exam Hall (Android)

Ad-free Indian government exam & job deadline tracker built with **Kotlin**, **Jetpack Compose**, **Room**, **Live RSS Ingestion**, and optional **Google Sign-In + Firebase Firestore Cloud Sync**.

## Design System — The Exam Hall
- **Day Exam Paper (`#F3EFE4`)** with dot-grid texture, blue-black ink (`#12132B`), OMR pink (`#E5326B`), highlighter yellow (`#FFD447`), verified stamp green (`#0E7A5F`), sharp 4dp corners, ink rules, and crisp offset shadows.
- **Night Before Lamp (`#0F1324`)** one-tap dark toggle for late-night revision sessions.
- **Typography**: Bundled Bricolage Grotesque, Instrument Serif, Instrument Sans, and IBM Plex Mono.

## Core Capabilities
- **Today's Answer Sheet & Interactive OMR Bubble Strips**: Tap any day bubble before a deadline to pick a lead time (1–90 days) and schedule a quiet 09:00 IST native notification.
- **42 Exam Hubs & Perforated Admit Cards**: Dedicated hubs for UPSC, SSC, GATE (with XH / CS / EC / EE / ME / CE / M.Tech paper tabs), UGC NET, IBPS, RRB, Defence, and State PSCs.
- **Live On-Device RSS Ingestor + Offline Room Cache**: Fetches enabled Tier-1 official and Tier-2 discovery feeds with `ETag`/`Last-Modified` conditional requests, Indian date/stage extraction, and fuzzy deduplication.
- **Calendar, `.ics` Export & Shareable Admit Card PNG**: Interactive month grid with OMR event markers, Android Calendar insertion, `.ics` export, and high-res Admit Card PNG sharing.
- **⌘K Quick Command Search**: Fuzzy instant jump across exam families, notices, sources, and quick actions.
- **Operator Verification Desk**: Review reported notices, resolve conflicting dates, edit dates/stages with revision logs, approve/cancel/reject/merge duplicates, and publish manual official notices.
- **Local-First + Optional Google Cloud Sync**: Works completely offline with zero login; optional Google Sign-In in **Watches** syncs active watches across devices via Firestore.

## Live Feed Delivery (Zero-Cost Worker + WorkManager)

Since `1.1.0` (`versionCode = 2`), Android uses **remote-only conditional feed sync** (no on-device HTML/RSS scraping in the periodic path, no FCM, no foreground service, no exact alarm):

- **Foreground:** opening or returning to the app triggers an immediate remote sync (30 s debounce).
- **Background:** `FeedSyncScheduler` schedules unique periodic `WorkManager` work (`jobdedo-feed-sync-v1`, 15 min minimum interval, 5 min flex, `NetworkType.CONNECTED`, 30 s exponential backoff) and cancels legacy `JobScheduler` job id `7401`.
- **Caching & fallback:** per-URL `ETag` and `X-JobDedo-Checked-At` are persisted in DataStore (`feed_etag_cache_json`, max 4 URLs). On primary failure, the repository falls back to `FEED_FALLBACK_URL` (`android-feed.json` on GitHub Pages) using that URL's own ETag. Offline first launch seeds `assets/android_feed.json` (falling back to legacy `assets/news_feed.json`).
- **Honest WorkManager limits:** periodic background execution is inexact and may be deferred by Doze, App Standby buckets, battery savers, or OEM task killers; force-stopping the app blocks work until next launch.

## Build Configuration & Play Store Release Gates

Pass these via Gradle properties (`-P...`), `gradle.properties`, or environment variables (never commit real hostnames, keystores, or passwords):

| Property / Env Var | Purpose |
|---|---|
| `JOBDEDO_FEED_URL` | Primary feed endpoint (`https://<WORKER_SUBDOMAIN>/v1/android-feed`) |
| `JOBDEDO_FEED_FALLBACK_URL` | Static backup endpoint (`https://<owner>.github.io/<repo>/android-feed.json`) |
| `JOBDEDO_KEYSTORE_FILE` | Path to Play upload keystore (`.jks`/`.keystore`, outside git) |
| `JOBDEDO_KEYSTORE_PASSWORD` | Upload keystore password |
| `JOBDEDO_KEY_ALIAS` | Upload key alias |
| `JOBDEDO_KEY_PASSWORD` | Upload key password |

Release tasks (`preReleaseBuild`, `bundleRelease`, `assembleRelease`, `validateSigningRelease`) run `verifyReleaseConfig`, which **fails fast** if `FEED_URL`/`FEED_FALLBACK_URL` contain `REPLACE_ME`/`YOUR_WORKER`, do not use `https://`, or if real release signing properties are missing. Debug signing is never used for release builds.

Release builds have R8 minification and resource shrinking enabled. Every release upload needs the generated `app/build/outputs/mapping/release/mapping.txt` uploaded to Play Console as the deobfuscation file; keep that mapping file for the release version before cleaning `build/`. The bundled AndroidX `.so` files are pre-stripped, so no native debug symbols zip is produced for them.

```bash
cd android-app
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
./gradlew :app:bundleRelease   # requires real JOBDEDO_FEED_URL + release signing env vars
# Play Console deobfuscation file:
# app/build/outputs/mapping/release/mapping.txt
```

*(Place your team-provided `google-services.json` in `android-app/app/` for full Firebase/Google Services builds; never commit it.)*

### Google Sign-In & Owner Google Sheet Sync

- **Credential Manager:** interactive sign-in requests `GetSignInWithGoogleOption` and accepts both Google credential subtypes (`TYPE_GOOGLE_ID_TOKEN_CREDENTIAL` and `TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL`), falling back to `GetGoogleIdOption` when needed.
- **Signing certificate:** register the SHA-1 of every build variant you install (`keytool -list -v -keystore <keystore> -alias <alias>`) for package `in.jobdedo.app` in Firebase project `jobdedo-79d5c`, then download the updated `google-services.json`. Registered hashes include the release upload key SHA-1 `E6:5E:E9:02:63:AE:00:D2:10:F7:19:DC:D2:27:78:A8:2F:2B:13:AF` and the local default debug keystore SHA-1 `83:1E:01:DD:06:B3:09:4F:FC:28:6A:24:58:EE:93:6C:00:A6:CD:7`. If your machine generates a different `~/.android/debug.keystore`, add its SHA-1 too, otherwise debug sign-in fails with `DEVELOPER_ERROR` / API exception 10.
- **Sheet sync:** Android sends Firebase `idToken`, a fresh Google `googleIdToken`, profile fields, sign-in count, IST timestamp, and saved exam names to the configured Apps Script webhook. Returning sessions fetch a fresh `googleIdToken` via Credential Manager automatically. If the owner Sheet script predates the profile columns, paste and redeploy `GoogleSheetLeadSync.APPS_SCRIPT_TEMPLATE` in the Sheet's Apps Script editor.

## Manual / Device Test Matrix

1. First launch offline seeds `android_feed.json` only when Room has zero notices; legacy `news_feed.json` remains accepted.
2. Opening the app fetches `200`, persists ETag/checkedAt per URL; next sync sends `If-None-Match` and gets `304` (no DB write, no body parse).
3. Blocking primary falls back to GitHub Pages `android-feed.json` with its own ETag; blocking both leaves Room intact and retries cleanly.
4. Malformed feed payload leaves existing Room data and persisted ETag untouched.
5. Foreground refresh is debounced within 30 s and does not run concurrently with manual refresh.
6. Upgrade from `1.0.0` cancels legacy JobScheduler job `7401` and schedules WorkManager (`adb shell dumpsys jobscheduler | grep -i -A8 "in.jobdedo.app"`, `adb logcat -s FeedSyncWorker`).
7. Verify zero RSS/HTML requests are made during periodic or foreground sync.
