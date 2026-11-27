# p07 design system: plan review decision

Plan: `2026-11-27-p07-plan.md`.

## Reviewers
- **Gemini (agy):** ran, returned no answer (`2026-11-27-p07-plan-gemini.md` holds only the question; same as prompt 06).
- **Codex:** not run; out of usage until 26 Dec (prompt 16 note).
- **Fallback:** the plan was checked against the material3 1.5.0 sources (`lightColorScheme` fixed-role params, `Typography` emphasized params, `Shapes` increased steps, `MotionScheme`, `MaterialExpressiveTheme` — all public and stable, no opt-in) and the m3-expressive-compose skill (spring values match `ExpressiveMotionTokens` / `StandardMotionTokens`). The diff gets a fresh-subagent review (`2026-11-27-p07-pr-decision.md`).

## Changes made while building
1. **Indic heading line height.** The plan applied 1.5× to every style in Hindi and Punjabi; that made Display Large 86 sp tall. Display and headline now use 1.3× (`type.indic.headingLineHeightRatio`), body, title and label keep 1.5×.
2. **Selection morph without `MaterialShapes`.** `MaterialShapes` and `toShape()` still need the Expressive opt-in and `graphics-shapes`; the selection morph is a corner animation (12 dp → pill) on the fast spatial spring, which is what M3 Expressive specifies for chips and nav and compiles without opt-ins. Abstract shapes stay for icons and markers only.
3. **shadcn names vs M3 names.** Tailwind `secondary` follows shadcn (tonal container) so shadcn components look right; M3's strong secondary is `--sb-secondary`. shadcn variables are declared on `:root, .light, .dark` so a dark subtree resolves its own palette.
4. **Fonts on Android not bundled** (no download step in this session): `StockbridgeFonts.text` is the system sans; prompt 18 adds the Noto files in one place.
5. **Figma:** the seat is View on Starter. The file holds the six rendered images on one page instead of variables and components on two pages.
6. **Claude Design** commands not available; `DesignSync` exists only behind the user-started `/design-sync` skill. Tokens are files plus `scripts/gen-tokens.mjs`.
