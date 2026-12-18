# JobDedo: Plan to make the site actually live

Status when this plan was written: commit `1d2cc99` is on `main`, workflow permissions are set to Read and write.

## 1. The problem in one paragraph

The hourly pipeline (`scripts/pipeline/`) is built, tested and pushed. It scans the official sources, reads dates out of each notice's PDF, and publishes `live.json` to the `data` branch. But only two parts of the website read that file: `Fresh.tsx` and `Sources.tsx`. The Calendar, Exam, Board and Recent pages still read hand-edited JSON (`notices.json`, `board.json`, `events.json`, `recent.json`) through `lib/data.ts`. Until that changes, a new notification on UPSC or SSC will show on the Sources page and nowhere else, and you will still be editing JSON by hand. The goal of this plan is to close that gap and prove it with a test you can run yourself.

## 2. Definition of done

One sentence decides whether the project is fixed:

> A new notice appears on an official site. Within about two hours it shows up in the Calendar and on the exam's page, with its dates, and no human edits or commits anything.

Everything below serves that sentence. If a step does not move toward it, skip it.

## 3. Phase 0: Prove the pipeline works on real sites (day 1)

Nothing else is worth building until real government sites have been contacted once. The pipeline was only tested against fixtures.

1. Actions tab, "Refresh data", Run workflow, mode `dry-run`. Read the run summary.
2. Record for each of the 52 enabled sources: reachable or not, items found, dates found.
3. Run once with mode `live`. Confirm the `data` branch exists.
4. Settings, Pages, deploy from branch `data`, root. Open `https://thezomibiefapper.github.io/JobDedo/live.json` in a browser.
5. Open the site, go to Sources, confirm "Live data, checked N min ago".

Exit criteria: `live.json` opens in a browser, and at least 30 of the 52 sources report Healthy. If fewer, do Phase 1 before anything else.

Small cleanup: the screenshot shows "Allow GitHub Actions to create and approve pull requests" ticked. The workflows here never open PRs, so untick it.

## 4. Phase 1: Fix sources that fail on real contact (days 1 to 3)

Expect some sources to be blocked, redirected, or to have page layouts the parsers do not match. For each source that is Failing or Degraded:

| Symptom | Likely cause | Fix |
|---|---|---|
| HTTP 403 or empty page | Site blocks bots | Try the RSS or API endpoint instead of the HTML page; if none exists, set `enabled: false` and list it in a "manual" group |
| 200 but zero items | Selector does not match the real layout | Save the live HTML as a new fixture, adjust the selector in `sources.json`, add a test |
| TLS errors | Old government certificates | Use the existing `relaxedTls` flag for that source only, and keep it visible in the output |
| Items found but no dates | PDF is scanned or has no cue words | Accept it. The pipeline drops uncertain dates on purpose. Show the notice without dates |

Rules for this phase: one source per commit, every fix gets a fixture and a test, and never loosen the date rules to get more dates. A wrong deadline is worse than a missing one.

Exit criteria: a written table of all 72 listed sources with status and reason for each of the 20 disabled ones.

## 5. Phase 2: Build the curated layer (the main work, about a week)

This is the step that removes manual editing. Add a pipeline stage that turns live notices into the same shapes the site already uses.

### 5.1 New output: `curated.json`

Add `scripts/pipeline/curate.py`, run after the document-date pass. It produces, in the same schema as today's static files:

- `notices`: map of slug to `Notice` (see `lib/data.ts`)
- `board`: the list that powers Board and Calendar cards
- `events`: dated milestones
- `recent`: latest items

`outputs.py` publishes it next to `live.json`, with the same validation gates (schema check, real calendar days, size cap, no shrinking by more than a set percentage).

### 5.2 Matching rules (decide these before writing code)

1. **Which family does a notice belong to?** Match on source id plus title keywords against `families.json` (for example "NDA" under UPSC maps to `upsc-nda`). Unmatched notices go to a "New, unclassified" list instead of being guessed into a family.
2. **Which dates are trusted?** Only dates from the notice's own document, next to an explicit cue. Keep `confidence` and `note` on each date, as the current schema already does.
3. **Corrigendum and revisions:** a newer notice of kind `corrigendum` for the same advertisement supersedes the dates of the older one. Keep the old date in a `history` field.
4. **Owner wins:** add `website/src/data/overrides.json`. Any field set there beats the generated value, keyed by slug. This lets you fix one wrong entry without turning the pipeline off. Overrides that no longer match any notice are reported in the run summary so they do not rot.
5. **Expiry and countdowns need no new work on the site.** `lib/data.ts` already recomputes `daysLeft` from the real IST date and hides past milestones. Keep that. The pipeline only has to supply correct dates; it should drop events more than 30 days in the past from `curated.json` so the file does not grow forever.

