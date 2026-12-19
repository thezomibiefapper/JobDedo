# Source Review Log

Tracks manual, one-source-at-a-time remediation reviews performed from the GitHub Actions runner environment (see Appendix A of [`ZERO_COST_CLOUDFLARE_GITHUB_IMPLEMENTATION.md`](ZERO_COST_CLOUDFLARE_GITHUB_IMPLEMENTATION.md)).

Rules:
- Never spoof user-agents, rotate proxies/IPs, solve CAPTCHAs, disable TLS verification globally, or bypass `robots.txt`/WAF/login controls.
- Record runner-observed outcomes only. Re-enable a paused row only after a clean runner fetch/parse and item-quality review.

## Audit baseline (2026-12-18, commit `64b612a`)

Registry totals: 72 rows = 46 enabled tier-1 + 6 enabled tier-2 discovery + 18 paused tier-1 + 2 paused tier-2 discovery.

| Category | Count | Source ids / notes | Action |
|---|---:|---|---|
| `ok` | 19 | ~13 yielding notices; healthy tier-1 subset eligible for 15-min `fast-watch` | Keep enabled; monitor |
| `robots_unreachable` | 19 | `ssc`, `ibps`, `rrb`, `drdo`, `indian-army`, `indian-navy`, `indian-airforce`, `coast-guard`, `mppsc`, `rpsc`, `gpsc`, `appsc`, `hpsc`, `ukpsc` (audit shorthand `uksc` — confirm live health row id), `bhel`, `esic`, `opsc`, `cgpsc`, `apsc-assam` | Keep backoff; verify `robots.txt` from runner |
| HTTP 403 | 4 | `upsc`, `neet`, `sci`, `apprenticeshipindia` | Look for permitted official RSS/Atom/JSON endpoint; else pause with reason |
| `parse_error` | 2 | `hal`, `mpsc-mh` | Capture sanitized HTML fixture and update parser with regression test |
| HTTP 404 | 1 | `sbi` | Verify current official HTTPS notice URL and update registry |
| `redirect_blocked` | 1 | `kvs` | Inspect redirect target; update URL only if official HTTPS |
| Paused tier-1 | 18 | `ncs`, `employment-news`, `bpsc`, `bel`, `ntpc`, `iocl`, `nabard`, `jipmer`, `wbpsc`, `kpsc-ka`, `tgpsc`, `ppsc`, `hppsc`, `jkssb`, `rssb`, `upsssc`, `tcs-nextstep`, `infosys-careers` | Review individually before re-enabling |

## Review entries

| Date (UTC) | Source id | Runner result | Action | Reviewer |
|---|---|---|---|---|
| 2026-12-18 | *(baseline)* | 19 ok, 27 failing, 18 paused (tier-1) | Initial baseline recorded; delivery latency work separated from source remediation | audit |
