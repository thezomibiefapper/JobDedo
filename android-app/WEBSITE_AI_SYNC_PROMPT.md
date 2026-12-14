# jobalert Web Parity Specification — Instructions for Website AI

> **How to use this document:** Copy and paste this entire document to the AI agent working on the **jobalert website repository** (`thezomibiefapper/jobalert`). It details every product, visual, authenticity, eligibility, overlap-radar, and AI feature we built and refined in the Android app so the website achieves full design and functional parity at **$0/month recurring cost**.

---

## 0. Core Product Positioning & Non-Negotiable Constraints

1. **Positioning ("The Anti-Spam Exam Copilot for Indian Aspirants"):**
   - **Zero Login Wall:** Users must NEVER be forced to sign up, log in, or enter a phone number / OTP / email to use eligibility checks, filters, syllabus overlap, countdown timers, or reminders. All personal profile & checklist data lives client-side in `localStorage` (optional sign-in/sync only if a user actively wants multi-device backup).
   - **Strictly Jobs & Exams Only on the Main Board:** Do NOT clutter the main board with Admit Cards, Results, or Answer Key tabs. Keep the board laser-focused on **All · Exams · Jobs**.
   - **Zero Monthly Server / Subscription Cost:** Every core feature (Eligibility Engine, Multi-Exam Syllabus Overlap Radar, OMR Countdown Strip, `.ics` Calendar Export, CBT Score Calculator, Searchable State/UT Filter) must run **100% client-side** in the browser with zero paid third-party APIs or recurring server bills.
   - **Zero Fabricated / Hallucinated Data:** Never render fake `isSample` notices, and never stamp `today`'s date onto undated scraped HTML links (`publishedAt = null`). Only surface genuinely verified official exam calendar schedules and live parsed RSS feeds.

---

## 1. Visual Identity & Elevated "The Exam Hall" + "Night Before" Design System

Keep the soul of the original **Exam Hall stationery** aesthetic while elevating typography, borders, and tactile depth so the site looks hand-crafted rather than generic SaaS or cluttered government portals.

### 1.1 Exact Color Tokens

#### Exam Hall Paper (Default Light Theme)
- `--paper` (Canvas background): `#F3EFE4` (warm archival cream paper + subtle `18px` dot-matrix grid overlay)
- `--paper-elevated` (Card surface / Topbar / Sheets): `#FCFAF3` (crisp ivory answer sheet)
- `--surface-subtle` (Muted inner wells): `#EBE5D5`
- `--ink` (Primary text & crisp card borders): `#12132B` (deep fountain-pen navy)
- `--ink-soft` (Secondary text): `#4B4E6D`
- `--ink-muted` (Mono labels / disclaimers): `#6E718F`
- `--rule` (Hairline dividers): `#D6CEBC`
- `--omr` (Primary OMR bubble / urgent countdown accent): `#E5326B` (tactile OMR magenta)
- `--omr-deep`: `#B81D50`
- `--highlighter` (Editorial highlight / Today dot / Active filters): `#FFD447` (text `#12132B`)
- `--verified` (Eligible badge / Official stamp): `#0B8F5F` (emerald)
- `--iris` (Syllabus / AI Strategist / Overlap highlight): `#4B47D6`
- `--stamp-red` (Cancelled / Ineligible / Negative marking): `#C82838`

#### Night Before Desk Lamp (1-Tap Dark Toggle)
- `--paper`: `#0F1324` (midnight indigo study desk)
- `--paper-elevated`: `#171C33` (deep slate card sheet)
- `--surface-subtle`: `#1E2542`
- `--ink`: `#F4F1E8` (warm cream ink)
- `--ink-soft`: `#B5BACF`
- `--ink-muted`: `#8288A3`
- `--rule`: `#2A3252`
- `--rule-strong`: `#3C466F`
- `--omr`: `#FF598E` (luminous OMR rose)
- `--highlighter`: `#FFD447`
- `--verified`: `#34D399`
- `--iris`: `#818CF8`

