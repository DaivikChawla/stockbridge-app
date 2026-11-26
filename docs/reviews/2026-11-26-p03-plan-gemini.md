# Gemini review: p03-plan (2026-11-26)

**Question:** Will this restructure break anything that currently works (tests, evals, README steps)? Is the CI right?

Run with `agy --mode=plan -p` and the plan text inline. The first run produced nothing: headless mode auto-denied its shell-command tool. The second run added "do not run any shell commands; only read files" and answered.

---

**Will this restructure break anything?** No, provided all `stockbridge.*` and relative imports are updated consistently, `backend/app/__init__.py` stays empty, and the `.env` path is handled when `cd`-ing into `backend/`. The 15 tests, both evals and the demo server depend only on those imports and on `evals/results/` relative to cwd.

**Is the CI right?** Almost, but `web.yml` has a blocking bug and `android.yml` has sharp edges.

## High
1. **`pnpm/action-setup` will not find `packageManager` in `web/package.json`.** `defaults.run.working-directory` applies only to `run:` steps, not `uses:` steps, so the action looks for a root `package.json`. Pass an explicit version (or point it at `web/package.json`).
2. **Android: `gradlew` execute bit, manifest and `applicationId`.** A downloaded `gradlew` without `chmod +x` fails on Linux CI. With `namespace` in `build.gradle.kts`, `AndroidManifest.xml` must not have a `package` attribute. App modules should set `applicationId` and pin an integer `compileSdk` available on the runner.

## Medium
3. **Root `.env` vs `cd backend`.** README.md:157-159 runs `export $(grep -v '^#' .env | xargs)`. If the README now says `cd backend` first, `.env` is at `../.env`. Load `.env` from the root before `cd backend`, in the README and in `scripts/dev-backend.sh`.
4. **`concurrency` cancelling `main` builds.** Use `cancel-in-progress: ${{ github.event_name == 'pull_request' }}`.
5. **Ruff E741 and import rewrites.** E741 flags `l` in `server.py:47`, `stockbridge/demo_data.py:74`, `stockbridge/twin.py:75,83,90,149`, `evals/backtest.py:45,132`, `tests/test_agent.py:75,78`, `tests/test_capture_checksum.py:10`. Renaming is safe; don't miss any. `server.py:19` must point at `static/index.html`. Every relative import in `stockbridge/*.py` and every `stockbridge.*` import in evals and tests must become absolute.

## Low
6. **`ask-codex.sh` under `set -euo pipefail`.** Build the optional `-m` as an array so an unset `CODEX_MODEL` doesn't trip `set -u`.
7. **Quality gates.** `web.yml` omits `pnpm test` and `android.yml` omits `spotlessCheck lint testDebugUnitTest`. Fine for skeletons; make sure prompts 18 and 27 wire them in. `eval_capture` (rule parser) runs in under a second, so it is safe in `backend.yml`. Add `.env*.local` for Next.js and `*.iml` / `captures/` to `android/.gitignore`.
