#!/usr/bin/env bash
# Renders the component sheet and the kitchen sinks to design/screens/ with headless Chrome.
# Run after `node scripts/gen-tokens.mjs`. Needs Google Chrome and network (Google Fonts).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$here/../screens"
chrome="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
[ -x "$chrome" ] || chrome="$(command -v google-chrome || command -v chromium || true)"
[ -n "$chrome" ] || { echo "Chrome not found; set CHROME=/path/to/chrome" >&2; exit 1; }
mkdir -p "$out"
shot() { "$chrome" --headless=new --disable-gpu --hide-scrollbars --virtual-time-budget=8000 \
  --window-size="$1" --screenshot="$out/$2.png" "file://$here/$3" 2>/dev/null; }
for m in light dark; do
  shot 1440,2700 "system-sheet-$m" "sheet.html?mode=$m"
  shot 390,844 "system-shop-kitchen-sink-$m" "kitchen.html?view=shop&mode=$m"
  shot 1440,900 "system-web-kitchen-sink-$m" "kitchen.html?view=web&mode=$m"
done
echo "rendered to $out"
