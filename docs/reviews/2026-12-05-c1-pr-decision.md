# c1 PR decision: remove Punjabi (ADR-020)

Reviews: `2026-12-05-c1-pr-codex.md` and `2026-12-05-c1-pr-gemini.md`, both on
`git diff main...HEAD` (generated JSON left out). Neither found a CI-breaking bug. Both checked the 0005 SQL
against the Postgres types and constraint names.

## Fixed
- **A spoken khata line could turn a repayment into credit (Codex P1).**
  - With the Gurmukhi "paid back" words gone, "Sharma 120 ਵਾਪਸ" would have been saved as ₹120 of new credit.
  - The fix: `khata.parse` now returns None on a script it has no words for, so the app asks again.
  - A regression case was added.
- **Seed and migration disagreed on the default (Codex P2).**
  - A fresh seed made former-Punjabi shops Hindi-first, but 0005 made the same owner English.
  - Both now turn `pa` into `en` in place: `{pa,hi}` becomes `{en,hi}` and `{pa}` becomes `{en}`. If `en` is
    already there, `pa` is just dropped.
  - The owner's locale (`languages[0]`) and the consent locale now come out the same either way.
- **The migration did not bump `version` or `updated_at` on Mutable rows (Gemini).** It does now, for `app_user`,
  `shop` and `catalogue_item`.
- **The 0005 test could leave the shared test DB on 0004 (Gemini).** It also under-checked consents (Codex,
  Gemini). Everything now sits inside try/finally, which upgrades back to head. The test checks:
  - that the same consent ids survive, with `en`;
  - that the user's version is bumped;
  - the exact language arrays.
- **`--only speech` dropped the "kept from last run" label on the LLM capture column (both).**
  - `collect()` now sets it whenever it reuses the file.
  - So the dashboard JSON and REPORT.md keep the original measurement date.
- **The report cited the parent commit (both).** It was re-run from a clean committed tree, so the commit in
  REPORT.md is the one holding the c1 parser and script.
- **Copy.**
  - The garbled synthetic description in `report.py`.
  - The `test_capture_parse` docstring ("three scripts").
  - README test counts and the web CI list (vitest).
  - The BUDGET Sarvam criterion now says Hindi-English.

## Not changed
- **An uncached speech run with clips but no Sarvam key scores empty transcripts (Codex P2).** This predates
  c1: c1 only changes the cache keys of 8 clips that do not exist yet. When Parv records the clips, he runs with
  `SARVAM_API_KEY` set, as `backend/evals/README.md` and HUMAN_NEEDED say. Worth its own fix in the speech-eval
  follow-up, not here.
- **Spotless is not in Android CI (Codex).** This predates c1. The Kotlin edit (removing a sample and one
  preview) keeps the file's existing formatting.

## Rollout (Codex P1, sharpened from the plan decision)
1. Stop the old API and any demo reset.
2. Run `alembic upgrade head` on Supabase (0005).
3. Start the new build.

Old code must not write again after 0005:
- its seed writes `pa` users, which the new CHECKs reject;
- its shop and catalogue writes could put `pa` back into rows the new API cannot read.
