#!/usr/bin/env bash
# Dependency-free secret scan of every tracked file. Prints WHERE a secret looks present, never the value.
# Allowlist: .secretscan-allow, one "path-regex" per line (for public-by-design identifiers such as Firebase web keys).
set -euo pipefail

ROOT="${1:-.}"
cd "$ROOT"
ALLOW_FILE=".secretscan-allow"

PATTERNS=(
  'AIza[0-9A-Za-z_-]{35}'                                   # Google API key
  'ghp_[A-Za-z0-9]{36}'                                     # GitHub classic PAT
  'github_pat_[A-Za-z0-9_]{50,}'                            # GitHub fine-grained PAT
  'gh[ousr]_[A-Za-z0-9]{36}'                                # other GitHub tokens
  'AKIA[0-9A-Z]{16}'                                        # AWS access key id
  'sk-[A-Za-z0-9]{32,}'                                     # generic secret key (OpenAI-style)
  'xox[baprs]-[A-Za-z0-9-]{10,}'                            # Slack
  '[0-9]{8,10}:AA[A-Za-z0-9_-]{33}'                         # Telegram bot token
  '-----BEGIN [A-Z ]*PRIVATE KEY-----'                      # private keys
  '"private_key_id" *: *"[0-9a-f]{40}"'                     # Google service-account JSON
  '(api[_-]?key|secret|token|passwd|password)["'"'"']? *[:=] *["'"'"'][A-Za-z0-9_/+=.-]{24,}["'"'"']'  # assigned literals
)

found=0
while IFS= read -r file; do
  [ -f "$file" ] || continue
  case "$file" in *.png|*.jpg|*.jpeg|*.gif|*.webp|*.ico|*.woff|*.woff2|*.ttf|*.jar|*.apk|*.zip|*.lock|package-lock.json) continue ;; esac
  if [ -f "$ALLOW_FILE" ] && grep -Eqf <(grep -vE '^\s*(#|$)' "$ALLOW_FILE") <<<"$file"; then continue; fi
  for pattern in "${PATTERNS[@]}"; do
    if grep -IEq -- "$pattern" "$file" 2>/dev/null; then
      line="$(grep -IEn -- "$pattern" "$file" | head -1 | cut -d: -f1)"
      echo "possible secret in $file:$line (pattern: ${pattern:0:28}...)"
      found=1
      break
    fi
  done
done < <(git ls-files)

if [ "$found" -ne 0 ]; then
  echo "secret scan FAILED: remove the value, rotate it if it was ever real, or allowlist the path in $ALLOW_FILE" >&2
  exit 1
fi
echo "secret scan passed"
