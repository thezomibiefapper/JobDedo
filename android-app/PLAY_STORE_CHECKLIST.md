# JobDedo Android — Play Store Release Checklist

Everything in code is verified and green (`testDebugUnitTest`, `assembleDebug`, emulator smoke test on API 37, and GitHub Actions CI). Complete the owner-only items below before uploading an AAB to Google Play Console.

## 1. Finalize App Identity (Irreversible After First Upload)
- Confirm or replace `applicationId = "com.aistudio.jobalert.xmqkvr"` in `android-app/app/build.gradle.kts`.
- Register that exact package name in Firebase Console and add the **upload key** + **Play App Signing** SHA-1 and SHA-256 fingerprints.
- Download the real `google-services.json` and place it at `android-app/app/google-services.json` (gitignored; never commit it).
- Verify `recaptcha_site_key` in `android-app/app/src/main/res/values/firebase_applet_config.xml` is authorized for the final package name.

## 2. Production Feed Endpoint & Worker (Optional Speed Upgrade)
- Default live fallback is already working: `https://thezomibiefapper.github.io/JobDedo/android-feed.json`, backed by 15m/60m direct on-device RSS + official portal fetching.
- For sub-15m edge delivery, deploy `cloudflare-worker/` (replace `<D1_DATABASE_ID>` and `<GITHUB_OWNER>/<GITHUB_REPO>` in `wrangler.jsonc`, apply D1 migrations, set `INGEST_SECRET` and `GITHUB_DISPATCH_TOKEN`), and set GitHub repo vars/secrets (`JOBDEDO_WORKER_URL`, `JOBDEDO_INGEST_SECRET`, `GITHUB_DISPATCH_TOKEN_EXPIRES_AT`).
- Pass `-PJOBDEDO_FEED_URL=https://<your-worker>/v1/android-feed` (or set it to the GitHub Pages `android-feed.json` URL if launching without a Worker) to satisfy `verifyReleaseConfig`.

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
- **Privacy Policy URL:** `https://jobdedo.pages.dev/#/privacy` (also replace `hello@jobalert.example` in `website/src/pages/Info.tsx` with your real support email first).
- **Account Deletion URL:** `https://jobdedo.pages.dev/#/privacy` (documents the in-app **Delete account & cloud data** control and Sheet erasure contact).
- **Data Safety Form:** Declare optional Google Sign-In collecting name, email, and user ID (stored in Firebase Auth/Firestore + login log Sheet), plus synced watches/eligibility profile saved when signed in; no ads, no location, no contacts, no selling of data.
- **Government Disclaimer:** Clearly state JobDedo is an independent student utility not affiliated with any government entity, linking to official portals.
- **Background Sync Note:** WorkManager runs at 15m/5m-flex (best effort under Doze/App Standby/OEM battery savers); no exact-alarm or foreground-service permissions are declared.

## 5. Security Follow-Up
- Rotate the Google OAuth Client Secret previously pasted into chat if it has not been rotated yet.
- For `website/public/_headers`, add your deployed Worker origin to `Content-Security-Policy-Report-Only` `connect-src` before promoting CSP to enforced mode.
