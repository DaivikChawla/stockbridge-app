#!/usr/bin/env bash
# Puts the demo video's YouTube link everywhere it belongs, then rebuilds the deck PDF.
#   scripts/set-youtube-link.sh https://youtu.be/XXXXXXXXXXX
# Changes README.md (links table), the deck (links slide) and docs/submission/CHECKLIST.md (field 11). Commit after.
set -euo pipefail
URL="${1:-}"
case "$URL" in
  https://youtu.be/*|https://www.youtube.com/watch?v=*|https://youtube.com/watch?v=*) ;;
  *) echo "usage: $0 <https://youtu.be/... or https://www.youtube.com/watch?v=...>"; exit 2 ;;
esac
cd "$(git rev-parse --show-toplevel)"
python3 - "$URL" <<'PY'
import sys, pathlib
url = sys.argv[1]
edits = {
    "README.md": [("Pending final upload <!-- <YOUTUBE_URL> -->", f"[Watch on YouTube]({url})")],
    "docs/submission/deck/deck.html": [("<!-- Add the clickable video link here after upload: <YOUTUBE_URL> -->",
        f'<p style="font-size:24px">Video: <a href="{url}" style="color:inherit">3-minute demo on YouTube</a></p>')],
    "docs/submission/CHECKLIST.md": [("```\n<YOUTUBE_URL>\n```", f"```\n{url}\n```"),
        ("- [ ] The video is on YouTube", "- [x] The video is on YouTube")],
}
for path, pairs in edits.items():
    p = pathlib.Path(path); s = p.read_text()
    for old, new in pairs:
        if old not in s:
            sys.exit(f"{path}: expected text not found (already set?): {old[:50]}")
        s = s.replace(old, new, 1)
    p.write_text(s); print("updated", path)
PY
PW=$(ls -d web/node_modules/.pnpm/playwright@*/node_modules/playwright 2>/dev/null | head -1)
if [ -z "$PW" ]; then echo "Run 'pnpm install' in web/ first, then: cd docs/submission/deck && node build.mjs ../../../$PW"; exit 1; fi
(cd docs/submission/deck && node build.mjs "../../../$PW" ${PPTXGENJS:-})
grep -n "<YOUTUBE_URL>" README.md docs/submission/deck/deck.html && { echo "a placeholder is left"; exit 1; } || true
echo "Done. Check the links slide in docs/submission/stockbridge-deck.pdf, then commit and push."
