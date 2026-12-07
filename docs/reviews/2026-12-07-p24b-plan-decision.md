# 24b plan: decision

Reviewers: Codex (`docs/reviews/2026-12-07-p24b-plan-codex.md`), Gemini via agy (`...-gemini.md`; the first run
was refused a tool permission in headless mode, the retry answered from the plan text only).

## Taken
- **Codex 1 (P1): `/heard` and `/payments/notification` replays and writes after a withdrawal.** Both now skip the
  early idempotency lookup and re-check their consent as the `route_write` guard under the route lock. `/heard`
  closes a waiting real payment only while the alerts consent is live (`retry_waiting_payments`).
- **Codex 2 (P1): the parser got the client's string.** A demo line that skipped the mic consent is parsed as the
  server's own copy (`demo_line`), not what the client sent.
- **Codex 3 / Gemini 6 (P1): other copies of the giver's lot id.** The `request.*` event payload carries `lot_id`
  only for a give (the asked shop's own lot); documents a shop reads show a stand-in for another shop's lot. The
  stand-in uses a fixed namespace (`authz.LOT_STAND_IN`). The answer endpoint takes the request id, never the lot.
- **Codex 6 (P1): Auto results and retries bound to the login.** Taken as far as time allows on the Android side
  (payment posts and held-payment retries go as the ticket's session; outbox rows from them use `enqueueFor`).
- **Gemini 7:** the FCM registration retry, if built, registers only for the session signed in at that moment.

## Not taken (with reasons)
- **Codex 4 (khata read-back token).** A server cannot prove a human looked at a screen; the read-back field is the
  same kind of evidence as `owner_confirmed` on a cash bill, and the only client (the shop app) uses
  `/khata/parse` then `POST /khata`. A signed token is more machinery for an endpoint nothing calls. The rule that a
  write needs the exact read-back stands; mic consent is checked on that route already (Gemini 3 is covered).
- **Codex 5 (login id on outbox rows).** Needs a Room migration of the outbox. Rows are bound to the account and its
  server; the server re-checks consent on every send. A same-owner re-login sending that owner's own queued sale
  is not a privacy or money risk. Recorded as left.
- **Gemini 4 (running mic):** already covered by #74 (any sign-out or new sign-in stops capture at once; the 30 s
  server re-check stops it on withdrawal).
- **Gemini 5:** `synthetic()` already requires demo mode and `simulated_upi`, and the bill is Simulated.
- Old stored idempotency responses and old stored events written before this change keep what they had (the
  shared database has no such rows for these endpoints yet).
