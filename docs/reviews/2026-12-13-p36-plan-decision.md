# p36 plan decision

Reviewers: Codex (`2026-12-13-p36-plan-codex.md`) and a reviewer pass in this session. Gemini (`agy`) gave no
answer: headless mode refused a tool permission (`2026-12-13-p36-plan-gemini.md`).

## Taken
- **Keep `pool()` as it is** for GET /counter and the demo line; the previous/next-payment bounds live in a
  payment-only `payment_pool` used by `fit` (both reviewers).
- **An existing flagged bill changes only when words add up** (dropped plan A3's "rewrite with a larger pool"):
  growing it would pull the next customer's words into the last bill.
- **Late match after 30 s is a confirm question, never a silent save** (Codex P1): past 30 s the words may be the
  next customer's. Within 30 s a match still saves on its own, as before.
- **Reclaim is narrow and asks** (Codex P1): only the immediately preceding payment's open flagged bill, only when
  this payment's own pool did not already fit (`match` or `ask`, so a one-tap pack question is preserved), only an
  exact match, and the result is a confirm question. The "Rs 99 then Rs 250" test now ends with a confirm tap.
- **No background sweeper** (both): a payment still waiting when the next payment arrives gets an empty flagged
  bill (`close_expired`, under the lock, before the new payment's pool is read). Not on heard lines, which would
  race the owner's Manual save. The `pool_parser([])` empty path is handled.
- **Stale and disabled payments are not boundaries** (Codex P1): a payment row whose phone time is more than
  2 min behind the server (an outbox upload) and, outside demo mode, a stored Simulated alert.
- **Lines stamped on arrival** (Codex P1): `heard_at` is taken before the parse, so a payment that arrives while
  the words are parsed is still after them.
- **A rejected confirm keeps its lines** on the flagged bill (Codex P1: released pay-first lines would otherwise
  join the next bill).
- **Retry only for payments whose pool the new lines joined** (Codex P1, starvation).
- **Flagged bills emit `sale.updated`** (Codex P2): the dashboard's "last sale" line read empty items from a
  flagged `sale.saved`. A bill's first settlement emits `sale.saved` (a fixed flagged bill included).
- **Manual takes over an untouched flagged Auto bill** (A5): with flag-on-mismatch, Daivik's own flow (mismatch,
  then tiles tied to that payment) would otherwise get 409 `payment_used`.

## Not taken, and why
- Codex P2 "defer the English work and the English eval": Daivik asked for both explicitly (the finale demo is in
  English). Done in separate commits after Part A, with tests per form; the eval runs the rule parser only
  (changing the LLM prompt invalidates the eval's answer cache, and a combined run would be ~300 live NIM calls).
- Codex P1 "require confirmation when ordering leaves ownership uncertain" beyond the above: the bounds plus
  confirm-after-30 s cover the cases we can name; more would add taps to the demo.

## Left for Android (task 35), reported, not changed here
- `CounterRules.WORDS_AFTER_PAYMENT_MS` (30 s) and the "Words in the next 30 seconds" strings should follow the
  server's 90 s; the phone switches to Manual at 30 s today.
- Words after a Mismatch card clear it (`WordsHeard` treats it as finished), so an order said in two goes after
  paying briefly shows the red card, then the saved bill.