### 1.2 Tactile Component Craft
- **Paper Cards:** `1.5px solid var(--ink)` (light) / `1.5px solid var(--rule-strong)` (dark), `12px` radius, plus a crisp **solid risograph offset shadow** (`3px 3px 0px var(--ink)` in light mode; subtle slate shadow in dark mode). No blurry generic drop shadows.
- **Perforated Tear Dividers:** Horizontal dashed rules (`1px dashed var(--rule)`) separating the card summary from the interactive OMR timeline strip.
- **Top Header (Decluttered):**
  - Left: Brand OMR dot mark + **`jobalert`** wordmark.
  - Right: **Search (`⌘K`)** button + **Dark/Light theme toggle** ONLY.
  - **REMOVE** any live date/time clock and **REMOVE** any "Feeds" pill from the top header.
- **Hero Header on Main Board:**
  - Editorial headline: `Know ` + italic serif highlighted `*before*` + ` it closes.`
  - Directly underneath: Animated/tactile **Hero OMR Accent Strip** (yellow Today dot → dashed track → OMR magenta milestone dots).

### 1.3 Bespoke Sculpted Metallic Career Emblems (Replace Wireframe / Generic Icons)
Replace generic vector/line icons on exam cards with **5 rich, sculpted metallic editorial emblems** rendered inside a framed `52px–56px` squircle (`10px` radius, `1.5px` ink border, `2px 2px 0` print offset shadow, `object-fit: cover` with slight `scale(1.08–1.24)` crop for clean framing):
1. **Officer / Civil Services / Central Staff / Law** (`upsc-cse`, State PSCs, SSC CGL, Judiciary): Brushed-gold neoclassical fluted pillar & radiant sovereign star on deep midnight navy.
2. **Defence / Police / Paramilitary** (`upsc-nda`, `upsc-cds`, `upsc-capf`, `ssc-gd`, AFCAT, State Police): Swept metallic silver/gold aviator wings + faceted tactical shield + star on midnight navy.
3. **Engineering / PSU / Private Tech** (`gate`, `jee-main`, `upsc-ese`, ISRO, DRDO, ONGC/IOCL/NTPC, Tech): Interlocking brushed brass & OMR rose orbital gyroscope rings with glowing core on midnight navy.
4. **Banking / Railways** (`ibps-po`, `ibps-clerk`, `ibps-rrb`, SBI, RBI, RRB NTPC): Classical treasury pediment with emerald-mint & gold vault seal on midnight navy.
5. **Academia / Medical** (`ugc-net`, CUET, CTET, NEET, AIIMS): Open scholar folio, golden flame & ivory/crimson laurel on midnight navy.

---

## 2. Main Countdown Board — Streamlined Card Hierarchy

Every card on the main Board must remain fast to scan—**never dump long bureaucratic gazette titles, advertisement numbers, or verbose metadata on the initial card** (put all technical fields inside the Notice Detail page):

