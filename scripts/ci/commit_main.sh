#!/usr/bin/env bash
# Commit generated files to the main branch.   usage: commit_main.sh "<message>" <path>...
#
# Safe against a human pushing at the same moment: on rejection we rebase on top of the new tip; if that
# conflicts we give up cleanly (the next hourly run regenerates the snapshot) instead of forcing anything.
set -euo pipefail

MSG="${1:?commit message required}"
shift
[ "$#" -gt 0 ] || { echo "no paths given"; exit 0; }
BRANCH="${MAIN_BRANCH:-main}"
REMOTE="${REMOTE:-origin}"
BOT_NAME="${BOT_NAME:-jobdedo-bot}"
BOT_EMAIL="${BOT_EMAIL:-41898282+github-actions[bot]@users.noreply.github.com}"
SLEEP="${PUSH_RETRY_SLEEP:-3}"

git add -- "$@"
if git diff --cached --quiet; then
  echo "main: nothing to commit"
  exit 0
fi
git -c user.name="$BOT_NAME" -c user.email="$BOT_EMAIL" commit -q -m "$MSG"

for attempt in 1 2 3 4; do
  if git push -q "$REMOTE" "HEAD:refs/heads/$BRANCH"; then
    echo "main: pushed"
    exit 0
  fi
  echo "main: push rejected (attempt $attempt); rebasing on the new tip"
  git fetch -q --no-tags "$REMOTE" "$BRANCH"
  if ! git -c user.name="$BOT_NAME" -c user.email="$BOT_EMAIL" rebase -q FETCH_HEAD; then
    git rebase --abort || true
    git reset -q --hard "FETCH_HEAD"
    echo "main: rebase conflict, dropped this snapshot; the next run will regenerate it" >&2
    exit 1
  fi
  sleep $((attempt * SLEEP))
done
echo "main: giving up after 4 attempts" >&2
exit 1
