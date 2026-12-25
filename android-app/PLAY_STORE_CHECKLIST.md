# JobDedo Android — Play Store Release Checklist

Everything in code is verified and green (`testDebugUnitTest`, `assembleDebug`, emulator smoke test on API 37, and GitHub Actions CI). Complete the owner-only items below before uploading an AAB to Google Play Console.

## 1. Finalize App Identity (Irreversible After First Upload)
- Package name is set to `applicationId = "in.jobdedo.app"` in `android-app/app/build.gradle.kts`.
- In Firebase Console (**Project Settings → Your apps → Add app → Android**), register `in.jobdedo.app` and add the **upload key** + **Play App Signing** SHA-1 and SHA-256 fingerprints. (Existing Android app package names cannot be edited in Firebase; adding a new Android app inside the same Firebase project preserves your Firestore database, Auth users, and `recaptcha_site_key`.)
- Download the real `google-services.json` and place it at `android-app/app/google-services.json` (gitignored; never commit it).
- Verify `recaptcha_site_key` in `android-app/app/src/main/res/values/firebase_applet_config.xml` is authorized for the final package name.

## 2. Independent 5-Minute Android Feed Worker (Deployed)
- Deployed on a dedicated Cloudflare account (separate from the website and GitHub Actions) at `https://jobdedo-android-feed.albertgomez601.workers.dev` (`*/5 * * * *` cron, KV `ANDROID_FEED_KV` = `e56305da69464b1299e62c0586ad5c0b`).
- Wired as the default `JOBDEDO_FEED_URL` (`https://jobdedo-android-feed.albertgomez601.workers.dev/v1/android-feed`) in `android-app/app/build.gradle.kts` with `ETag`/`304 Not Modified` caching.
- If the Worker is unreachable or stale, Android automatically falls back to direct on-device polling of 7 live HTTP 200 RSS feeds + 26 official govt portals (**every 5 minutes while open** and **every 15 minutes in background via WorkManager**).
- The website can later pull directly from that Android-owned feed endpoint.

## 3. Release Signing & Build
Set environment variables or Gradle properties (never commit keys):
- `JOBDEDO_KEYSTORE_FILE`
- `JOBDEDO_KEYSTORE_PASSWORD`
- `JOBDEDO_KEY_ALIAS`
- `JOBDEDO_KEY_PASSWORD`

Build and test the signed Play bundle:
```bash
cd android-app
./gradlew bundleRelease
```
- Optional hardening: flip `isMinifyEnabled = true` and `isShrinkResources = true` in `android-app/app/build.gradle.kts` (`proguard-rules.pro` already keeps Firestore and `kotlinx.serialization` models), then smoke-test the signed release build on a physical device before rolling out.

## 4. Play Console Policy & Store Listing
- **Privacy Policy URL:** `https://jobdedo.pages.dev/#/privacy` (contact email set to `albertgomez601@gmail.com`).
- **Account Deletion URL:** `https://jobdedo.pages.dev/#/privacy` (documents the in-app **Delete account & cloud data** control and Sheet erasure contact).
- **Data Safety Form:** Declare optional Google Sign-In collecting name, email, and user ID (stored in Firebase Auth/Firestore + login log Sheet), plus synced watches/eligibility profile saved when signed in; no ads, no location, no contacts, no selling of data.
- **Government Disclaimer:** Clearly state JobDedo is an independent student utility not affiliated with any government entity, linking to official portals.
- **Background Sync Note:** WorkManager runs at 15m/5m-flex (best effort under Doze/App Standby/OEM battery savers); no exact-alarm or foreground-service permissions are declared.

## 5. Security Follow-Up
- Rotate the Google OAuth Client Secret previously pasted into chat if it has not been rotated yet.
- For `website/public/_headers`, add your deployed Worker origin to `Content-Security-Policy-Report-Only` `connect-src` before promoting CSP to enforced mode.
