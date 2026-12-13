# p34a: spoken quantity saved as 1 ("5 lays ke packet" -> 1). Plan

Found by Daivik on the S24 (13 Dec). Branch `p34a-qty-fix`. Backend only, plus one web test value.

## Cause
`capture.parse_answered` asks the LLM (NIM, small model) first and uses the rule parser only when the LLM fails.
The rule parser already reads "5 lays ke packet" as 5; the model returned 1. `evals/results/REPORT.md` shows the
same thing at scale: the model drops quantities ("do bournvita" -> 1), and the rules save more UPI bills correct
(203 vs 141 of 224) with higher item recall (0.891 vs 0.658).

## Change

1. **Rules first, LLM adds (capture/capture.py `parse_answered`).**
   - Always run `rule_parse`. Its lines are authoritative, including the quantity.
   - The LLM still runs (when available and wanted). Its lines are added only when their candidate ids are
     **disjoint** from every rule line's candidates (overlap, not set equality: rules say {maggi_14, maggi_56},
     the model may say {maggi_14}; equality would double-count) and from every id the rules matched and then
     **cancelled** ("ek lays, nahi rehne do": the model must not bring lays back). `rule_parse` gets an internal
     twin that also returns the cancelled ids.
   - Rules found nothing: the LLM's lines as today (including the model's "no items" answer).
   - Return shape unchanged: `(lines, parser, answered)`. `answered` still means "the model answered", so
     `parse_text`'s `fallback` and the `llm_unavailable` trace event keep their meaning.
2. **Honest labels without a migration.** `sale.parser` and `counter_line.parser` are DB-checked enums
   (`llm`, `rules`, `tiles`); a combined label needs an enum change plus an Alembic migration on two CHECK
   constraints, four days before the deadline. Instead:
   - Overall label: `rules` when the rules found any line, `llm` when every line came from the model.
   - Each `Line` carries `source` ("rules" or "llm"; not part of `to_dict`). `counter_line.parser` is written per
     line from it, so an added model line is stored as `llm`. API schema unchanged; `openapi.json` not regenerated.
3. **Number words (capture/capture.py).** Keys normalised through `tokens()` so Devanagari spellings match after
   the lenient fold. Add: छे, छै, छः variants; romanised 11-20 (gyarah/gyara, barah/baarah, terah, chaudah/chauda,
   pandrah/pandra, solah, satrah/satra, atharah/athara, unnis/unees, bees) and Devanagari ग्यारह ... बीस (पंद्रह and
   पन्द्रह). Not added: "tera" ("yours"), "bara" (close to "bada"), "sola", "bis", "no". `agent/khata.py` imports
   the table; its `TENS` check runs first, so "bees" stays 20 there; run the khata tests.
4. **Apostrophes (capture/catalogue.py `tokens`).** Drop `'`, `’`, `‘`, `ʼ` before punctuation is replaced, so
   "Lay's" -> "lays". Aliases go through the same function, so catalogue keys stay consistent.
5. **LLM prompt.** Say that digits and number words are quantities (ek 1, do 2 when an item follows, teen 3,
   char 4, paanch 5, chhe 6, saat 7, aath 8, nau 9, das 10; Devanagari too), never drop them, default 1 only when no
   number is said; one example: "5 lays ke packet aur do maggi" -> lays qty 5, maggi qty 2.
6. **Tests (backend/tests/test_capture_parse.py).** "5 lays ke packet" -> 5; "paanch lays" -> 5; "पाँच लेज़" -> 5
   (the DB catalogue already has the alias "लेज़" in `catalogue_extra.LOCAL_NAMES`; SEED unchanged so the eval stays
   comparable); "do maggi" -> 2; "Lay's" tokenises to "lays"; Hindi 11-20 and छे; mocked LLM says qty 1, rules say
   5 -> 5 and label "rules"; mocked LLM adds an item the rules missed -> added, stored source "llm"; mocked LLM
   brings back a cancelled item -> not added; overlapping candidates are not double-counted. Update
   `test_llm_request_is_constrained_to_the_catalogue` (now `rules` for "do maggi", same lines) and a counter test
   that the per-line parser column is written.
7. **Eval (evals/eval_capture.py, evals/report.py).** Three modes on the same cached answers: `rules`,
   `llm` (LLM first, the app before this fix, kept as the comparison), `combined` (the app now). New
   `capture_combined.json`; REPORT.md gets three columns and rewritten "What it shows"; evals.json gets
   `capture_*_combined` metrics. Fallback counting uses the `answered` flag, not the label. Script-text eval: the
   `llm` column becomes the production parser (rules + LLM additions), `answered_by_llm` from the flag. The prompt
   change misses the cache: about 330 live NIM calls (key from the main checkout's `backend/.env`, symlinked; never
   committed). Update the two pinned values in `web/src/lib/insights.test.ts` and run the web gates.
8. **Gates.** `cd backend && uv run ruff check . && uv run pytest -q`; web `pnpm lint && pnpm typecheck && pnpm test
   && pnpm build`. Android untouched. Codex review of the diff before the PR.

## Out of scope
No deploy. No `docs/submission/` edits (the parent updates the deck). No enum or migration change.
