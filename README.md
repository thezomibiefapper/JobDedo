# 🎓 JobDedo

## The $0/month Indian Government Exam Copilot

[![GitHub repo size](https://img.shields.io/github/repo-size/thezomibiefapper/JobDedo)](https://github.com/thezomibiefapper/JobDedo)
[![GitHub stars](https://img.shields.io/github/stars/thezomibiefapper/JobDedo)](https://github.com/thezomibiefapper/JobDedo/stargazers)
[![GitHub forks](https://img.shields.io/github/forks/thezomibiefapper/JobDedo)](https://github.com/thezomibiefapper/JobDedo/network)

<br />

<p align="center">
  <a href="https://jobdedo.pages.dev">
    <img src="https://img.shields.io/badge/Website-Live%20Demo-blue" alt="Website">
  </a>
</p>

<br />

## 🚀 What makes us different

| 🎯 Feature | 💡 Benefit |
| :--- | :--- |
| **Zero login wall** | No accounts, no trackers — just open and use |
| **$0/month cost** | Free forever — Cloudflare + GitHub free tiers |
| **126+ exam families** | Syllabus overlap across all major Indian exams |
| **Triple-verified news** | Official + Google News + conducting body probe |
| **OMR countdown strips** | `.ics` export + native `09:00 IST` alarms |
| **36 States/UTs support** | Personal Candidate Slip with category relaxation |

<br />

<p align="center">
  <img src="https://img.shields.io/badge/Built%20with%20❤️%20for%20India%20%E2%80%94%20Exam%20prep%20that%20doesn't%20suck-ff6b6e" alt="Built with heart for India">
</p>

<br />

## 🏗️ Architecture

- **Android (primary):** Syncs live updates internally on-device via WorkManager, with an optional read-only Cloudflare Worker / `data` branch feed fallback. Automated bot commits never write into `android-app/`.
- **Website (secondary):** Consumes snapshots from the Cloudflare Worker (with the `data` branch as GitHub Pages fallback) and keeps bot-maintained offline fallbacks (`website/src/data/generated/live.fallback.json` and `website/src/data/news-feed.json`) on `main`.

<br />

## 🛠️ Tech stack (weren't expecting this, were you?)

<div align="center">

| Layer | Technology |
| :--- | :--- |
| **Frontend** | React 19, TypeScript, Vite 7, Tailwind CSS |
| **Mobile** | Kotlin, Jetpack Compose, Room, DataStore |
| **Backend** | Cloudflare Worker, D1 (Free tier) |
| **Automation** | Python, GitHub Actions (Free tier) |
| **Data pipeline** | 216+ pytest tests, hourly cron schedules |

</div>

<br />

## 📊 Quick numbers

| Metric | Value |
| :--- | :--- |
| **Sources scanned** | 72 portals (46 enabled official, 6 enabled discovery, 20 paused) |
| **Exam families** | 126+ tracked with syllabus overlap |
| **Degree codes** | 28+ with DoPT category relaxation |
| **States/UTs** | 36 supported |
| **API cost** | $0/month (free tiers only) |
| **Privacy** | No trackers, no analytics, no logging |

<br />

## 🏆 In case you missed it

- **Ad-free** — No sponsorships, no promoted content, no trackers
- **Offline-first** — Works without network, bundle always available
- **Deterministic** — Pattern matching over ML; wrong deadlines are worse than missing ones
- **Triple-verified** — Official + Google News + conducting body (rejects rumors/speculative articles)
- **$0/month** — Cloudflare Workers Free + D1 Free + GitHub Actions Free + GitHub Pages Free

<br />

<p align="center">
  <sub>Made with ❤️ for Indian government exam aspirants. Ad-free. Tracker-free. Free forever.</sub>
</p>