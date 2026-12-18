# JobDedo data pipeline: setup (about 10 minutes, no cost, no cards, no secrets)

What this gives you, automatically, every hour:

* official notices from 46 recruitment-body sites (UPSC, SSC, IBPS, NTA, ...), each with a link to the official page
* dates read from the notice's own PDF/page (last date to apply, exam date ...), never guessed
* the 3-step verified news feed, which no longer shrinks or disappears when Google or a portal hiccups
* an honest "checked 12 min ago" indicator and real per-source health on the Sources page
* an Atom feed (`feed.xml`) anyone can subscribe to, and the Android feed on `main` kept current

Everything runs on GitHub Actions (free for public repositories) and GitHub Pages (free). Nothing runs on your Cloudflare account
except serving the website, and your Cloudflare build quota is not used by the hourly data.

## 1. Put the files in your repository

Unzip `JobDedo-final.zip` over your project (or `git apply jobdedo-final.patch`), commit, push to `main`.
The old `daily-news-verify.yml` is replaced by `refresh-data.yml`.

## 2. Let the workflow write to the repository (one setting)

GitHub: **Settings -> Actions -> General -> Workflow permissions -> "Read and write permissions" -> Save.**

## 3. Run it once by hand

**Actions tab -> "Refresh data" -> Run workflow** (leave the defaults, mode = `live`).

* Want to look before anything is published? Choose mode `dry-run`: it fetches real sites and shows a report in the run summary, publishes nothing.
* The first live run scans 25 sources, the next hourly run scans the rest (spreads the load on government sites). Dates from documents fill in over the first few hours.
* This run creates a branch called `data`.

## 4. Turn on GitHub Pages for the `data` branch (one setting)

**Settings -> Pages -> Build and deployment -> Source: "Deploy from a branch" -> Branch: `data`, folder `/ (root)` -> Save.**
After a minute `https://<your-github-name>.github.io/<repo-name>/live.json` opens in your browser.
If your repository is not `thezomibiefapper/JobDedo`, set the build variable `VITE_LIVE_DATA_URL` to that address in Cloudflare
(Settings -> Variables and Secrets -> Build) and, in GitHub, the repository variable `JOBDEDO_PAGES_URL` to the same folder (ends with `/`).

## 5. Check it worked

Open your site, go to **Sources**. You should see "Live data · checked N min ago", the latest official notices, and each source as
Healthy / Retrying / Degraded / Not scanned yet. If the page shows "Automatic updates starting soon", step 3 or 4 is not done yet.

## 6. Recommended Cloudflare setting

Cloudflare Pages -> your project -> Settings -> Builds -> **Build watch paths -> Include: `website/*`** and exclude
`website/src/data/generated/*` if the dashboard allows it. Then changes to the Android feed on `main` never trigger a website build,
and the 12-hour snapshot of the generated website fallback does not either (Pages free plan allows 500 builds a month).

## Operating it

| I want to... | Do this |
|---|---|
| Pause everything | Settings -> Secrets and variables -> Actions -> Variables -> `REFRESH_ENABLED` = `false` |
| Stop writing to `main` (Android feed + bundled fallback) | Variable `SNAPSHOT_ENABLED` = `false` |
| Rescan one site now | Run workflow -> `only` = the source id (for example `upsc`), `force` ticked |
| See what a run did | Run page -> Summary (table of every source scanned), or download the `refresh-report` artifact |
| Be told when it breaks | Automatic: one GitHub issue labelled `data-refresh` opens and closes itself (GitHub also emails you) |
| Remove a bad source | Set `"enabled": false` for it in `website/src/data/sources.json` |
| A site owner asks to opt out | Their `robots.txt` rule works automatically (see the site's /opt-out page); otherwise disable the source as above |

### What the exit code of a run means

`0` fine - `1` crash or broken `sources.json` (run turns red) - `2` a publish gate **held** the update, old data stays live (run turns red) -
`3` published, but something needs a look (issue opened, run stays green).

## Honest limits (read this once)

* **Government sites were not reachable from the environment this was built in.** All logic is tested against realistic fixtures and a
  local test server (342 Python + 51 website tests), but the first real run is the first real contact. Expect a few sources to show
  *Retrying* or *Degraded* (the site blocks bots, or its page layout needs a selector). That is visible, not hidden. Run a `dry-run` first if you want to see it before publishing.
* GitHub's hourly schedule is best-effort and can run a few minutes late or skip a run; the freshness indicator tells the truth either way
  (green under 3 hours, "delayed" under 12, "paused" beyond).
* The curated Board / Calendar are rebuilt by the same hourly run into `curated.json`. Curated rows come from
  `website/src/data/notices.json` plus manual fixes in `website/src/data/overrides.json`. New official rows appear only when a
  notice's own document states an actionable date (application start/end or exam) under the strict rules in
  `scripts/pipeline/detail.py`; listing/calendar pages and reference dates ("dated ...", "visible upto ...") are rejected.
  Document reading is capped per run (12 documents), so new official rows fill in over several runs.
* The Cloudflare-hosted site is static: it reads `live.json` and `curated.json` directly from GitHub Pages and refreshes them
  every 10 minutes. "Reload latest scan" on the Sources page re-fetches the latest published scan; scans themselves run hourly
  on GitHub Actions (or on demand via **Actions -> Refresh data**).
* Many government portals block datacenter IPs (HTTP 403) or have no reachable `robots.txt` from GitHub's runners; those sources
  stay listed as *Retrying* on the Sources page and are retried on later runs.
* The Android Kotlin code was not changed or built. The app keeps reading the feed from `main`, which this pipeline now keeps current.
* No browser was available while building; pages were rendered and tested in a simulated browser (jsdom), not looked at by a human.
