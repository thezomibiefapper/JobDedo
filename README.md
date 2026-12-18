# JobDedo

**The Anti-Spam Exam & Career Copilot for Indian Aspirants.**  
Ad-free Indian government exam deadlines, eligibility math, 12-domain syllabus overlap radar, and a **$0/month Career Compass** (IGNOU, DU SOL, NATS/NAPS, SWAYAM/NPTEL, NIELIT) across both Web and Android.

---

## Repository Structure

| Folder | Platform | Stack |
|---|---|---|
| `website/` | Web App | React 19, TypeScript, Vite 7, Tailwind CSS |
| `android-app/` | Native Android App | Kotlin, Jetpack Compose, Room, DataStore, Firebase (optional) |

---

## How data updates

| Part of the site | Source | Updates itself? |
|---|---|---|
| Sources page, "Fresh" strip, official notices with dates read from the notice | `live.json`, built hourly by GitHub Actions (`scripts/pipeline/`) | Yes |
| Exam news feed (website and Android) | Verified feed, refreshed by the same hourly run | Yes |
| Calendar, Exam pages, Board, Recent | `curated.json` (same hourly run), built from official notices with manual fixes in `website/src/data/overrides.json`; `website/src/data/generated/curated.fallback.json` is the bundled offline copy | Yes |

Setup steps are in [`docs/SETUP.md`](docs/SETUP.md). The curated-layer design is in [`docs/FIX_PLAN.md`](docs/FIX_PLAN.md).

---

## Languages Used

Measured across tracked source, styling, and data files (excluding lockfiles, patches, and binary assets):

| Language | Share | Bytes |
|---|---:|---:|
| **Kotlin** (`.kt`, `.kts`) | **56.1%** | 1,142,992 |
| **TypeScript** (`.ts`, `.tsx`) | **18.6%** | 379,998 |
| **JSON** (`.json`) | **13.6%** | 276,779 |
| **CSS** (`.css`) | **10.9%** | 221,459 |
| **JavaScript** (`.js`, `.mjs`) | **0.5%** | 9,275 |
| **XML** (`.xml`) | **0.3%** | 5,788 |
| **HTML** (`.html`) | **0.1%** | 1,598 |

---

## Key Capabilities

- **Zero Login Wall:** Personal Candidate Slip (DOB, 28 exact degree codes, DoPT category relaxation, 36 States/UTs), syllabus checklists, and saved deadlines live locally on-device (`localStorage` on Web, `DataStore`/`Room` on Android).
- **Interactive OMR Countdown Strips & `.ics` Export:** Pick lead times (`30d`, `14d`, `7d`, `3d`, `1d`) directly on any exam card and export `.ics` calendar milestones (plus native `09:00 IST` alarms on Android).
- **12-Domain Syllabus Overlap Radar:** Computes deterministic syllabus transfer (`% overlap` + shared/extra subjects) across 126+ tracked exam & job families.
- **$0/Month Career Compass:** Matches your qualification and exact degree to official distance degrees (IGNOU, DU SOL), paid apprenticeships (NATS 2.0, NAPS), and free govt skills (SWAYAM/NPTEL, NIELIT), with `.txt` roadmap export.
- **Exam Hall + Night Before Design System:** Archival cream paper (`#F6F2EA`) & midnight lamp (`#111420`) themes with synthesized Web Audio UI sounds and articulated mascot animations.

---

## Quick Start

### Website (`website/`)
```bash
cd website
npm install
npm run dev      # Local Vite dev server
npm run build    # Production bundle in website/dist/
```

### Android App (`android-app/`)
Open `android-app/` in Android Studio (JDK 21, `compileSdk = 36`, `minSdk = 26`) or run:
```bash
cd android-app
./gradlew assembleDebug testDebugUnitTest
```
*(Optional: place `google-services.json` in `android-app/app/` if enabling Google Sign-In / Firestore watch sync.)*

## Data pipeline

Every hour a GitHub Action scans the official recruitment sites, verifies headlines, reads dates from notice documents, curates them into
the website's board/calendar/exam shapes and publishes the result (`live.json`, `curated.json`, `feed.xml`) to the `data` branch
(GitHub Pages). The website and the Android feed read it. Free forever, no secrets. Setup: [docs/SETUP.md](docs/SETUP.md).
Tests: `python -m pytest scripts/tests` and `cd website && npm test`.
