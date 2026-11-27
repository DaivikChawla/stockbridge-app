#!/usr/bin/env bash
# Renders the distributor dashboard mock-ups to design/screens/dashboard/ with headless Chrome.
# Every screen at 1440 (light, dark) and 1280 (light); Overview and Agent run at 390 (light, dark);
# Overview in Hindi and Agent run in Punjabi at 1440; Overview at 200% zoom (720 CSS px, scale 2).
# Needs Google Chrome and network (Google Fonts). Usage: design/screens/dashboard/render.sh [screen ...]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
node "$here/src/check.mjs"
chrome="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
[ -x "$chrome" ] || chrome="$(command -v google-chrome || command -v chromium || true)"
[ -n "$chrome" ] || { echo "Chrome not found; set CHROME=/path/to/chrome" >&2; exit 1; }
# screen:height at 1440 (the page is cut at this height; pick it so the page ends inside it)
all="overview:1100 twin:1060 lots:980 agent:1360 agent-done:1660 approvals:1180 documents:960 delivery:960 whatif:900 impact:1180 settings:1040 states:1220"
want="${*:-}"
shot() { # out width height query [scale]
  "$chrome" --headless=new --disable-gpu --hide-scrollbars --virtual-time-budget=10000 --force-device-scale-factor="${5:-1}" \
    --window-size="$2,$3" --screenshot="$here/$1.png" "file://$here/src/dashboard.html?$4" 2>/dev/null
}
# Headless Chrome lays out at 500 px minimum, so phone widths go through a 390 px iframe and are cropped.
phone() { # out height query
  "$chrome" --headless=new --disable-gpu --hide-scrollbars --virtual-time-budget=10000 \
    --window-size="500,$2" --screenshot="$here/$1.png" "file://$here/src/frame.html?$3" 2>/dev/null
  sips --cropToHeightWidth "$2" 390 "$here/$1.png" >/dev/null
}
for entry in $all; do
  id="${entry%%:*}"; h="${entry##*:}"
  if [ -n "$want" ] && [[ " $want " != *" $id "* ]]; then continue; fi
  shot "$id-light" 1440 "$h" "screen=$id&mode=light"
  shot "$id-dark" 1440 "$h" "screen=$id&mode=dark"
  shot "$id-1280-light" 1280 "$((h + 80))" "screen=$id&mode=light"
  echo "$id"
done
if [ -z "$want" ] || [[ " $want " == *" overview "* ]]; then
  for m in light dark; do phone "overview-390-$m" 1500 "screen=overview&mode=$m"; done
  shot "lang-hi-light" 1440 1240 "screen=overview&mode=light&lang=hi"
  shot "zoom200-light" 720 1800 "screen=overview&mode=light" 2
fi
if [ -z "$want" ] || [[ " $want " == *" agent "* ]]; then
  for m in light dark; do phone "agent-390-$m" 2700 "screen=agent&mode=$m"; done
  shot "lang-pa-light" 1440 1440 "screen=agent&mode=light&lang=pa"
fi
if command -v pngquant >/dev/null; then pngquant --force --skip-if-larger --quality 75-92 --ext .png "$here"/*.png || true; fi
