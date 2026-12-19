# JobDedo

**Ad-free exam and career copilot for Indian government exam aspirants.** It pairs hourly-refreshed official exam deadlines with deterministic eligibility checks, a 12-domain syllabus overlap calculator, and a $0/month career roadmap across Web and Android.

![JobDedo Screenshot](https://img.shields.io/badge/Version-2.0.0-blue.svg)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)
![GitHub repo size](https://img.shields.io/github/repo-size/thezomibiefapper/JobDedo)
![GitHub Actions workflow](https://img.shields.io/github/actions/workflow/thezomibiefapper/JobDedo/refresh-data.yml)

## Key capabilities

- **Zero login wall:** Personal Candidate Slip (DOB, 28 degree codes, DoPT category relaxation, 36 States/UTs), syllabus checklists, and saved deadlines stay on-device (`localStorage` on Web, `DataStore`/`Room` on Android).
- **OMR countdown strips & `.ics` export:** Choose lead times (`30d`, `14d`, `7d`, `3d`, `1d`) on any exam card and export `.ics` calendar milestones, plus native `09:00 IST` alarms on Android.
- **12-domain syllabus overlap radar:** Computes deterministic syllabus transfer (`% overlap`, shared subjects, and extra subjects) across 126+ tracked exam and job families.
- **$0/month Career Compass:** Matches qualifications to official distance degrees (IGNOU, DU SOL), paid apprenticeships (NATS 2.0, NAPS), and free government courses (SWAYAM/NPTEL, NIELIT), with `.txt` roadmap export.
- **Exam Hall & Night Before themes:** Cream paper (`#F6F2EA`) and midnight lamp (`#111420`) themes with synthesized Web Audio UI cues.
- **News feed with triple verification:** Daily headlines (Admit Card, Result, Notification, Answer Key) discovered from official sources, cross-checked against Google News RSS, and verified against conducting body portals. Triple-Verified, Double-Verified, and Held tiers.
- **Live data dashboard:** Sources page shows health status per source, with last-checked timestamps and ETag caching.

## Get started

### Website (`website/`)

Requires Node.js and npm.

```bash
cd website
npm install
npm run dev      # Start local Vite dev server
npm run build    # Build production bundle in website/dist/
```

### Android app (`android-app/`)

Open `android-app/` in Android Studio (JDK 21, `compileSdk = 36`, `minSdk = 26`), or build from the command line:

```bash
cd android-app
./gradlew assembleDebug testDebugUnitTest
```

> **Note:** To enable optional Google Sign-In or Firestore watch sync on Android, place your `google-services.json` inside `android-app/app/`.

### Data pipeline (scripts)

The hourly data pipeline fetches, verifies, and publishes exam data. See the [Scripts CLI reference](#scripts-cli) below.

```bash
cd jobdedo
python scripts/refresh_data.py run --mode dry-run
python scripts/refresh_data.py snapshot --force
python scripts/refresh_data.py publish --mode full
```

## Repository structure

```text
.
├── website/                 # React 19, TypeScript, Vite 7, Tailwind CSS
│   ├── src/                 # React components, data layers, stores
│   ├── data/                # Bundled static JSON (sources, families, notices, etc.)
│   ├── lib/                 # Data stores (live.ts, curated.ts), types, utils
│   └── pages/               # Page components
├── android-app/             # Kotlin, Jetpack Compose, Room, DataStore, Firebase (optional)
│   └── app/                 # App source code
├── scripts/                 # Python data pipeline and tests
│   ├── pipeline/            # Pipeline stages: fast_watch, enrich, curate, publish, outputs
│   └── tests/               # pytest test suite
├── cloudflare-worker/       # Cloudflare Worker + D1 (free tier) API backend
│   ├── src/                 # Worker entry point (index.ts)
│   └── wrangler.jsonc       # Worker configuration
├── docs/                    # Setup and architecture documentation
│   ├── SETUP.md             # Deployment and operations guide
│   ├── FIX_PLAN.md          # Plan to close the curated-layer gap
│   └── SOURCE_REVIEW_LOG.md # Source review and TLS fallback log
└── extras/                  # Patches and configs
    └── cloudflare-backend.patch
```

## How data updates work

Every hour, a GitHub Action scans official recruitment portals, verifies headlines, extracts dates from notice documents, and publishes `live.json`, `curated.json`, and `feed.xml` to the `data` branch on GitHub Pages. Both the web and Android clients read from it with no secrets required.

### Data flow

1. **`live.json`** — Sources page, "Fresh" strip, and official notices with extracted dates (`scripts/pipeline/`).
2. **`curated.json`** — Calendar, exam pages, board, and recent views, combining official notices with manual overrides in `website/src/data/overrides.json` and an offline fallback at `website/src/data/generated/curated.fallback.json`.
3. **`android-feed.json`** — Hourly feed for Android app, with per-URL ETag/304 caching.
4. **`news_feed.json`** — Daily news feed with triple verification (official + Google News + conducting body probe).

The pipeline runs on three cron schedules:

| Cron | Trigger | Purpose |
|---|---|---|
| `*/5 * * * *` (fast-watch) | Worker cron `*/5 * * * *` | Conditional listing scans of healthy tier-1 sources, publishes `live` and `android-feed`. |
| `3,13,23,33,43,53 * * * *` (enrich) | Worker cron `3,13,23,33,43,53 * * * *` | Reads pending official notice PDFs/pages, rebuilds `curated`, publishes all snapshots. |
| `7 * * * *` (full) | Worker cron `7 * * * *` | Full scan + news verification + enrichment + curation, publishes all four snapshots. |

### Snapshots stored in Cloudflare D1 Free

Four prebuilt snapshots as raw text strings with semantic ETags, `X-JobDedo-Checked-At` heartbeats, constant-time Bearer ingest auth, `baseEtag` optimistic locking (409 on stale writes), and 3 UTC cron triggers dispatching GitHub workflows.

### Clients

- **Android:** WorkManager 15-minute periodic remote-only sync + immediate foreground sync (30 s debounce) reading `/v1/android-feed` with persisted per-URL ETag/304 caching and GitHub Pages fallback.
- **Website:** Polls `/v1/live` (60 s visible / 5 min hidden) and `/v1/curated` (5 min visible / 15 min hidden) with per-URL ETag/304 caching and GitHub Pages fallback.

## Documentation

- **[Setup Guide](docs/SETUP.md)** — Full deployment, configuration, and operations guide.
- **[Architecture Plan](docs/FIX_PLAN.md)** — Plan to close the curated-layer gap and make the site auto-updating.
- **[Source Review Log](docs/SOURCE_REVIEW_LOG.md)** — Official source roster, TLS fallback rules, and scraping policies.

## Scripts CLI

The `scripts/refresh_data.py` CLI provides the following subcommands:

| Command | Description |
|---|---|
| `run` | Run the full data refresh pipeline. `--mode live|dry-run` (default: live). `--only upsc,ssc` to limit sources. `--max-sources N` to cap sources. `--doc-limit N` (default 12). `--skip-news` / `--skip-sources`. |
| `snapshot` | Publish snapshots to Worker D1. `--android-min-hours 2.0` --web-min-hours 12.0`. |
| `curate` | Run the curation step (turn `live.json` into `curated.json`). |
| `validate` | Validate `live.json` and `curated.json` schema. |
| `pull` | Pull baselines from Worker. |
| `fast-watch` | Run the fast-watch cycle (6 sources, 240s budget). |
| `enrich` | Run the enrich cycle (budget 300s, doc-limit 12). |
| `publish` | Publish snapshots to Worker and data branch. Modes: `full|fast|enrich|repair`. |

Example usage:

```bash
python scripts/refresh_data.py run --mode dry-run --max-sources 10
python scripts/refresh_data.py snapshot --force
python scripts/refresh_data.py curate
python scripts/refresh_data.py validate --data-dir _data
python scripts/refresh_data.py publish --mode full
```

## Languages

Measured across tracked source, styling, and data files (excluding lockfiles, patches, and binary assets):

| Language | Share | Bytes |
| :--- | ---: | ---: |
| Kotlin (`.kt`, `.kts`) | 56.1% | 1,142,992 |
| TypeScript (`.ts`, `.tsx`) | 18.6% | 379,998 |
| JSON (`.json`) | 13.6% | 276,779 |
| CSS (`.css`) | 10.9% | 221,459 |
| JavaScript (`.js`, `.mjs`) | 0.5% | 9,275 |
| XML (`.xml`) | 0.3% | 5,788 |
| HTML (`.html`) | 0.1% | 1,598 |

## Development

### Local development

1. **Website:** `cd website && npm run dev` — starts Vite dev server with hot reloading.
2. **Data pipeline:** `python scripts/refresh_data.py run --mode dry-run` — run a dry-run to see what would be fetched without publishing.
3. **Cloudflare Worker:** `cd cloudflare-worker && npm install && npx wrangler dev` — develop the Worker locally.

### Testing

```bash
# Python data pipeline tests
cd jobdedo && python -m pytest scripts/tests

# Website unit tests
cd website && npm test
```

### Build & deploy

See [docs/SETUP.md](docs/SETUP.md) for the full bootstrapping sequence:

1. Create D1 database & apply migrations
2. Deploy Worker without triggers, set secrets
3. Configure GitHub variables/secrets
4. Bootstrap snapshots (manually run Actions → Refresh data)
5. Enable crons
6. Cut over website with `VITE_LIVE_DATA_URL` and `VITE_CURATED_DATA_URL`
7. Ship Android release

## Project origin

JobDedo was built to solve the problem of Indian government exam aspirants having to manually check multiple official portals for exam dates, notifications, and vacancies. The project automates this by:

- Scraping official `.gov.in`/`.nic.in` portals on an hourly schedule
- Extracting dates from notice PDFs using deterministic pattern matching
- Verifying headlines against Google News RSS to reject rumors/speculative articles
- Providing a unified dashboard with countdown timers, syllabus overlap analysis, and eligibility checking
- Running entirely on free tiers (Cloudflare Workers Free + D1 Free + GitHub Actions Free + GitHub Pages Free) at $0/month cost