# Decision: p03 plan review (2026-11-26)

**Reviewed:** the prompt 03 plan (monorepo move, skeletons, CI, scripts, issue backlog).
**Reviewers:** Codex CLI ([codex](2026-11-26-p03-plan-codex.md)) and Antigravity CLI ([gemini](2026-11-26-p03-plan-gemini.md)), same question:
"Will this restructure break anything that currently works (tests, evals, README steps)? Is the CI right?"

**Tooling note:** Codex worked with its default model. `agy` needed a second run: headless mode denied its shell tool, so it was told to read files only.

## Both agree (acted on)
| Point | Change |
|---|---|
| Every import of `stockbridge.*` and every relative import must be rewritten, including both evals and both test files | Explicit import map in the plan; all rewritten; `ruff` + 15 tests + both evals pass from `backend/` |
| The UI path in the server must follow the move | `backend/app/main.py` serves `Path(__file__).parent / "static" / "index.html"`; docstring shows the new command |
| CI misses some AGENTS.md §7 gates | Android CI now runs `lint testDebugUnitTest assembleDebug`. Not yet run, stated in the PR and PROGRESS: web `pnpm test` (prompt 27 adds the runner) and Android `spotlessCheck` (prompt 18 adds the plugin). The issues for 18 and 27 say to wire them in |

## One reviewer only
| Point | From | Decision |
|---|---|---|
| Root `android/build.gradle.kts` with plugins `apply false`; exact AGP, Gradle, compileSdk | Codex | Accepted: AGP 9.5.3, Gradle 9.9.2 (wrapper jar SHA-256 checked against services.gradle.org), compileSdk/targetSdk 37, JDK 21 |
| `playbook/TOOLS_SETUP.md:105` and doc paths naming moved files | Codex | Accepted: TOOLS_SETUP, DEMO_SCRIPT, PRD, DATA_MODEL, ARCHITECTURE §7, clip_script, AGENTS §3. ADRs, the ARCHITECTURE §11 "From" column and old PROGRESS entries stay as history |
| Separate wrapper-validation step is redundant | Codex | Accepted: `setup-gradle` validates |
| Always-run aggregator job for required checks | Codex | Deferred: `main` has no branch protection. Needed before required checks are turned on |
| `pnpm/action-setup` can't see `web/package.json` | Gemini | Accepted: `package_json_file: web/package.json` |
| `gradlew` exec bit, no manifest `package`, `applicationId` | Gemini | Accepted |
| `cancel-in-progress` only on pull requests | Gemini | Accepted, all three workflows |
| Load `.env` from the root before `cd backend` | Gemini | Accepted: README and `scripts/dev-backend.sh` |
| `set -u`-safe `CODEX_MODEL` | Gemini | Accepted, using the `${a[@]+"${a[@]}"}` form so it also works on macOS bash 3.2 |
| Rename every `l` variable for E741 | Gemini | Rejected for now: E741 is ignored in `backend/pyproject.toml` so this PR stays a pure move with clean history. Prompts 12 and 15 rewrite these modules anyway |
| `.env*.local` for Next.js | Gemini | Already covered: the generated `web/.gitignore` ignores `.env*` |
