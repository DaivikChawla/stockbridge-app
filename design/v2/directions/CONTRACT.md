# Output contract for directions A, B and C

Every direction delivers the same set of files, so the team can compare like with like at the vote.

## Where
- Canvas source: `design/v2/directions/<X>/canvas/project/`. One `.dc.html` file per artboard plus `canvas.json`.
- PNGs: `node design/v2/tools/render.mjs <X>` writes `design/v2/directions/<X>/<stem>.png` (phones at 2×, wide boards at 1.5×).
- Notes: `design/v2/directions/<X>/NOTES.md`.

## Artboards (file name → PNG name, frame size)
| File | PNG | Size | What |
|---|---|---|---|
| `Main.dc.html` | `F1-counter.png` | 412 × 915 | F1 Shop app, Counter (Hindi) |
| `F2-requests.dc.html` | `F2-requests.png` | 412 × 915 | F2 Shop app, Requests inbox (Hindi) |
| `F3-overview.dc.html` | `F3-overview.png` | 1440 × 900 | F3 Dashboard Overview, main theme (English) |
| `F3-overview-alt.dc.html` | `F3-overview-alt.png` | 1440 × 900 | F3 again in the other theme |
| `F4-route.dc.html` | `F4-route.png` | 412 × 915 | F4 Delivery app, Route (Hindi) |
| `Style-sheet.dc.html` | `Style-sheet.png` | 1440 × free height | Palette light and dark with hex, type scale with Hindi and Punjabi, buttons, chip, card, statuses, Synthetic tag |
| `Moments.dc.html` | `Moments.png` | 1440 × free height | The 5 moments: frames or keyframe strips, each with a short note on how it moves |

`canvas.json` lays these out in two rows: the three phones in row 1 (80 px gaps), then F3, F3 alt, Style sheet and Moments in row 2 (120 px below the tallest phone). The shape is:
`{"v":3,"createdOnFiles":{"v":1,"at":"<ISO now>"},"title":"<canvas title>","launch":{"view":"canvas"},"pages":[],"boards":{"Main.dc.html":{"x":0,"y":0,"w":412,"h":915,"title":"F1 Counter"},…},"order":[…],"notes":{},"designSystems":[]}`.

## The .dc.html format (rules that fail silently)
Each artboard is one self-contained file in exactly this skeleton:
```html
<!doctype html>
<html lang="hi">
<head>
<meta charset="utf-8">
<title>F1 Counter</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link href="https://fonts.googleapis.com/css2?family=...&display=swap" rel="stylesheet">
<style>
body{margin:0}
</style>
</helmet>
<div style="width: 412px; height: 915px; ...">
  ... all markup, all styles inline ...
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"$preview":{"width":412,"height":915}}'>
class Component extends DCLogic {
renderVals() { return {}; }
}
</script>
</body>
</html>
```
- Keep the `<script src="./support.js"></script>` line exactly.
- **Static markup only.** No `{{holes}}`, no `<sc-for>`, `<sc-if>` or `<dc-import>`; repeat rows by hand. The renderer refuses anything else, so the canvas and the PNG always match.
- Close every non-void element and quote every attribute.
- Styles go inline in `style="…"`. `<helmet><style>` holds only page basics, `@keyframes` and pseudo-classes.
- No network except one Google Fonts `css2` `<link>` in `<helmet>`. Icons are inline stroke or fill SVG (or Material Symbols from the same Google Fonts link). Never emoji.
- Images are only the pack shots, by their upload URL from `blobs.json` (`<img src="/_blob/<id>" alt="Horlicks 500 g">`). They are transparent cut-outs on a 512 × 512 square.
- The root `div` is fixed at the frame size. Board `h` = the root's height.
- Use real elements: `<button>`, `<a href>`, `<nav>`, `<h1>`. Give icon-only buttons an `aria-label` and decorative SVG `aria-hidden="true"`.
- Use `lang="hi"` on Hindi frames and `lang="en"` on English ones.
- No fake device chrome beyond what HERO.md specifies. Phones show a minimal status bar with HERO's time, and no bezel.

## Content rules
- `design/v2/HERO.md` is the source of truth for every visible string and number. Copy Hindi **character for character** from it, and use each string where HERO says. Optional items may be left out. Where HERO and the master brief differ, HERO wins.
- Use only the copy in HERO.md. If you need a label HERO lacks (for example a style-sheet caption), write plain English. Never write new Hindi or Punjabi product copy.
- For Punjabi in the style sheet, use the existing `pa` strings: `node design/v2/tools/strings.cjs design/screens/shop/src/strings.js counter` prints en/hi/pa for a screen.
- Never invent numbers. Every figure comes from HERO.md.
- Latin digits everywhere. Money uses tabular figures and Indian grouping.
- No em dashes in UI copy.
- Banned: coloured accent bars on cards (no coloured left or top border strips); glow or gradient highlights; purple or blue gradients; decorative pill rows; uppercase eyebrow labels; numbered circles or tick bubbles as decoration; emoji; generic 3-card feature rows; lorem ipsum; placeholder avatars; costume India.
  - The stop order numbers on F4 are content, not decoration, and are allowed.

## Process (the workflow's "at most 3 follow-ups")
1. **Draft.** Build all 7 artboards, render, and look at every PNG.
2. **Follow-up 1:** "Make the hierarchy twice as obvious. On each frame, what should I see first, second and third?" Answer it in NOTES.md, apply it, re-render.
3. **Follow-up 2:** "Show F3 at 50 % size and fix anything that becomes unreadable from across a room." Make a half-size copy of F3 to check, fix, re-render.
4. **Follow-up 3:** "Remove anything decorative that doesn't carry meaning." Apply, re-render.
5. **Final checks.** Look at the final PNGs for:
   - clipped text and overflow;
   - Devanagari that falls back to a system font;
   - contrast below AA;
   - touch targets under 48 px (64 px for the delivery main action);
   - more than one filled primary button per screen.

## NOTES.md
- The direction name and its idea in one line.
- Palette (hex, light and dark), fonts, type scale.
- **5 bullets:** what makes this direction work, then its biggest risk. This is the direction block's closing ask.
- The three follow-ups: for each, what changed.
- Anything in HERO.md you could not fit, and why.
