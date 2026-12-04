# Stockbridge design system

> **Superseded look (5 Dec 2026, ADR-021).** This describes "Bahi v1" (p07: ink blue on cream, Noto Sans, pill buttons). **Build to design v2:** `design/v2/README.md`, with tokens in `design/tokens.json` v2.0.0. The rules below about structure, accessibility, states and motion purpose still hold; colours, type, shapes and the logo do not.

**Status:** v1, 27 Nov 2026 (prompt 07). Direction **Bahi** (`brand/BRAND.md`): ink blue on cream ledger paper, a red binding for the logo only. Owner: Parv.

## 1. Principles
1. **A good ledger, not a tech toy.** Flat paper surfaces, one ink colour for action, exact numbers. No gradients, glows or decorative shapes (AGENTS.md §6).
2. **One main action per screen.** One filled primary button; the rest are outlined or text. The approve button repeats the verb of the question.
3. **Readable at the counter.** Body text 16 sp in the apps, 7:1 contrast aimed for body text, 48 dp targets, works at 200 % font size.
4. **Same feel in all three languages.** One sans family across Latin, Devanagari and Gurmukhi; headings are the same family at SemiBold; Hindi and Punjabi never go below 14 sp.
5. **Motion explains a change.** Springs from the theme; money and error text never bounce; reduced motion becomes a short fade.
6. **Status is words plus an icon,** never colour alone.

## 2. Tokens
`design/tokens.json` is the only source. One command writes every platform file:

```bash
node scripts/gen-tokens.mjs
```

`--check` exits 1 if a generated file is stale; CI runs it in the web job. The generator also refuses to write if any colour pair in `tokens.json` `contrast` falls below WCAG AA (4.5:1 text, 3:1 UI and chart colours).

| Group | What | Android | Web |
|---|---|---|---|
| Colour | All M3 roles (incl. surface containers, inverse and fixed roles), light and dark; extended `brand`, `success`, `warning`, `info` with containers; 6 chart colours | `StockbridgeLightColorScheme` / `Dark…`, `StockbridgeTheme.colors` | `--sb-*` variables; Tailwind `bg-primary`, `text-on-surface-variant`, `bg-success-container`…; shadcn `--background`, `--primary`… |
| Type | M3 scale, Expressive emphasized styles, shop override (body 16), Indic override (min 14, line height 1.5×, 1.3× for headings, tracking 0), tabular figures | `stockbridgeTypography()`, `stockbridgeIndicTypography()`, `TextStyle.tabularFigures()` | `text-body-large`… with line height, weight and tracking; `:lang(hi)`, `:lang(pa)` overrides; `.tabular-figures` |
| Shape | M3 corner scale incl. `largeIncreased`, `extraLargeIncreased`, `extraExtraLarge`; named uses (card 16, button full, chip 8); selection morph (12 → pill) | `StockbridgeShapes`, `StockbridgeShapeTokens`, `animatedSelectionShape()` | `rounded-card`, `rounded-chip`, `rounded-medium`…; shadcn `--radius` |
| Spacing | 4-based scale, gutter 16, touch target 48 | `StockbridgeTheme.spacing` | Tailwind's 4 px spacing scale, `p-gutter`, `size-touch-target` |
| Elevation | Levels 0 to 5; Bahi shows elevation as a container tone, shadows only on floating things | `StockbridgeElevation` | `shadow-level1`… |
| Motion | Expressive and standard springs (damping ratio, stiffness), web durations and easing, reduced-motion rule | `MotionScheme.expressive()`, `StockbridgeSprings` | `springs`, `dashboardSprings`, `reducedMotionFade` in `web/src/styles/motion.ts` |

The spring values equal `ExpressiveMotionTokens` and `StandardMotionTokens` in material3 1.5.0 (checked against the library and the m3-expressive-compose skill).

### Colour roles that are ours
- **secondary** is a muted ledger grey-blue (`#4F5B73`). It is for tonal fills (`secondaryContainer`: selected nav pill, tonal buttons), never a second brand colour.
- **tertiary** is the info teal. **error** is the BRAND danger red.
- **brand** (bahi red) is for the logo only.
- In Tailwind, `secondary` follows shadcn's meaning (the tonal container) so shadcn components look right; the strong M3 `secondary` is the CSS variable `--sb-secondary`.

