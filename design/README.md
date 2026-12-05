# design/

How Stockbridge looks. **The look is design v2** (ADR-021), the "paper world" of the kirana trade: ledger rules, chits, rubber stamps, strike and rewrite, and the carton unfold. Start with `v2/README.md`.

| Path | What is there |
|---|---|
| `v2/` | **The design to build.** The live design with its animations (`final/canvas-export.html`), stills (`final/boards/`), the direction and its rules (`final/FINAL_DIRECTION.md`) and the approved product photos (`assets/packs/`) |
| `tokens.json` | Design tokens v2.0.0: colour, type, shape, spacing, motion. The only source; never edit the generated copies |
| `brand/logo/`, `brand/app-icons/`, `brand/web/` | The st-bridge logo (wordmark, mark, one-colour and reversed), the Android icon layers, the favicon and the share image (`web/og.png`, source `og.html`) |
| `screens/` | The p08 to p10 screen inventory: flows, states and copy still hold. Their look is the old "Bahi v1"; rebuild them in v2 |
| `DESIGN.md`, `COMPONENTS.md`, `brand/BRAND.md`, `system/`, `FIGMA.md` | The p06 and p07 "Bahi v1" brand and design system. Kept for the structure, accessibility and component notes; superseded for the look |

Generated from `tokens.json` by `node scripts/gen-tokens.mjs` (do not hand-edit; `--check` fails CI when they are stale):
- **Android:** `android/core/designsystem/src/main/kotlin/.../theme/` (`Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Motion.kt`, `Theme.kt`), with the Anek and Kalam fonts in `core/designsystem/src/main/res/font/`.
- **Web:** `web/src/styles/tokens.css` (CSS variables, the Tailwind v4 theme and the shadcn/ui variables) and `web/src/styles/motion.ts`.

**The 19 directions and the review panels** that led to v2 are not in the tree. They are kept under the git tag `design-v2-exploration`.

Rules for every screen are in `AGENTS.md` section 6.
