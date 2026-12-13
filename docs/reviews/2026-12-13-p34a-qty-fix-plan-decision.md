# p34a plan: review decision (13 Dec)

Reviewers: Codex (`2026-12-13-p34a-qty-fix-plan-codex.md`). Gemini (`agy`) exited with code 3 and wrote no answer
(two tries), so it gave no review. Codex covered the plan; a fresh subagent reviews the diff in Gemini's place.

## Taken
1. **A count after the item (Codex 1).** "maggi, four packets": the rules read numbers only before an item, so they
   took 1 while the model heard 4. A rule line now records whether the rules heard a number (`qty_said`). When they
   heard none and exactly one model line overlaps it with more than 1, the model's count is used and the line is
   marked `source="llm"`. A number the rules heard is never replaced. Test added.
2. **Cancelling the only item (Codex 2).** "ek lays, nahi rehne do" left no rule lines, so the model's answer would
   have been used and could bring Lay's back. The cancel filter now runs before the result is chosen, whether or not
   the rules found anything; `answered` stays true. Test added.
3. **Sale label from the lines on the bill (Codex 4).** `sale.parser` comes from the lines the checksum used
   (`res.used`), not the whole pool: "rules" if the rules decided any of them.
4. **Eval honesty (Codex 5).** Three parsers on one store: `rules`, `combined` (the app now) and `llm_first` (the app
   before), the last two reading the same model answers (a failed call stays failed within the run). The 5 Dec
   result is kept as `capture_llm_before_34a.json` and shown as its own dated column. The script-text column is
   named `combined`, and its answer count comes from the `answered` flag, not the label. Keyless and `--json-only`
   runs carry the new files.
5. **Auto mode end to end (Codex 6).** `test_counter.py` gets a Postgres test: the mocked model says 1, the words say
   5, the ₹50 payment saves 5 Lay's. It runs in CI (this Mac has no Postgres).

## Weighed, not taken as asked
- **Codex 3: a model-only line can make a wrong basket add up.** True in principle: the rules hear Lay's, the model
  guesses Kurkure for a word the rules missed, both are ₹10, the payment fits. The task's rule is that the model only
  adds what the rules missed, and the old model-first path has the same exposure on every line, not just the added
  ones. I measure it instead: the eval reports bills saved wrong without warning for all three parsers. If the app's
  parser is worse than the rules alone on that row, the follow-up is to route bills with a model-only line to the
  owner's one-tap confirm (needs checksum and app changes; not in this fix).
- **No new label or migration.** `sale.parser` and `counter_line.parser` are CHECK-constrained to llm, rules and
  tiles. Per-line `source` plus the "rules if the rules decided any line" rule keeps the labels honest without a
  schema change, so `openapi.json` is unchanged.
