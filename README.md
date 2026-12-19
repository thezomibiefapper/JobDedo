&lt;div align=&quot;center&quot;&gt;

&lt;img src=&quot;./assets/hero-banner.svg&quot; alt=&quot;JobDedo — The Anti-Spam Exam &amp; Career Copilot for Indian Aspirants&quot; width=&quot;100%&quot; /&gt;

&lt;br /&gt;

&lt;p&gt;
  &lt;strong&gt;The Anti-Spam Exam &amp;amp; Career Copilot for Indian Aspirants.&lt;/strong&gt;&lt;br /&gt;
  Ad-free Indian government exam deadlines, eligibility math, a 12-domain syllabus overlap radar,&lt;br /&gt;
  and a &lt;strong&gt;$0/month Career Compass&lt;/strong&gt; across both Web and Android.
&lt;/p&gt;

&lt;p&gt;
  &lt;img src=&quot;https://img.shields.io/badge/Web-React%2019%20%C2%B7%20Vite%207-C96442?style=flat-square&amp;amp;labelColor=141413&quot; alt=&quot;Web Stack&quot; /&gt;
  &lt;img src=&quot;https://img.shields.io/badge/Android-Kotlin%20%C2%B7%20Compose-2F5D62?style=flat-square&amp;amp;labelColor=141413&quot; alt=&quot;Android Stack&quot; /&gt;
  &lt;img src=&quot;https://img.shields.io/badge/Pipeline-Hourly%20GitHub%20Actions-D4A359?style=flat-square&amp;amp;labelColor=141413&quot; alt=&quot;Hourly Pipeline&quot; /&gt;
  &lt;img src=&quot;https://img.shields.io/badge/Auth-Zero%20Login%20Wall-5D5A52?style=flat-square&amp;amp;labelColor=141413&quot; alt=&quot;Zero Login Wall&quot; /&gt;
&lt;/p&gt;

&lt;/div&gt;

---

## Overview

JobDedo is built to cut through cluttered recruitment portals and ad-heavy notification aggregators. It pairs verified, hourly-refreshed government exam schedules with deterministic eligibility tools, syllabus transfer math, and zero-cost upskilling pathways—keeping personal data on-device by default.

---

## Key Capabilities

| Capability | What it delivers |
| :--- | :--- |
| **Zero Login Wall** | Personal Candidate Slip (DOB, **28** exact degree codes, DoPT category relaxation, **36** States/UTs), syllabus checklists, and saved deadlines live locally on-device (`localStorage` on Web, `DataStore`/`Room` on Android). |
| **Interactive OMR Countdown Strips & `.ics` Export** | Pick lead times (`30d`, `14d`, `7d`, `3d`, `1d`) directly on any exam card and export `.ics` calendar milestones, plus native **`09:00 IST`** alarms on Android. |
| **12-Domain Syllabus Overlap Radar** | Computes deterministic syllabus transfer (`% overlap`, shared subjects, and extra subjects) across **126+** tracked exam and job families. |
| **$0/Month Career Compass** | Matches your qualification and exact degree to official distance degrees (**IGNOU**, **DU SOL**), paid apprenticeships (**NATS 2.0**, **NAPS**), and free government skills (**SWAYAM/NPTEL**, **NIELIT**), with `.txt` roadmap export. |
| **Exam Hall + Night Before Design System** | Archival cream paper (`#F6F2EA`) and midnight lamp (`#111420`) themes paired with synthesized Web Audio UI sounds and articulated mascot animations. |

---

## Repository Structure

| Folder | Platform | Stack |
| :--- | :--- | :--- |
| `website/` | Web App | React 19, TypeScript, Vite 7, Tailwind CSS |
| `android-app/` | Native Android App | Kotlin, Jetpack Compose, Room, DataStore, Firebase *(optional)* |

---

## How Data Updates

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;./assets/pipeline-flow.svg&quot; alt=&quot;Hourly automated data pipeline from official notices to Web and Android apps&quot; width=&quot;100%&quot; /&gt;
&lt;/p&gt;

Every hour, a GitHub Action scans official recruitment sites, verifies headlines, reads dates from notice documents, curates them into the website's board/calendar/exam shapes, and publishes `live.json`, `curated.json`, and `feed.xml` to the `data` branch on GitHub Pages. Both the website and Android feed read from it—**free forever, with no secrets required**.

| Surface | Source | Auto-updates? |
| :--- | :--- | :---: |
| Sources page, "Fresh" strip, official notices with dates read from the notice | `live.json`, built hourly by GitHub Actions (`scripts/pipeline/`) | Yes |
| Exam news feed (Website & Android) | Verified feed, refreshed by the same hourly run | Yes |
| Calendar, Exam pages, Board, Recent | `curated.json` (hourly run) built from official notices with manual fixes in `website/src/data/overrides.json`; offline fallback bundled at `website/src/data/generated/curated.fallback.json` | Yes |

> Setup instructions live in [docs/SETUP.md](https://www.google.com/search?q=docs%2FSETUP.md). The curated-layer architecture is documented in [docs/FIX\_PLAN.md](https://www.google.com/search?q=docs%2FFIX_PLAN.md).

---

## Languages Used

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;./assets/language-bar.svg&quot; alt=&quot;JobDedo codebase language breakdown&quot; width=&quot;100%&quot; /&gt;
&lt;/p&gt;

Measured across tracked source, styling, and data files *(excluding lockfiles, patches, and binary assets)*:

| Language | Share | Bytes |
| :--- | ---: | ---: |
| **Kotlin** (`.kt`, `.kts`) | **56.1%** | 1,142,992 |
| **TypeScript** (`.ts`, `.tsx`) | **18.6%** | 379,998 |
| **JSON** (`.json`) | **13.6%** | 276,779 |
| **CSS** (`.css`) | **10.9%** | 221,459 |
| **JavaScript** (`.js`, `.mjs`) | **0.5%** | 9,275 |
| **XML** (`.xml`) | **0.3%** | 5,788 |
| **HTML** (`.html`) | **0.1%** | 1,598 |

---

## Quick Start

### Website (`website/`)

```bash
cd website
npm install
npm run dev      # Start local Vite dev server
npm run build    # Build production bundle in website/dist/
```

### Android App (`android-app/`)

Open `android-app/` in Android Studio (**JDK 21**, `compileSdk = 36`, `minSdk = 26`), or build and test from the command line:

```bash
cd android-app
./gradlew assembleDebug testDebugUnitTest
```

> **Optional Firebase Sync:** Place `google-services.json` inside `android-app/app/` if enabling Google Sign-In or Firestore watch sync.

---

## Running Tests

```bash
# Python data pipeline tests
python -m pytest scripts/tests

# Website unit tests
cd website && npm test
```

---

&lt;p align=&quot;center&quot;&gt;
  &lt;sub&gt;Built with calm utility for Indian exam aspirants · &lt;a href=&quot;docs/SETUP.md&quot;&gt;Setup Guide&lt;/a&gt; · &lt;a href=&quot;docs/FIX_PLAN.md&quot;&gt;Architecture Plan&lt;/a&gt;&lt;/sub&gt;
&lt;/p&gt;