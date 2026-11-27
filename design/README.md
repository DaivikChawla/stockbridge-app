# design/

The source of truth for how Stockbridge looks. Prompts 06 (brand), 07 (design system) and 08 to 11 (screens) fill it.

| Path | What goes there |
|---|---|
| `brand/` | Brand (prompt 06): `BRAND.md` (directions, logo, colour, type, voice and tone, motion), palettes, logo, app icons, favicon, OG image |
| `tokens.json` | Design tokens: colour, type, shape, spacing, motion. The only source; never edit the generated copies |
| `DESIGN.md` | The design system in words: principles, components, do and don't |
| `references/` | Reference screenshots collected during exploration |
| `specs/` | Per-screen specs for hand-off (states, copy keys, behaviour) |
| `screens/` | Exported screen PNGs, light and dark |
| `FIGMA.md` | Links to the Figma hand-off file and frames |

Generated from `tokens.json` (do not hand-edit):
- Android: `android/core/designsystem`
- Web: `web/src/styles/tokens.css` and the Tailwind config

Rules for every screen are in `AGENTS.md` section 6.
