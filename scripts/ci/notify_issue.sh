#!/usr/bin/env bash
# Open / update / close ONE GitHub issue that mirrors the health of the hourly data refresh.
# Env: CODE (refresh exit code: 0 ok, anything else needs attention), GH_TOKEN, plus the usual GITHUB_* variables.
# Comments are throttled to every 6th hour so a long outage does not spam the issue (and your inbox).
set -euo pipefail

LABEL="${ISSUE_LABEL:-data-refresh}"
TITLE="${ISSUE_TITLE:-Data refresh needs attention}"
CODE="${CODE:-unknown}"
HOUR="${NOW_HOUR:-$(date -u +%H)}"
REPORT="${REPORT_FILE:-_report/report.md}"
RUN_URL="${GITHUB_SERVER_URL:-https://github.com}/${GITHUB_REPOSITORY:-owner/repo}/actions/runs/${GITHUB_RUN_ID:-0}"

existing="$(gh issue list --label "$LABEL" --state open --json number --jq '.[0].number // empty' 2>/dev/null || true)"
body_file="$(mktemp)"
trap 'rm -f "$body_file"' EXIT

describe() {
  case "$CODE" in
    1) echo "The pipeline crashed or its configuration is broken (for example an invalid sources.json)." ;;
    2) echo "A publish gate HELD the update. The previous data is still live; nothing was overwritten." ;;
    3) echo "Data was published, but something needs a look (see the details below)." ;;
    4) echo "${ISSUE_MESSAGE:-The delivery watchdog found a stale or unreachable snapshot.}" ;;
    *) echo "The run ended unexpectedly (exit code: ${CODE}). The previous data is still live." ;;
  esac
}

if [ "$CODE" = "0" ]; then
  if [ -n "$existing" ]; then
    gh issue comment "$existing" --body "Recovered: the latest run is healthy again ($RUN_URL). Closing." >/dev/null
    gh issue close "$existing" >/dev/null
    echo "closed issue #$existing"
  else
    echo "healthy, no open issue"
  fi
  exit 0
fi

{
  describe
  echo
  echo "Run: $RUN_URL"
  echo
  if [ -f "$REPORT" ]; then
    echo '<details><summary>Report</summary>'
    echo
    head -c 6000 "$REPORT"
    echo
    echo '</details>'
  fi
} >"$body_file"

if [ -n "$existing" ]; then
  if [ $((10#$HOUR % 6)) -eq 0 ]; then
    gh issue comment "$existing" --body-file "$body_file" >/dev/null
    echo "commented on issue #$existing"
  else
    echo "issue #$existing already open; comment throttled"
  fi
else
  gh label create "$LABEL" --color D93F0B --description "Automated: data refresh pipeline" --force >/dev/null 2>&1 || true
  gh issue create --title "$TITLE" --label "$LABEL" --body-file "$body_file" >/dev/null
  echo "opened a new issue"
fi
