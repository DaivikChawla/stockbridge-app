# Plan decision: task 24 (7 Dec)

Reviews: `2026-12-07-p24-plan-codex.md` (Codex), `2026-12-07-p24-plan-gemini.md` (Gemini via agy). Gemini's first run was denied a tool in headless mode; the second run read the plan text only. Autopilot (ADR-022): this file stands in for the human plan approval.

## Taken
- **Typed-demo exemption (both, P0).** The exemption is decided on the server: only when `DEMO_MODE` is on, only for the labelled typed path, never with a `payment_id` or `notification_hash`, and the result keeps its Simulated label. Spoken or unlabelled text always needs mic consent.
- **/sales replay under the lock (both, P0).** The idempotency key and body digest are kept; only the early lookup moves behind the consent guard. Tests: same-key replay, changed body refused, consent withdrawn while waiting.
- **Bound session checked at use (Gemini P0 2, Codex P0 1).** A bound request runs only if the ticket's login is still the current one; a late parse result is applied only to the draft it was asked for. The mic's last check covers the recognizer as well as `AudioRecord`.
- **Khata mutation id (both, P1).** `client_id` nullable (old rows, bill-made rows), unique on `(shop_id, client_id)`; a replay with a different body is 409; a concurrent insert returns the winning row. Migration 0010 is a pre-deploy step for the shared database, listed in the PR.
- **Reschedule binary answers on the server (Gemini P1 4).** Already enforced by c3 (a partial is 422); the app also refuses a partial before it reaches the outbox (test).
- **Contract regeneration (Gemini P1 7).** Every backend step that changes a schema regenerates `openapi.json` and both clients.
- **Sign-out clears every shop notification (Gemini P1 8).** Sign-out awaits a clear of all the app's offer notifications, tagged or not.
- **Wrong-code retry (both).** The attempt and its 422 commit together and replay with the same key; the delivery app reuses the key only for a transport retry of the same code.
- **Sent-order lookup (both).** By the exact attempted van day, scoped to the owner's shop; Send stays off while a "Try again" reloads the receipt.

## Not taken, and why
- **Codex P1 5 (gate reschedule on client capability).** There are no old shop apps in the field: the prototype's phones are built from this repo, and the c3 gate was only waiting for this card. Recorded in ADR-035.
- **Codex P0 4 (/khata/heard writes directly).** Out of this task's scope and a product change to the p23 flow (ADR-033 chose read-back then write). Recorded as a known issue for task 31.
- **Codex P1 10 (merged counts keep separate handovers).** Agreed in substance; done only if time allows, after the session and money items. If not reached it is listed as left.
- **Codex P1 6 (giver's `lot_id` in `RequestOut`).** Real but older than this task (c4's note); `lot_id` is required in the contract and the app never reads it. Left for task 31 unless time allows.

## Order
Unchanged: 1 done, 2 done, then 3 (login id), 4 (money and data), 5, 6. What is not reached is listed in the PR.