### 5.3 Tests

- Fixture in, expected `curated.json` out, for: new notice, corrigendum, conflicting dates, override present, unmatched family, expired event.
- A gate test: if `curated.json` would drop below 70 percent of the previous item count, hold the publish and keep the old file live (same behaviour as `live.json`).

Exit criteria: `curated.json` for a real run looks right when read by a human, and the override file demonstrably wins.

## 6. Phase 3: Wire the website to the curated layer (2 to 3 days)

1. In `lib/data.ts`, replace the direct JSON imports with a store that starts from the bundled snapshot and replaces it when `curated.json` loads. Follow the pattern already in `lib/live.ts` (validation, size cap, timeout, newest-wins, cache in `localStorage`).
2. Make `Calendar.tsx`, `Exam.tsx`, `Shell.tsx`, `SearchBar.tsx` and `Bits.tsx` read from the store through a hook, so they re-render when fresh data arrives.
3. Keep the bundled JSON as the offline fallback. The existing snapshot job (`commit_main.sh`) should also refresh these bundled files, so a cold start is never stale.
4. Show provenance on every card: "from official notice, read 12 Jan" or "curated by hand". Users should be able to tell which entries are automatic.
5. Add `VITE_CURATED_DATA_URL`, defaulting to the Pages address, same as `VITE_LIVE_DATA_URL`.

Exit criteria: with the network blocked, the site still works from the bundle. With the network on, a change in `curated.json` appears without redeploying the site.

## 7. Phase 4: Android (separate track, needs a machine with Android Studio)

I could not build or run the Kotlin code in this environment, so treat everything here as untested.

1. The app reads `news_feed.json` from `main`. Add a second fetch for `curated.json` and map it into the Room models in `DomainModels.kt` and `JobAlertRepository.kt`.
2. Keep `catalog_v2.json` in assets as the offline fallback.
3. Build, run on a device, and check that the hourly background sync (`BackgroundFeedSyncService.kt`) picks up a changed file.
4. `firebase_applet_config.xml` holds a reCAPTCHA site key and a Firestore database id. These are not secrets, but confirm your Firestore rules (`firestore.rules`) are what you expect, and run `firestore.test.js`.

Do this after Phase 3, so the website proves the data format first.

## 8. Phase 5: Keep it running (ongoing)

| Risk | What to do |
|---|---|
| GitHub disables scheduled workflows after 60 days without repository activity | The pipeline commits to `main` and `data` regularly, which should count as activity. Verify this in practice by checking the Actions tab monthly for the first three months |
| A source site redesigns its page | The per-source health on the Sources page and the auto-opened `data-refresh` issue are the alarm. Check email for those issues |
| A bad run publishes wrong data | The gates hold the update and keep the old file. Use `REFRESH_ENABLED=false` to pause while you investigate |
| A site owner asks to be removed | Set `enabled: false` in `sources.json`. The `/opt-out` page and `robots.txt` handling already exist |
| Dependabot PRs pile up | Review weekly; the workflows pin actions to commit SHAs, so keep those pins when merging |
| Cloudflare build quota | Set Build watch paths to `website/*` so hourly data commits do not trigger site builds |

## 9. Security housekeeping (do now)

1. Revoke the personal access token that was pasted into a chat, at github.com/settings/tokens. Create a new one only when needed, with access to this one repository.
2. Keep the workflow permission at Read and write, since the pipeline commits. Do not add any other secrets unless a phase above needs them.
3. Run `scripts/ci/secret_scan.sh` before every push (CI already does).

## 10. Order of work and rough effort

| Order | Phase | Effort | Blocked by |
|---|---|---|---|
| 1 | Phase 0: first real run | 1 to 2 hours | nothing |
| 2 | Phase 1: source fixes | 1 to 3 days | Phase 0 results |
| 3 | Phase 2: curated layer | about 1 week | Phase 1 (needs real data shapes) |
| 4 | Phase 3: website wiring | 2 to 3 days | Phase 2 |
| 5 | Phase 4: Android | 2 to 4 days | Phase 3, a machine with Android Studio |
| 6 | Phase 5 and 9: operations | ongoing | none |

## 11. Final acceptance test

Run this once Phase 3 is done:

1. Pick a source whose notices you can watch (for example the UPSC "What's new" page) and wait for a real new notice, or temporarily point a test source at a page you control.
2. Do not touch the repository.
3. After two hourly runs, open the site: the notice must appear on the Calendar or in its exam's page with the right dates and a "read from official notice" label.
4. Edit one entry in `overrides.json`, push, and confirm your edit wins on the next run.
5. Turn off the network in the browser and confirm the site still loads from the bundle.

If all five pass, the statement "it fetches real-world data and is not a static site that needs manual updates" is true.
