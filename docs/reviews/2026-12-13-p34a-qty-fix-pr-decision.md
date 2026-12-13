# p34a PR: review decision (13 Dec)

Reviewers: Codex on the code diff (`2026-12-13-p34a-qty-fix-pr-codex.md`) and a fresh reviewer subagent in place of
Gemini, which gave no answer on this task (`agy` exit 3).

## Fixed
- **A count said between two items was used for both** (Codex 1). "Surf, two packets and Good Day bada": the rules
  carried "two" to Good Day while the model gave it to Surf. Now a count is the item's own only when said at most two
  words before it; otherwise the rules' count is provisional and the one overlapping model line decides it.
- **Two model lines for packs of one item** (Codex 2). The merge dropped the second; model lines are now checked
  against rule lines only, as the model-first parser did.
- **A later order of a cancelled item** (Codex 3). Cancels are scoped to the mention: a model line is blocked only if
  its words share a word with the mention the rules saw taken back.
- **A far cancel took back the wrong item** (subagent 1). "do maggi, ek dant manjan, nahi rehne do": the rules don't
  know "dant manjan" and popped maggi. A cancel now takes back the last heard item only when at most three words came
  between them.
- **A price read as a count** (subagent 2). "bees rupaye ka parle g" gave 20. A number followed by rupaye, ka, wala
  (and Devanagari forms) is a price, not a count; the model may still give the count.
- **Eval fairness** (Codex 4, subagent 6). Failed model calls are remembered on the store, so both model parsers read
  the same answers; a test fails the fifth call and checks no call is repeated.
- **Scorer** (Codex 5). Both scorers add up repeated rows of one item. This moved the rule parser's F1 from 0.941 to
  0.940 (precision); the web test pin follows.
- **Report** (subagent 4, Codex 6). The older-prompt column shows only beside a measured one; results regenerated with
  a key, so `evals.json` carries the combined parser's metrics.

## Not changed
- **"maggi de do" read as 2 by the model** (subagent 3, low). With no number heard, the one overlapping model line
  gives the count; the model-first parser had the same exposure on every line, and the prompt now says "do" after an
  item means "give". A UPI bill still meets the checksum. Left as is.
- **A model-only item can make a wrong basket add up** (plan review, Codex 3). Measured instead: bills saved wrong
  without warning are 0 of 224 for the app's parser (rules alone: 1).
