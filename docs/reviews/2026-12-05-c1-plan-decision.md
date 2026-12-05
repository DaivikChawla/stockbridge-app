# c1 plan decision: remove Punjabi (ADR-020)

Plan: `2026-12-05-c1-plan.md`. Reviews: `2026-12-05-c1-plan-codex.md` and `2026-12-05-c1-plan-gemini.md`.
Gemini's first run produced nothing: its headless mode was denied a shell tool. It was re-run with "use only
file-read tools", and that run is the one saved. Under autopilot, this review is the plan approval (ADR-022).

## Both raised (taken)
- **`catalogue_item.local_names` holds `pa` keys.** With `pa` gone from the enum, the catalogue GETs would fail
  validation. Migration 0005 now strips the key. The `ShopCreate` default changes from `[pa, hi]` to `[en, hi]`.
- **A populated migration test.** `alembic check` does not compare CHECKs, and CI only upgrades an empty
  database. Added `test_0005_moves_punjabi_rows_and_narrows_the_locale_checks`. It does `0004`, then writes
  `pa` rows, then upgrades and asserts:
  - the moved values;
  - shop language order;
  - catalogue cleanup;
  - which named CHECK now rejects `pa`.
- **`test_one_live_consent_per_kind` would pass for the wrong reason.** A `pa` row would now hit the locale CHECK,
  not `uq_consent_live`. It now uses `hi` and asserts the constraint name. The consent test with a bad `kind` also
  uses `hi` now, so it still tests `kind`.
- **The eval report text and the stale LLM column.** The full report runs without a key, not `--only speech`. That
  way the existing `kept_from_last_run` flag marks the LLM capture column, with its original timestamp. The
  hard-coded "Devanagari and Gurmukhi lines" commentary in `report.py` is rewritten to match the new script.
  The README results follow the new REPORT.md. A HUMAN item asks for a re-run with the NIM key.
- **Clip-script invariants.** c15 keeps an unqualified "Surf" (the amount resolves it). c16 keeps the
  "three... no, two" correction. c25 keeps "chocolate". Items, quantities and totals are unchanged, and
  `clips_truth.csv` is untouched.
- **Leftover Gurmukhi in code.** Removed from:
  - `eval_speech.skeleton` and its test;
  - the cancel phrases and the khata vocabulary;
  - the explain intents;
  - the tokenizer.

  The `tokens.json` key is `type.family.gurmukhi`, and the generator interpolation goes with it.
- **The OpenAPI text comes from docstrings.** `stock.py` ("en/hi/pa") and `messages.py` are fixed before
  regenerating. `web/node_modules` is present, so `gen-api-clients.sh` also writes `schema.d.ts`.

## One raised (judged)
- **Vitest is not in web CI (Gemini).** Taken. `pnpm test` is turned on in `.github/workflows/web.yml`, so the
  messages and locale-fallback tests run in CI.
- **Guard `MESSAGES[locale] ?? en` in `providers.tsx` as well as the store validator (Gemini).** Taken. It costs
  one line.
- **WS speech `pa` fallback test (Gemini).** Partly taken. There is a unit test that every backend language list
  is en/hi, and the WS code maps any locale outside `sarvam.LANGS` to `hi`. No new WS integration test: the WS
  auth path is already covered, and the change is a two-line guard.
- **`upi.py` Gurmukhi words (Gemini: remove or note).** Kept, and noted here:
  - UPI notifications come from PhonePe, GPay and others in the phone's own system language, not ours;
  - the Gurmukhi entry in `_NOT_CREDIT` is a safety exclusion, and removing it can only make a debit look like
    a credit.

  The same reasoning keeps Gurmukhi digits in `explain.DIGITS`. That is the number-grounding guardrail, and
  Codex also asked to keep it.
- **Keep the consent row's original language; don't rewrite `pa` to `en` (Codex).** Rejected for this
  prototype. Every consent row in the shared database is seeded demo data: no real owner has consented, and no
  app has shipped. The demo database is re-seeded anyway (c2 moves the seed to Bengaluru). A separate output
  enum for history would add a contract wrinkle for rows that do not exist in reality. The migration docstring
  says the move is lossy.
- **Compatibility for old clients sending `pa` to REST (`HeardIn.locale`, idempotent replays) (Codex).**
  Rejected. The Android apps that would send it are prompts 19–26 and are not built or shipped. The REST API
  returns 422 for `pa`, with a test. The WS speech path, the only one with a live caller (the demo page), falls
  back to `hi`.
- **A CHECK on `shop.languages` (Gemini).** Rejected as scope creep. The API enum already validates input. The
  migration cleans the existing rows.
- **Rollout order on the shared Supabase database (both).** Taken as a PR note: run `alembic upgrade head` on
  Supabase before starting the new API build. Corrected in the PR review: stop the old API and demo resets first,
  because old code can write `pa` again (see `2026-12-05-c1-pr-decision.md`).
- **Change the synthetic generator now (`veerji`, `te`).** Not done. It would shift the RNG stream and silently
  invalidate the LLM column, which cannot be re-measured without the key. It is part of the HUMAN re-run item.

## Final plan
The plan file as written, plus every "taken" point above.
