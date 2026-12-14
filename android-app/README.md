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
