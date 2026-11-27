#!/usr/bin/env bash
# Renders every shop app board to design/screens/shop/<board>-<mode>.png with headless Chrome.
# Needs Google Chrome and network (Google Fonts). Usage: design/screens/shop/render.sh [board ...]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
chrome="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
[ -x "$chrome" ] || chrome="$(command -v google-chrome || command -v chromium || true)"
[ -n "$chrome" ] || { echo "Chrome not found; set CHROME=/path/to/chrome" >&2; exit 1; }
# board:frames
all="onboarding-consent:4 onboarding-setup:4 home:4 counter-auto:4 counter-outcomes:4 manual:4 bills:4 requests:5 stock:3 khata:3 reorder:3 report:2 settings:3 network:4 states:3 lang-en:3 lang-pa:3"
want="${*:-}"
for entry in $all; do
  id="${entry%%:*}"; n="${entry##*:}"
  if [ -n "$want" ] && [[ " $want " != *" $id "* ]]; then continue; fi
  w=$((372 + 436 * n))
  for m in light dark; do
    "$chrome" --headless=new --disable-gpu --hide-scrollbars --virtual-time-budget=10000 \
      --window-size="$w,1150" --screenshot="$here/$id-$m.png" "file://$here/src/shop.html?board=$id&mode=$m" 2>/dev/null
  done
  echo "$id"
done
if command -v pngquant >/dev/null; then pngquant --force --skip-if-larger --quality 80-95 --ext .png "$here"/*.png || true; fi
