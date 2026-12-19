# JobDedo

An ad-free exam and career copilot for Indian government exam aspirants. It pairs hourly-refreshed official exam deadlines with deterministic eligibility checks, a 12-domain syllabus overlap calculator, and a $0/month career roadmap across Web and Android.

## Key capabilities

* **Zero login wall:** Personal Candidate Slip (DOB, 28 degree codes, DoPT category relaxation, 36 States/UTs), syllabus checklists, and saved deadlines stay on-device (`localStorage` on Web, `DataStore`/`Room` on Android).
* **OMR countdown strips & `.ics` export:** Choose lead times (`30d`, `14d`, `7d`, `3d`, `1d`) on any exam card and export `.ics` calendar milestones, plus native `09:00 IST` alarms on Android.
* **12-domain syllabus overlap radar:** Computes deterministic syllabus transfer (`% overlap`, shared subjects, and extra subjects) across 126+ tracked exam and job families.
* **$0/month Career Compass:** Matches qualifications to official distance degrees (IGNOU, DU SOL), paid apprenticeships (NATS 2.0, NAPS), and free government courses (SWAYAM/NPTEL, NIELIT), with `.txt` roadmap export.
* **Exam Hall & Night Before themes:** Cream paper (`#F6F2EA`) and midnight lamp (`#111420`) themes with synthesized Web Audio UI cues.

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

## Running tests

```bash
# Python data pipeline tests
python -m pytest scripts/tests

# Website unit tests
cd website && npm test
```

## Repository structure

```text
.
├── website/         # React 19, TypeScript, Vite 7, Tailwind CSS
├── android-app/     # Kotlin, Jetpack Compose, Room, DataStore, Firebase (optional)
├── scripts/         # Hourly GitHub Actions data pipeline and tests
└── docs/            # Setup and architecture documentation
```

## How data updates

Every hour, a GitHub Action scans official recruitment portals, verifies headlines, extracts dates from notice documents, and publishes `live.json`, `curated.json`, and `feed.xml` to the `data` branch on GitHub Pages. Both the web and Android clients read from it with no secrets required.

* **`live.json`:** Sources page, "Fresh" strip, and official notices with extracted dates (`scripts/pipeline/`).
* **Verified feed:** Exam news feed shared by Web and Android.
* **`curated.json`:** Calendar, exam pages, board, and recent views, combining official notices with manual overrides in `website/src/data/overrides.json` and an offline fallback at `website/src/data/generated/curated.fallback.json`.

For setup instructions, see [docs/SETUP.md](docs/SETUP.md). For the curated-layer architecture, see [docs/FIX_PLAN.md](docs/FIX_PLAN.md).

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

## Documentation

* [Setup Guide](docs/SETUP.md)
* [Architecture Plan](docs/FIX_PLAN.md)