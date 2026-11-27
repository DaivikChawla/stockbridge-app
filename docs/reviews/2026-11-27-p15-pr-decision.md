# p15 PR review: decision

PR #41 (`p15-agent-v2`). Codex is out of usage until 26 Dec, and agy gives no output in headless mode (see the plan decision), so a fresh reviewer subagent with no context from this session read the diff. It reported 15 findings, all traced in code.

## Fixed
| # | Finding | Fix |
|---|---|---|
| 1 | The CP-SAT solve blocked the event loop | `asyncio.to_thread` in the worker and in `run_round` (CP-SAT releases the GIL). |
| 2 | The tick endpoint claimed cycles on every route; a simulated `now` stranded their leases | `claim(route_id)` filters in SQL, and leases always use the real clock. |
| 3 | The accountant could read selling rates through `message_params` | 404 on `/shops/{id}/requests` for the accountant; `message_params` are emptied in the cycle detail. Tested. |
| 5 | An error before the lock, or in the sweep, was never turned into a failed cycle and blocked other routes | The snapshot plan falls back to planning under the lock (which marks the cycle failed if it errors too); each route's sweep has its own try. |
| 6 | The simulated fallback alone marked a shop as a WhatsApp answerer | Only an answer sent with `channel: whatsapp` sets that memory. |
| 7 | `answered_at` from the device was not bounded | Clamped to the range from the request's creation to now. |
| 8 | The approval audit missed a holder's yes reused from an earlier round | `approved_by` includes the holder's answers on that lot anywhere in the cycle. Tested: every approval names two owners. |
| 9 | Cancelling a move didn't flag documents already exported | An audit row `document.reversal_needed`, also listed in the trace line. |
| 11 | A "no" to a reduced re-ask became a 14-day decline | Re-asks carry `reduced: true`; declining one is not remembered as a decline. |
| 12 | An evening ask could expire before its first reminder | The reminder comes at half the answer window if that is sooner, and WhatsApp at three quarters. |
| 13 | The buyer on a clearance bill got no event for it | A `document.drafted` event also goes to the buyer's shop. A tax document must name the supplier, so the bill shows the seller. |
| 15 | The twin was reloaded per move under the lock | Cached once per step on `Ctx`. |
| 10 (part) | A stale suggestion could be sent in a later week | 409 `suggestion_stale` when the suggestion's van day has passed. |

Also fixed before the review: when every receiver says no, the open question to the holder is withdrawn instead of hanging.

## Deferred, with reasons
| # | Finding | Why deferred |
|---|---|---|
| 4 | Route rebuild and failed stops ignore `picked_up` moves | Nothing sets `picked_up` until pick-up confirmation is built (prompts 25 and 26). Those prompts must build plans from `approved` plus `picked_up` moves, and handle a failed drop with the stock on the van. |
| 10 (rest) | Take-back lines in a sent reorder don't reserve the lot or ask its holder | Taken as a preference: the order says which stock should come from returns, and the next agent cycle asks the holder as usual. A follow-up can turn sent take-back lines into agent requests. |
| 11 (rest) | A receiver who is cut short holds up the other receivers of that lot until it answers | This follows ARCHITECTURE §4: a lot resolves together. Re-asks expire at the van day like any request. |
| 14 | The holder's "no" to giving is not remembered across cycles | In-cycle it locks the lot. A cross-cycle `give` decline memory is a small follow-up; the stock keeps ageing, so asking again next week is reasonable. |
| 15 (rest) | A publish error after the commit marks the cycle failed | The broker only enqueues, so it does not raise in practice. Left as is. |
| — | Promise #3: "up to 3 re-solves" | Built as one re-solve under the lock when the route changed. That is enough; the decision file overstated it. |
| — | Promise #10 with an open cycle | Stock freed by a failed stop is planned in the open cycle. A new move still needs a fresh `take` yes; the holder's earlier yes for that lot is reused, as for any re-plan. |
