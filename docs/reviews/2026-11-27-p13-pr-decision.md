# p13 PR review: decision

Diff: `git diff main...p13-realtime` (real-time layer).

**Reviewers.**
- **Codex: not available.** The account hit its usage limit ("try again at Dec 26th"); the first try with the diff piped in also returned nothing.
- **Gemini (`agy`): empty answers** on both tries, the same as for the plan review: in plan mode it tries to write a plan artifact and prints nothing.
- **A fresh subagent review** stood in for both. Its findings are below.

It found **no leak between shops or tenants**: the channel and route checks and the driver allow-list hold for live and replayed events, and subscribe → head → replay → live is gap-free within a route.

| # | Finding | Decision |
|---|---|---|
| 1 | A shop that moves route can get an old-route event whose `seq` inflates its cursor, so later events are skipped; a cursor from the old route gets `ready` instead of `resync`; consent writes don't re-check the shop's route under the lock | **Accepted.** The live loop (now one shared generator for the socket and SSE) ignores events from another route before touching the cursor. `ready`, `resync` and `ping` carry `route_id`; the client sends it back with `last_seq` (socket `auth`, SSE `?cursor_route_id=`), and another route's cursor gets `resync`. Consent grant and revoke re-check the route inside the lock (409 `route_changed`), like the import and the stock count. Tested by moving Bansal to a second route. (The API can't move a shop yet, so the dead eviction branch in `update_shop` was removed; the heartbeat catches a move.) |
| 2 | A retried create whose first request is still running gets 409 from the natural unique key (user phone, catalogue id, batch code) instead of the stored 201 | **Accepted.** `replay_after_clash` after the rollback returns the stored response when the clash was our own retry. Tested with the early check disabled (deterministic race). |
| 3 | The push dispatcher's queue receives every event and stops for good on overflow | **Accepted.** The broker filters by type for it (`types=PUSH_TYPES`), and on overflow it subscribes again and logs the dropped pushes (pushes are hints; sockets and replay still carry the events). |
| 4 | A demo reset gives kept device tokens new ids, so a later sign-out `DELETE` misses | **Accepted.** Ids and `last_seen_at` carry over; the test checks the ids are unchanged. |
| 5 | SSE: `after_seq` in the URL overrides `Last-Event-ID` on reconnect | **Accepted.** `Last-Event-ID` wins. Unit test. |
| 6 | The accountant filter is a deny-list (`rate`/`sales` in key names) | **Accepted.** Per-type allow-lists, like drivers; `agent.step` gives the accountant the step name only (trace text quotes rates). The shop projection stays "canonical minus `office` and other shops' `by_shop`": documented as a rule for writers in `projection.py`, to be tested with each payload as later prompts add them. |
| 7 | Socket errors: a binary frame and a DB error in the heartbeat closed with 1011; `RuntimeError` was swallowed broadly | **Accepted.** `_listen` reads raw frames and ignores binary ones; a DB error in the heartbeat re-check is logged and retried at the next beat; only a send on a closed socket is mapped to a disconnect, and other errors propagate. |
| 8 | A demo reset deletes the distributor's idempotency keys | **Accepted as is, documented** (ARCHITECTURE §5.4): a reset reloads everything, so an old outbox write running again on fresh demo data is harmless. |
| T | Tests passing for the wrong reason: the café-helper push filter was never hit; overflow was faked; actor visibility was unchecked; the push test left `app.state.publish` swapped; the disabled-owner check relied on a sleep | **All fixed.** An event to Dhillon (a café-helper shop) and a driver push as an ordering marker; a real overflow (queue of 2, one publish of 4) and a resume that replays the rest; the office sees the actor of a real write; `publish` restored in `finally`. |

Gates after the fixes: ruff ✓, 116 passed on local Postgres 16, contract regenerated.
