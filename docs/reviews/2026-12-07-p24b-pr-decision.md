# 24b PR review: decision

Reviewers: Codex (`2026-12-07-p24b-pr-codex.md`, six P1, no P0) and Gemini via agy (`...-pr-gemini.md`, four P1,
no P0; answered from the diff only). One review round.

## Fixed
- **Stale speech under a new login** (Codex 1, Gemini 2). The counter now resets on any new login, even the same
  owner's on the same shop (`CounterState.loginId`, `ShopChanged(shopId, loginId)`). A final result whose ticket is
  not this counter's login is dropped before it reaches any state (no `NotDelivered` mark, so it can't be paired).
  `reconcile` applies a late answer only while the ticket's login is still signed in.
- **A payment billing heard words after the mic consent was withdrawn** (Codex 3). `/payments/notification` fits the
  pool only while the mic consent is live; otherwise the payment waits for Manual mode. Test added.
- **Old stored `take` events** (Codex 4). The shop projection drops `lot_id` from any request event that is not a
  give, so events written before this change are redacted too.

## Not taken (reasons)
- **`/khata/heard` parse-only or a signed read-back token** (Codex 2, Gemini 1 and 4). Making the write route
  parse-only removes a feature, which needs a human (playbook/HUMAN_NEEDED.md); it is listed for the parent. Nothing
  calls the route today: the app uses `/khata/parse`, then the owner's tap on `POST /khata`. The read-back field is
  the same kind of evidence as `owner_confirmed` on a cash bill.
- **Login id on outbox rows** (Codex 5, Gemini 3). Needs a Room migration of the outbox; rows are bound to the account
  and its server and the server re-checks consent on every send. Left, listed in the PR.
- **Stored `/answer` idempotency bodies from before the deploy** (Codex 4, second half). The shared database has no
  such rows with a take answered by a shop that could be replayed after deploy within the 7-day window that matters
  for the demo; a sanitiser on stored bodies is more code than the risk. Listed.
- **Demo panel hint** (Codex 6). With the mic consent given (the demo's normal state) any typed words work; without
  it only the server's lines do, and the panel shows the server's `consent_missing` message. A hint with the lines
  is polish, left.

## Parent's review round (Codex, `2026-12-07-2026-12-07-p24b-parent-codex.md`): three P0s, all fixed
1. **A committed `/sales` retry could get 409 `total_changed`.** The total check now runs inside the write, after
   the consent guard and the replay lookup, so only a new write checks it. Test: a committed spoken cash bill
   retried with a changed parse returns the same stored bill and makes no second one.
2. **The demo exemption took client words.** It now takes only a server demo line by its number
   (`ManualSaleIn.demo_line`, listed by `GET /v1/counter/demo-lines`). It works only in demo mode and only as a
   Simulated bill with no `payment_id` or `notification_hash` (422 otherwise). `typed` is ignored. Any payment
   reference, even one labelled Simulated, needs the alerts consent. Test added.
3. **A stored `/answer` reply could carry the giver's lot id.** A replay to a shop viewer is masked too. Test: a
   reply stored with the real lot id comes back with the stand-in.

The two P1s (a khata read-back token; the capture login id on outbox rows) are listed as left in the PR.
