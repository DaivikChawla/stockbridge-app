# PR #50 (design v2 final): second-opinion decision

Codex reviewed the code part of the diff (tokens, generator, Compose theme, web fonts and logo): `2026-12-05-2026-12-05-p11b-pr-codex.md`. Gemini was not asked; the change is mostly assets and docs.

| # | Finding | Decision |
|---|---|---|
| 1 | The compact logo is paper-coloured on haldi in dark mode (2.21:1) | **Fixed.** `brand` is now the haldi tile and `onBrand` the ink in both themes. The generator checks the pair (6.48:1). |
| 2 | Punjabi is still in the language menu, but its font was dropped | **Fixed.** Anek Gurmukhi is loaded (not preloaded) until the ADR-020 cleanup removes Punjabi. |
| 3 | Headline and display widths were not applied (100 instead of 125) | **Fixed.** The generator emits `font-stretch: 125%` for every wide type style. |
| 4 | The Google build of Anek Latin may lack the `zero` feature, so there's no slashed zero | **Noted for prompt 18.** When the font files are bundled, check for `zero`. If it is missing, codes fall back to a plain zero; this is not a blocker. |
| 5 | The web `card` alias pointed at surface-container, not the v2 white card | **Fixed.** shadcn `--card` now maps to `--sb-card`. |

Gates after the fixes: web lint ✓ · typecheck ✓ · vitest 20 ✓ · build ✓ · tokens `--check` ✓.
