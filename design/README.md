# design/

The source of truth for how Stockbridge looks. Prompts 06 (brand), 07 (design system) and 08 to 11 (screens) fill it.

| Path | What goes there |
|---|---|
| `brand/` | Brand (prompt 06): `BRAND.md` (directions, logo, colour, type, voice and tone, motion), palettes, logo, app icons, favicon, OG image |
| `tokens.json` | Design tokens: colour, type, shape, spacing, motion. The only source; never edit the generated copies |
| `DESIGN.md` | The design system in words: principles, tokens, how to regenerate, do and don't |
| `COMPONENTS.md` | Component inventory: purpose, states, Android and web implementation, motion |
| `system/` | Component sheet and kitchen sinks (`sheet.html`, `kitchen.html`, `render.sh`), built on the generated web tokens |
| `references/` | Reference screenshots collected during exploration |
| `specs/` | Per-screen specs for hand-off (states, copy keys, behaviour) |
| `screens/` | Exported screen PNGs, light and dark |
| `FIGMA.md` | Links to the Figma hand-off file: [Stockbridge – Hand-off](https://www.figma.com/design/mxxgvtWXeIOOhBrHzHaynn) |

Generated from `tokens.json` by `node scripts/gen-tokens.mjs` (do not hand-edit; `--check` fails CI when they are stale):
- Android: `android/core/designsystem/src/main/kotlin/.../theme/` (`Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Motion.kt`, `Theme.kt`)
- Web: `web/src/styles/tokens.css` (CSS variables, the Tailwind v4 theme and the shadcn/ui variables) and `web/src/styles/motion.ts`

Rules for every screen are in `AGENTS.md` section 6.
