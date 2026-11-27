# p07 design system: diff review decision

Reviewer: a fresh subagent (read-only), checking every material3 call against the 1.5.0 sources and compiling `tokens.css` with the repo's Tailwind 4.3.3. Gemini and Codex: not used for the diff (agy gave no answer on the plan; Codex out of usage).

**No compile, Gradle or lint errors found.** All theme APIs used are stable in material3 1.5.0 with no opt-in; spring values match the library tokens; the `:lang(hi|pa)` overrides reach the utilities.

| # | Finding | Decision |
|---|---|---|
| 1 | `dark:` variant ignored `.light` / `.dark` classes | Fixed: generator emits `@custom-variant dark` matching the token rule |
| 2 | Token check ran only in the web job | Fixed: `android.yml` runs `gen-tokens.mjs --check` too |
| 3 | Chart hex not validated; NaN contrast passed; unknown pair crashed | Fixed: chart hex checked, non-finite ratios fail, unknown roles reported |
| 4 | `--check` missed a leftover generated file | Fixed: unknown `*.kt` in the theme folder fails the check |
| 5 | `body` read inline theme vars that don't re-theme subtrees | Fixed: uses `--background` / `--foreground` |
| 6 | `.tabular-figures` was a plain class | Fixed: `@utility tabular-figures` |
| 7 | `--font-wordmark` named an unloaded font | Fixed: token removed; the wordmark is an outlined SVG |
| 8 | Redundant ternary in the generator | Fixed |
| 9 | `24.dp` in the preview | Fixed: `spacing.xl` |
| 10 | Chrome path hard-coded in `render.sh` | Fixed: falls back to `google-chrome` / `chromium` |

Design hook (impeccable): the clip-path loader in the sheet became a plain rounded square; `overused-font fraunces` suppressed narrowly because Fraunces is now only the wordmark (BRAND §6).
