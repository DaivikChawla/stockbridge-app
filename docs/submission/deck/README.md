# The prototype-round deck

`deck.html` is the source. `build.mjs` turns it into:
- `../stockbridge-deck.pdf`: the copy to submit. Chromium prints it, so the text stays selectable and the fonts are embedded.
- `../stockbridge-deck.pptx`: the same 14 slides as full-slide pictures, with each slide's text in its alt text and speaker notes.

**Why the PPTX is pictures:** the deck uses the design v2 fonts (Anek Latin and Kalam). PowerPoint would swap them for others, and this Mac has no LibreOffice to check a native PPTX. Edit `deck.html`, then build again.

## Build
Needs Node, Playwright (the web app's copy) and `pptxgenjs` (install it outside the repo).

```bash
npm i --prefix /tmp/deckbuild pptxgenjs@3
cd docs/submission/deck
node build.mjs ../../../web/node_modules/.pnpm/playwright@*/node_modules/playwright /tmp/deckbuild/node_modules/pptxgenjs
# if Playwright asks for a newer browser than the one downloaded, point it at the one you have:
# CHROMIUM_PATH=~/Library/Caches/ms-playwright/chromium_headless_shell-<n>/chrome-headless-shell-mac-arm64/chrome-headless-shell node build.mjs ...
```

Check it: `pdftoppm -png -r 50 ../stockbridge-deck.pdf /tmp/slide` and look at all 14 pages.

## Rules the deck keeps
- Every number has a source line or a label. Published figures are listed in the slide's source line (no per-number "Verified" tag, so slides stay easy to read). Other numbers carry a label: Vendor estimate, Our estimate, Synthetic, Indicative or Local laptop. Footers name the publication, not a repo path; slide 13 points to the repo once (the assumptions slide, 14, names it again). The sources are `docs/research/MARKET.md`, `backend/evals/results/REPORT.md`, `docs/PERF.md` and the demo seed.
- Plain words for a judge with zero context: no "surfaces", "twin", "checksum", "lots" or "day book". Show a feature with a picture where it is named (cropped pictures live in `img/`).
- Android pictures are emulator captures, said so on the slide. Swap in S24 captures when they exist.
- Placeholders to fill before submitting: `<YOUTUBE_URL>`, `<SHOP_APK_URL>`, `<DELIVERY_APK_URL>`, `<PUBLIC_REPO_LINK>` (slide 13). The dashboard link (https://stockbridge-three.vercel.app) is filled.