## 3. Type and fonts
Text and headings use **Noto Sans** (Latin and digits), **Noto Sans Devanagari** (Hindi) and **Noto Sans Gurmukhi** (Punjabi). **Fraunces** stays only in the wordmark and deck titles. Why, and what changed from prompt 06: `brand/BRAND.md` §6.

- Web: loaded with `next/font/google` in `web/src/app/layout.tsx`; the Indic faces are not preloaded and load by `unicode-range` only where the script appears.
- Android: `StockbridgeFonts.text` is the system sans for now (Roboto for Latin, the system's Noto for Indic). Prompt 18 bundles Noto Sans, Noto Sans Devanagari and Noto Sans Gurmukhi at 400 and 600 in `core/designsystem/src/main/res/font/` and changes that one line.
- Digits are Latin in all three languages; money uses tabular figures.

## 4. Using the theme
**Android:** wrap each app once.
```kotlin
setContent { StockbridgeTheme { AppNavHost() } }
```
Read roles from `MaterialTheme.colorScheme`, extras from `StockbridgeTheme.colors` and `StockbridgeTheme.spacing`, springs from `MaterialTheme.motionScheme`. No dynamic colour: the brand colours carry meaning. Previews: `core/designsystem/.../preview/KitchenSink.kt` (light, dark, Hindi, Punjabi, 200 % font).

**Web:** `globals.css` imports `web/src/styles/tokens.css` after Tailwind. Dark mode follows the system unless `<html>` has `class="light"` or `class="dark"`. Use the generated classes (`bg-card rounded-card text-on-surface`); with `motion/react`, pass `dashboardSprings.spatialDefault` and switch to `reducedMotionFade` under `useReducedMotion()`.

## 5. Do and don't
| Do | Don't |
|---|---|
| Use the tokens through the theme or the generated classes | Write a hex value, a px size or a duration in feature code |
| One filled primary button per screen | Two filled buttons side by side |
| Status: icon + words + container colour | A coloured dot or bar on its own |
| `surfaceContainer` tones for hierarchy | Shadows on cards; accent bars on cards |
| Selection morph (square to pill) for chips and nav | Abstract `MaterialShapes` on containers that hold text |
| Sentence case; words from the voice guide (BRAND §8) | Uppercase eyebrow labels, emoji as icons, em dashes in copy |
| Real products, MRPs and seeded Patiala shop names | Lorem ipsum, placeholder avatars |
| Label anything simulated or synthetic | Unlabelled demo numbers |

## 6. See it
- `screens/system-sheet-{light,dark}.png`: colour roles, type in en/hi/pa, shapes, buttons, FAB menu, toolbar, shop pieces, sheet and states, dashboard pieces.
- `screens/system-shop-kitchen-sink-{light,dark}.png`: Shop Home in Hindi at 390 px.
- `screens/system-web-kitchen-sink-{light,dark}.png`: dashboard route twin at 1440 px.
- Rebuild with `design/system/render.sh` (headless Chrome). Figma copy: `FIGMA.md`.
- Inventory of every component: `COMPONENTS.md`.
- **Shop app screens (prompt 08):** `screens/shop/DESIGN.md`, overview `screens/shop/index.html`, strings per screen `screens/shop/STRINGS.md`. Static HTML mock-ups rendered to PNG, because Claude Design was not available.
- **Delivery app screens (prompt 09):** `screens/delivery/DESIGN.md`, overview `screens/delivery/index.html`, strings per screen `screens/delivery/STRINGS.md`. Same method; `screens/delivery/src/delivery.css` imports the shop mock-up CSS so both apps share one visual language. Adds the outdoor sizes (64 dp main action, 72 dp steppers), the stop row, the tertiary "changed" colour role for live re-plans, and a timed motion strip for the re-order.
- **Distributor dashboard screens (prompt 10):** `screens/dashboard/DESIGN.md`, overview `screens/dashboard/index.html`, strings per screen `screens/dashboard/STRINGS.md` (en, hi, pa for every string). Same method and base CSS as the phone apps (`design/system/sheet.css`), as responsive pages: sidebar at 1440 px, rail at 1280 px, glance view at 390 px. Adds the ruled KPI strip, the lot-per-cell route twin, the plan flow with two approval gates per move, and the trace timeline. `src/check.mjs` blocks missing translations, raw hex and em dashes.

## 7. Tools
Claude Design (`/design`, `/design-sync`) was not available as commands in this session, so the system is files plus a generator script; standalone Claude Design also closes on 14 Dec 2026. If the team later keeps a Claude Design project, `/design-sync` can push `tokens.json` and the sheet to it.