1. **Top Row of Card:**
   - **Left:** Framed `54px` sculpted Career Emblem badge.
   - **Center:**
     - **Concise 2–3 word display title** (e.g., `UPSC CSE 2027`, `GATE 2027`, `IBPS RRB 2026` — strip parentheticals, `"Recruitment"`, `"Examination"`, etc.).
     - **Whisper-quiet subtitle line** (monospace): `Apply closes · 22 Dec 2026` + (when profile is set and eligible) emerald dot **`Eligible`** + (when overlap with user's primary target exam ≥ 60%) **`· 82% fit`**.
   - **Right:** **Giant editorial countdown numeral** (`32px–36px` bold tabular display font) + `DAYS LEFT` (or `TODAY` / `DAY LEFT`), colored in `--omr` magenta when `daysLeft <= 10`.
2. **Dashed Perforated Divider**
3. **Interactive OMR Bubble Countdown Strip (Core Signature Feature):**
   - Visual horizontal track from **Today** (yellow `T` dot) → interactive pre-fire reminder bubbles (e.g., `30d`, `14d`, `7d`, `3d`, `1d` before, dynamically scaled to `daysLeft`) → **Deadline** (OMR magenta dot).
   - Clicking any bubble selects that lead time, fills the bubble with solid ink, and immediately updates the live readout: **`X days before · Human Date`**.
   - Action buttons right beside the readout:
     - **1-Tap Reminder (`Set Xd` / `Remind`)**: Arms browser notification / local watch / reminder modal pre-filled with the picked lead days.
     - **1-Tap Calendar Sync**: Exports `.ics` or opens Google Calendar pre-filled with the exact IST deadline & official link.
4. **Single-Row Control Bar Above Cards:**
   - `All` · `Exams` · `Jobs` | **`Eligible`** toggle button (filters to matches if profile is set, otherwise opens Eligibility setup) | **`Filters`** button (opens slide-over/modal with Qualification, 11 Sectors, and **Searchable State/UT Dropdown**).
   - Active filters appear as compact yellow highlighter removable pills with a `Clear` link.

---

## 3. 10-Second Zero-Login Onboarding ("Candidate Slip")

Show a clean, single-screen onboarding modal/view **once** on a user's first visit (stored via `localStorage` flag `onboarding_done_v1` — skip immediately and never nag again if skipped):

- **Top Bar:** `jobalert` mark on left + prominent **`Skip`** button on right.
- **Trust Badge:** `NO LOGIN · NO PHONE · 10-SECOND SETUP`
- **Headline:** `Every exam you *actually* qualify for.`
- **4 Tap-First Inputs (No account, no email, zero tedious typing):**
  1. **Your Age:** Tactile `− 23 +` stepper + quick-tap age presets (`19`, `22`, `25`, `29`) that auto-derive an approximate DOB (`YYYY-06-15`), PLUS a toggle link **"Enter exact DOB"** for day-precise government age-cutoff math.
  2. **Highest Qualification:** Chip row (`10th`, `12th`, `Diploma`, `Graduate`, `B.Tech/BE`, `Postgrad`, `MBBS`).
  3. **Category (DoPT Age Relaxation):** Chip row (`GEN`, `EWS`, `OBC +3y`, `SC +5y`, `ST +5y`, `PwBD +10y`).
  4. **Home State / UT (Optional):** **Searchable State/UT Dropdown** (see Section 4 below — never a long unsearchable list of 36 states!).
- **Live Preview Banner:** Updates in real time on every tap:
  - **`X verified upcoming exams match you`**
  - Overlap tease: `1-Prep Radar: 82% syllabus overlap unlocks UPPSC PCS too.`
- **Primary CTA:** **`Open My Eligible Radar →`** (saves profile to `localStorage`, picks a smart default primary target exam, turns on `Eligible` filter, and lands on the Board).

---

## 4. Searchable State / Union Territory Dropdown (All 36 States & UTs)

Never force users to scroll through 36 chips or a raw `<select>` to find Haryana, Uttar Pradesh, or West Bengal. Build a reusable **Searchable State/UT Dropdown** component used in **Onboarding**, **Board Filter Sheet**, and **Eligibility Profile**:
- Trigger looks like an ink-bordered dropdown box showing the active value (e.g., `All India (Any State / UT)` or `Uttar Pradesh (UP)`) + clear `×` button + chevron.
- Clicking opens a dropdown/modal with an auto-focused **Search input** (`"Type state or code (e.g. Haryana, UP, WB)..."`).
- Filters all 28 States + 8 Union Territories instantaneously by **full state name OR 2-letter code** (`AN, AP, AR, AS, BR, CH, CG, DN, DL, GA, GJ, HR, HP, JK, JH, KA, KL, LA, LD, MP, MH, MN, ML, MZ, NL, OD, PY, PB, RJ, SK, TN, TS, TR, UP, UK, WB`).
- Keeps **`All India`** pinned at top; single click selects and closes immediately.

---

## 5. Deterministic Eligibility Engine & Multi-Exam Syllabus Overlap Radar (Flagship Differentiator)

This is our primary differentiation over FreeJobAlert / Sarkari Result / Testbook / Adda247: **"One preparation can qualify you for multiple exams."**

### 5.1 Eligibility & Age-Cutoff Engine (100% Client-Side)
- Store `StudentProfile` in `localStorage`: `{ dobIso, qualification, category, homeStateCode, primaryTargetFamilyId }`.
- For every exam family, store structured `ExamIntelligence`:
  - `minQualification`, `qualificationSummary`, `minAge`, `maxAgeGeneral` (`null` if no upper cap), `ageCutoffRule`, `attemptsGeneral`, `applicationFee`, `specialRequirements[]`, `payScaleHint`, `pattern[]` (stage, mode, marks, duration, negative marking), `syllabusUnits[]` (with weightage hints + checkable completion state in `localStorage`), and `officialSyllabusUrl`.
- Calculate exact age (`years, months, days`) on the cutoff date + apply standard DoPT category relaxation (`OBC +3y`, `SC +5y`, `ST +5y`, `PwBD +10y`) when `maxAgeGeneral != null`.
- Expose:
  - **Eligibility Modal/Drawer** and **Interactive Syllabus Progress Modal/Drawer** on every Notice Detail & Exam Hub.
  - **Govt Age & Benchmark Matrix Calculator** + **CBT Negative-Marking Score Calculator** (`SSC +2/-0.5`, `UPSC +2/-0.66`, `IBPS/SBI +1/-0.25`, `RRB +1/-0.33`, `UGC NET +2/0`) inside the **Eligibility** page.

### 5.2 Multi-Exam Syllabus Overlap Engine (100% Client-Side, 0 Latency)
Represent every exam family with a weighted skill vector summing to `100` across **12 canonical Indian exam domains**:
`QUANT`, `REASONING`, `ENGLISH`, `POLITY`, `HISTORY_GEO`, `ECONOMY`, `SCIENCE`, `CURRENT_AFFAIRS`, `ENG_CORE`, `DESCRIPTIVE`, `COMPUTER`, `SPECIAL` (Domain / State GK).

- **Overlap Formula:**
  - `overlapPercent = sum over all 12 domains of min(weightA[d], weightB[d])` (clamped `0..99` for distinct exams).
  - `sharedDomains`: Top 3 domains where `min(wA, wB) >= 8` (rendered as emerald `✓ Subject` chips).
  - `extraDomains`: Top 1–2 domains where `(wB - wA) >= 10` (rendered as subtle `+ Add Subject` chips).
- **Where to surface the Overlap Radar:**
  1. **Eligibility Page (Top Panel — "Syllabus Overlap Radar"):**
     - Target exam chip selector (defaults to user's `primaryTargetFamilyId` or smartest eligible match).
     - Ranked list of bonus exams sorted by `(isEligible desc, hasUpcomingDate desc, overlapPercent desc, daysLeft asc)`.
     - Each row shows: Sculpted Role Emblem, Exam Name, Days Left + Eligibility status, **giant `XX% OVERLAP` numeral**, OMR-style horizontal fill bar, `✓ Shared` vs `+ Extra` subject pills, and a 1-tap **`Alert`** button.
  2. **Notice Detail & Exam Hub Pages ("SAME PREP UNLOCKS" Strip):**
     - Compact horizontal strip right under the header showing the top 3 overlapping exams with `% match` and shared subjects; clicking navigates straight to that Exam Hub.
  3. **Main Countdown Board Cards:**
     - Subtle whisper text `Eligible · XX% fit` when `overlapPercent >= 60` against the user's primary target exam.

---

## 6. Free-Tier AI Exam Strategist (Optional, English-Only, Locally Cached)

Do NOT add a generic floating chatbot. Instead, add a single tactile trigger button inside **Notice Detail** and **Exam Hub**:
- Button label: **`AI Exam Strategist · Decode Rules & Sprint`**
- Clicking opens a clean **Exam Hall Brief Modal/Drawer** (strictly in clear, direct English — zero fluff or hype).
- **Structured 4-Part Output (enforced via JSON schema):**
  1. **Eligibility Verdict** (emerald-bordered card): 2–3 sentences evaluating the user's exact local profile (age, qualification, category) against this exam's rules.
  2. **Hidden Rules & Traps** (magenta bullets): 2–3 nuances aspirants miss (cutoff dates, final-year allowance, physical/medical tests, typing tests, negative marking).
  3. **Multi-Exam Leverage** (indigo card): 1–2 sentences linking this exam to the top overlapping exams from the deterministic Overlap Radar.
  4. **Days-Left Study Sprint** (3 numbered milestone cards): Calibrated directly to the exact `daysLeft` remaining (`windowLabel`, `focusTitle`, `actionPlan`).
- **Strict Zero-Cost Caching:**
  - Cache responses in `localStorage` / IndexedDB keyed by `familyId__profileSignature__daysBucket` (`u10`, `u30`, `u90`, `90p`, `open`).
  - Re-opening an exam loads instantaneously from cache (**0 API calls**), displays `"Cached offline · <timestamp>"`, and offers an explicit **`Refresh`** button.
  - Always show a footer disclaimer: *"AI summary for quick guidance only — always verify final clauses on the official notification portal."*
  - If offline or free-tier quota is temporarily reached, surface an honest error banner with a **Retry** button (never show fake/hardcoded mock AI responses).

---

## 7. Data Authenticity & Live Feed Hygiene Checklist

1. **Purge all sample / mock rows** (`isSample = true`) from production seed/database.
2. **Verified Official Calendar Baseline (2026–2027):** Keep only real verified official schedules (UPSC CSE 2027, UPSC NDA I 2027, UPSC CDS I 2027, UPSC ESE 2027, UPSC CAPF AC 2027, GATE 2027 IIT Madras, NTA JEE Main 2027 S1, UGC NET Dec 2026, IBPS RRB Officer/Assistant, IBPS Clerk Mains) alongside live RSS/feed ingestion.
3. **Never Invent Dates:** If a scraped HTML portal link does not explicitly contain a publication or deadline date, store `publishedAt = null` instead of stamping `today()`.
4. **Source Attribution & Non-Affiliation:** Every notice detail page must display its clickable official `.gov.in` / `.nic.in` / `.ac.in` source attribution, revision history (if dates changed), and a clear non-affiliation footer stating `jobalert` is an independent student utility not affiliated with any government body.

---

## 8. Implementation Verification Checklist for Website AI

- [ ] Decluttered header (Brand + Search + Light/Dark toggle only; no clock, no Feeds button).
- [ ] Elevated Exam Hall Paper & Night Before Desk Lamp tokens with `1.5px` ink borders, solid offset shadows, dashed dividers, and `18px` dot-matrix canvas.
- [ ] 5 bespoke sculpted career archetype emblems integrated on cards and detail headers.
- [ ] Board strictly shows verified Jobs & Exams only (no Admit Cards/Results tabs), concise 2–3 word titles, giant `DAYS LEFT` numeral, and interactive OMR bubble strip with 1-tap Remind + `.ics` / Calendar sync.
- [ ] 10-second Zero-Login Candidate Slip onboarding with live match count and instant Skip.
- [ ] Reusable Searchable State/UT Dropdown (all 36 States & UTs + All India) across Onboarding, Board Filters, and Eligibility Profile.
- [ ] Multi-Exam Syllabus Overlap Radar in Eligibility page + `"Same Prep Unlocks"` strip in Notice Detail & Exam Hub + subtle `% fit` whisper on Board cards.
- [ ] Structured, locally cached, English-only **AI Exam Strategist** drawer inside Notice Detail & Exam Hub (if free-tier Gemini is configured on web, else cleanly omit without dead-end buttons).
- [ ] Full `localStorage` persistence, zero forced login, and $0/month operational cost.
