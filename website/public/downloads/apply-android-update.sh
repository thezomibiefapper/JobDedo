#!/usr/bin/env bash
# Apply the JobDedo website-parity update to the Android repo.
#
#   cd newjob
#   bash /path/to/apply-android-update.sh
#
# Expects jobdedo-android-update.zip next to this script (or pass a path).
set -euo pipefail
ZIP="${1:-$(dirname "$0")/jobdedo-android-update.zip}"
if [[ ! -f "$ZIP" ]]; then echo "Missing $ZIP"; exit 1; fi
if [[ ! -d app/src/main ]]; then echo "Run this from the newjob repo root."; exit 1; fi

TMP="$(mktemp -d)"
unzip -q "$ZIP" -d "$TMP"
# The overlay mirrors app/..., copy file-by-file and prune retired resources.
(cd "$TMP" && find app -type f) | while read -r f; do
  mkdir -p "$(dirname "$f")"
  cp "$TMP/$f" "$f"
  echo "  updated $f"
done

# Replaced by drawable/ic_launcher_foreground.png
rm -f app/src/main/res/drawable/ic_launcher_foreground.xml
rm -rf "$TMP"

echo
echo "Done. Next:"
echo "  ./gradlew :app:assembleDebug"
echo "  # then verify the launcher icon on a device/emulator"
