#!/usr/bin/env bash
# Renders every delivery app board to design/screens/delivery/<board>-<mode>.png with headless Chrome.
# Needs Google Chrome and network (Google Fonts). Usage: design/screens/delivery/render.sh [board ...]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
chrome="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
[ -x "$chrome" ] || chrome="$(command -v google-chrome || command -v chromium || true)"
[ -n "$chrome" ] || { echo "Chrome not found; set CHROME=/path/to/chrome" >&2; exit 1; }
# board:frames
all="today:5 route:3 stop-pickup:4 stop-drop:3 replan:5 exceptions:4 dayend:2 offline:4 lang-en:3 lang-pa:3"
want="${*:-}"
for entry in $all; do
  id="${entry%%:*}"; n="${entry##*:}"
  if [ -n "$want" ] && [[ " $want " != *" $id "* ]]; then continue; fi
  w=$((372 + 436 * n))
  for m in light dark; do
    "$chrome" --headless=new --disable-gpu --hide-scrollbars --virtual-time-budget=10000 \
      --window-size="$w,1150" --screenshot="$here/$id-$m.png" "file://$here/src/delivery.html?board=$id&mode=$m" 2>/dev/null
  done
  echo "$id"
done
if command -v pngquant >/dev/null; then pngquant --force --skip-if-larger --quality 80-95 --ext .png "$here"/*.png || true; fi
