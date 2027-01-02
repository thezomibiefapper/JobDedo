# JobDedo Android — Play Store Release Checklist

Everything in code is verified and green (`testDebugUnitTest`, `assembleDebug`, emulator smoke test on API 37, and GitHub Actions CI). Complete the owner-only items below before uploading an AAB to Google Play Console.

## 1. Finalize App Identity (Irreversible After First Upload)
- Package name is set to `applicationId = "in.jobdedo.app"` in `android-app/app/build.gradle.kts`.
- In Firebase Console (**Project Settings → Your apps → Add app → Android**), register `in.jobdedo.app` and add the **upload key** + **Play App Signing** SHA-1 and SHA-256 fingerprints. (Done for upload key on `jobdedo-79d5c`; add Play App Signing SHAs after first upload.)
- Download the real `google-services.json` and place it at `android-app/app/google-services.json` (gitignored; never commit it).
- Release App Check uses **Play Integrity** (`PlayIntegrityAppCheckProviderFactory` — no stale reCAPTCHA site key). Enable Firebase App Check API and register Play Integrity in `jobdedo-79d5c` before enforcing App Check.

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
- **R8 minification is enabled** (`isMinifyEnabled = true`, `isShrinkResources = true` in `android-app/app/build.gradle.kts`). For every release upload, also upload `android-app/app/build/outputs/mapping/release/mapping.txt` to Play Console (App Bundle Explorer → Deobfuscation file) so Java/Kotlin crashes and ANRs are deobfuscated.
- The AAB still contains two tiny prebuilt AndroidX native libraries (`libandroidx.graphics.path.so`, `libdatastore_shared_counter.so`). They are shipped pre-stripped with no debug symbols, so AGP does not emit `native-debug-symbols.zip`; Play Console's native-symbol warning is informational for these and requires no upload. If a future dependency adds unstripped native code, `ndk { debugSymbolLevel = "FULL" }` will emit the symbols zip under `android-app/app/build/outputs/native-debug-symbols/release/` for upload.
- Smoke-test the signed release APK (not just debug) on a device/emulator after changing ProGuard/R8 rules, especially Google Sign-In, Firestore sync, and navigation.

## 4. Play Console Policy & Store Listing
- **Privacy Policy URL:** `https://jobdedo.pages.dev/#/privacy` (updated for Firebase Auth, Firestore, Google Sheet, Firebase AI Logic Gemini, Play Integrity, Cloudflare feed Worker, contact email `albertgomez601@gmail.com`).
- **Account Deletion URL:** `https://jobdedo.pages.dev/#/delete-account` (standalone public page documenting immediate in-app deletion + email request path for uninstalled apps / Sheet row erasure within 7 days).
- **Data Safety Form:** Declare optional Google Sign-In collecting name, email, and user ID (stored in Firebase Auth/Firestore + login log Sheet), synced watches/eligibility profile when signed in, and optional on-tap Gemini AI prompts (exam metadata + optional eligibility profile via Firebase AI Logic); no ads, no location, no contacts, no selling of data.
- **Government Disclaimer:** Clearly state JobDedo is an independent student utility not affiliated with any government entity, linking to official portals.
- **Background Sync Note:** WorkManager runs at 15m/5m-flex (best effort under Doze/App Standby/OEM battery savers); no exact-alarm or foreground-service permissions are declared.

## 5. Security Follow-Up
- Rotate the Google OAuth Client Secret previously pasted into chat if it has not been rotated yet.
- For `website/public/_headers`, add your deployed Worker origin to `Content-Security-Policy-Report-Only` `connect-src` before promoting CSP to enforced mode.
