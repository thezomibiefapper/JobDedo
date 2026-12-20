#!/usr/bin/env bash
# Manage the machine-written `data` branch (an orphan branch that GitHub Pages serves).
#
#   data_branch.sh prepare [DIR]   check the branch out as a git worktree in DIR (creates an empty orphan if missing)
#   data_branch.sh commit  [DIR]   commit + push DIR, safely
#
# Design notes (each one prevents a real failure):
# * Only this workflow writes the branch, and workflow runs never overlap (concurrency group), so if a push is
#   rejected we simply rebuild our commit on top of the new remote tip instead of attempting a merge.
# * History is squashed when it passes DATA_MAX_COMMITS so the repository never bloats from hourly commits.
set -euo pipefail

CMD="${1:-}"
DIR="${2:-_data}"
BRANCH="${DATA_BRANCH:-data}"
REMOTE="${REMOTE:-origin}"
MAX_COMMITS="${DATA_MAX_COMMITS:-1500}"
BOT_NAME="${BOT_NAME:-jobdedo-bot}"
BOT_EMAIL="${BOT_EMAIL:-41898282+github-actions[bot]@users.noreply.github.com}"
SLEEP="${PUSH_RETRY_SLEEP:-3}"

commit_all() {  # commit_all <message>
  git -c user.name="$BOT_NAME" -c user.email="$BOT_EMAIL" commit -q -m "$1"
}

prepare() {
  rm -rf "$DIR"
  git worktree prune   # must come AFTER removing the directory, or the stale registration still blocks the branch
  local ls_err=""
  if ls_err="$(git ls-remote --exit-code --heads "$REMOTE" "$BRANCH" 2>&1 >/dev/null)"; then
    git fetch --no-tags --prune "$REMOTE" "+refs/heads/$BRANCH:refs/remotes/$REMOTE/$BRANCH"
    git worktree add -q -B "$BRANCH" "$DIR" "refs/remotes/$REMOTE/$BRANCH"
    echo "data branch: checked out existing '$BRANCH' ($(git -C "$DIR" rev-list --count HEAD) commits)"
  else
    ls_rc=$?
    if [ "$ls_rc" -ne 2 ]; then
      [ -n "$ls_err" ] && printf '%s\n' "$ls_err" >&2
      echo "data branch: failed to query '$REMOTE/$BRANCH' (exit $ls_rc); refusing to create orphan branch" >&2
      return "$ls_rc"
    fi
    git worktree add -q --detach "$DIR"
    git -C "$DIR" checkout -q --orphan "$BRANCH"
    git -C "$DIR" rm -rfq --ignore-unmatch . || true
    echo "data branch: '$BRANCH' does not exist yet; starting an empty orphan branch"
  fi
}

commit() {
  cd "$DIR"
  git add -A
  if git diff --cached --quiet; then
    echo "data branch: nothing to commit"
    return 0
  fi
  commit_all "data: $(date -u +%Y-%m-%dT%H:%MZ)"
  local push_flags=()
  local count
  count="$(git rev-list --count HEAD)"
  if [ "$count" -gt "$MAX_COMMITS" ]; then
    echo "data branch: $count commits > $MAX_COMMITS, squashing history"
    git checkout -q --orphan squashed
    commit_all "data: history squashed $(date -u +%Y-%m-%d)"
    push_flags=(--force)
  fi
  local attempt
  for attempt in 1 2 3 4; do
    if git push -q "${push_flags[@]}" "$REMOTE" "HEAD:refs/heads/$BRANCH"; then
      echo "data branch: pushed"
      return 0
    fi
    echo "data branch: push rejected (attempt $attempt); rebuilding on top of the remote tip"
    if git fetch -q --no-tags "$REMOTE" "$BRANCH"; then
      # Replay our commit on top of the remote tip. On a same-file clash OUR data wins (-X theirs = the commit
      # being replayed); unrelated files someone else added are preserved.
      if ! git -c user.name="$BOT_NAME" -c user.email="$BOT_EMAIL" rebase -q -X theirs FETCH_HEAD; then
        git rebase --abort || true
        git reset -q --soft FETCH_HEAD
        git add -A
        commit_all "data: $(date -u +%Y-%m-%dT%H:%MZ) (rebased)" || true
      fi
      push_flags=()
    fi
    sleep $((attempt * SLEEP))
  done
  echo "data branch: giving up after 4 attempts" >&2
  return 1
}

case "$CMD" in
  prepare) prepare ;;
  commit) commit ;;
  *) echo "usage: $0 prepare|commit [DIR]" >&2; exit 64 ;;
esac
