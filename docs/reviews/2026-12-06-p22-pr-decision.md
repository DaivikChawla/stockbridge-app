# Task 22 PR review: decision (2026-12-06)

Reviewers: Codex (`2026-12-06-p22-pr-codex.md`, ran `git diff origin/main...HEAD` itself) and Gemini through agy (`2026-12-06-p22-pr-gemini.md`, diff on stdin, truncated before the backend part). One round; every P0 fixed.

## Codex
| # | Finding | Decision |
|---|---|---|
| P0-1 | Recent offers links the receiver to the clearance bill, whose PDF names the giving shop | **Fixed.** `_request_documents` links only drafts issued to the asked shop (`shop_id`); a receiver gets its invoice, never the giver's credit note or clearance bill. Test tightened (fails on the old code). The older `/documents` access for a counterparty (prompt 17) is unchanged: whether a buyer may see the seller on a clearance bill is a product and legal question for Daivik (in the PR). |
| P0-2 | A push still being read can post the old shop's offer after sign-out | **Fixed.** The handler checks the login again after its reads; the service posts under the notifier's lock after a last check, and sign-out clears notifications under the same lock. Test: a login change mid-read drops the push. |
| P0-3 | Two offers could share an action PendingIntent (32-bit hash) | **Fixed.** Each action intent carries a data URI with the full offer id; notifications are tagged with the full id. |
| P1-4 | Queued answer after restart; opposite answer after send | **Partly fixed:** a pending answer is read back from its outbox row after a restart (test). A second, opposite answer after the first was sent is refused by the server (409, shows "This offer changed"); a durable answered-state across restarts goes to task 24. |
| P1-5 | A failed inbox snapshot still advances the stream cursor | **Fixed.** `load` throws when the read fails, so the stream keeps its cursor and retries. |
| P1-6 | `launchSingleTop` reuses an open offer's screen for another offer | **Fixed.** No single-top; the same offer already on top is left alone, another one opens fresh. |
| P1-7 | Device unregister vs a queued registration; offline delete loses the id | Task 24 (registration retries and durable cleanup). |
| P2-8 | Hide Approve once the known deadline passed | Task 24; the server's deadline check stays authoritative (409). |

## Gemini
| # | Finding | Decision |
|---|---|---|
| P1-1 | Offline answer missing after restart | Fixed (as Codex P1-4). |
| P1-2 | Newest outbox row should win | Fixed (`distinctBy` on the newest-first list). |
| P1-3 | Check the offer's shop against the payload | Fixed, with a test. |
| P1-4 | A slow read can roll an offer back | Fixed (`put` keeps a newer version). |
| P1-5 | `collect` blocks on a refresh at sign-out | Fixed (`collectLatest`). |
| P1-6 | Retry device registration on reconnect | Task 24. |
| P2-1 | Clear notifications before the delete call | Fixed. |
| P2-2 | Cold-start deep link lost on rotation during onboarding | Task 24. |
| P2-3 | Read offer and words together | Fixed (`async`). |

Also found on the emulator and fixed: a concurrent `POST /v1/devices` gave 500 (now a refresh; deterministic test), and a demo reset left ghost "Answered just now" lines (a resync now follows the server).

## Round 2 (parent's Codex check, `2026-12-06-2026-12-06-p22-parent-codex.md`): items 1 and 2 only
| # | Finding | Decision |
|---|---|---|
| 1 | Old-login notifications: pushes checked by shop only; cleanup queued behind registration; the shade result posted for any login | **Fixed.** The server adds the recipient's `user_id` to each push (`push_data`; test asserts it), and the app drops a push for any other user or with none. Sign-out and every login change clear notifications in their own collector with nothing slow in it (`clearOnLoginChange`); registration runs under `collectLatest`, and the old device delete no longer blocks it. The shade receiver posts its result under the notifier's lock only if the button's login is still signed in, and otherwise removes the notification. Tests: another user's push dropped, clearing at sign-out and user change (not at a token refresh), result only for the issuing login. |
| 2 | A retained button could be rebound to a new login by `FLAG_UPDATE_CURRENT` | **Fixed.** The action's data URI and request code are `actionKey(ticket, action)`: the offer, the action, and the server, shop, user and login digest. Test: a different user, a re-login, another server or the other action give a different identity. |
| 3 | Documents API serves the clearance draft to the counterparty | Not in this PR: a product call (a GST bill normally names the supplier). The parent takes it to Daivik on #56. |
| 4 | Failed-stop date rewrite without an owner tap | Not in this PR: pre-existing, task 26. The parent takes it to #56. |

### Round 2 re-check (Codex on `44b2ca5` only, `2026-12-06-p22-round2-codex.md`)
No new P0. Items 1 and 2 are rated "partly fixed" with two P1 leftovers; per the parent, no further round. Both go to task 24:
- Sign-out clearing runs in its own collector, so it can finish just after sign-out returns, and a stale shade action can cancel the next login's notification for the same offer. Fix: await the clear inside sign-out and scope notification tags to the login.
- Two sign-ins of the same account within one second can mint the same JWT, so the login digest (and the action identity) repeats. Fix: a unique session id at issuance, carried in the action ticket.
