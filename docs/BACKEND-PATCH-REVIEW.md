# Review of `jobdedo-cloudflare-backend.patch` (the other session's work)

The patch applies cleanly to `ff8496b` and passes its own tests (154 Python, 58 website/Worker). It is careful engineering and follows the
original plan (Worker + D1 + signed ingest). Its original is kept untouched in `extras/cloudflare-backend.patch`.
It was **not applied as a whole**, for the reasons below, but its best idea was ported and tested.

## Pitfalls found

| # | Pitfall | Why it matters here |
|---|---|---|
| 1 | Scrapes **every 6 hours** (Cloudflare cron `37 0,6,12,18`), news verifier stays **daily** | You asked for hourly. Not delivered. |
| 2 | Everything ships **OFF / dry-run**; a 3-step manual rollout with D1 flags | Not "up and running"; easy to stall for a non-technical owner |
| 3 | `wrangler.jsonc` contains placeholder `database_id: 0000...` (also in `staging`) | `wrangler deploy` fails until edited |
| 4 | Needs a GitHub **PAT with 90-day expiry** for the Cloudflare->GitHub trigger, plus 3 more secrets | A "string": silently stops when the PAT expires |
| 5 | Data lives in D1, **no commits** to the repo; GitHub disables scheduled workflows after **60 days without repo activity**, and the `watchdog.yml` that should notice is itself a scheduled workflow | Failure can become invisible |
| 6 | Moves hosting from **Pages** (`jobdedo.pages.dev`) to a Worker (`*.workers.dev`) | URL changes; Android/links/Google OAuth origins need re-pointing |
| 7 | Actions pinned to `@v4`/`ubuntu-latest`; `npm ci --legacy-peer-deps` | Weaker supply-chain posture; hides a peer-dependency conflict |
| 8 | Its own docs say "verify on first deploy": D1 batch counted as one query, 10 ms CPU | Free-tier assumptions are unproven |
| 9 | Android Kotlin (`CatalogSync.kt`) + Gradle edits written **without a toolchain** (admitted) | Can break the APK build; I cannot compile Android either |
| 10 | Duplicates a second scraper (`scraper/`) next to `scripts/pipeline/`; same filenames (`ci.yml`, `dependabot.yml`, `vitest.config.ts`, `_headers`, `Sources.tsx`, `main.tsx`) | Naive merge = two pipelines racing and conflicting workflows |

## What was incorporated

* **Document pass** (`scripts/pipeline/docdates.py`, `detail.py`, new `enrich.py`): reads each new notice's own PDF/page in a resource-limited
  subprocess and extracts dates next to explicit cues; fee deadlines, age cut-offs and conflicting dates are dropped. 81 of its tests ported
  and passing, plus 11 new tests for the integration. Fetcher extended (raw bytes, per-call size limit).
* The site shows those dates on each official notice ("Apply by 20 Jan 2027", labelled as read from the notice).

## What is deliberately left for later

* Deriving the curated **Board / Recent / Calendar** from live notices, with owner edits winning (`base_hash`) and corrigendum supersede logic.
  That needs the D1-style revision model; it is the largest remaining feature and should be a separate, reviewed change.
* The Worker + D1 backend itself. Adopt it only if you want user accounts/reminders later. It does not depend on this pipeline.
