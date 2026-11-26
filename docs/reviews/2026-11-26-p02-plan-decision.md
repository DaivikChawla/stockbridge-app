# Decision: p02 plan review (2026-11-26)

**Reviewed:** the first draft of the prompt 02 plan (architecture, data model, event model, API contract).
**Reviewers:** Codex CLI ([codex](2026-11-26-p02-plan-codex.md)) and Antigravity CLI ([gemini](2026-11-26-p02-plan-gemini.md)), same question:
"Find weaknesses in this architecture for a live demo on 3 devices plus a web dashboard: race conditions, missing events, privacy leaks, over-engineering for a 14-day build."

**Tooling note:** as in p01, Codex's configured default model is refused on a ChatGPT account. It was re-run with a supported model passed through `-m`. `scripts/ask-codex.sh` still needs a model option.

## Both agree (acted on)
| Point | Change in the docs |
|---|---|
| Stock moves in the twin as soon as both owners say yes (`stockbridge/agent.py:192`), before anything is on the van. A missed pick-up or short count leaves the twin wrong; moving it only at drop lets a second cycle double-allocate it | `Move` is a transfer with states `proposed → approved → picked_up → delivered`, plus `discrepancy` and `cancelled`. `Lot.reserved_qty` holds approved units; source `qty` drops on the confirmed pick-up, the receiver's lot is created on the confirmed drop. Documents are drafted at approval and revised to the delivered count (ARCHITECTURE §6, DATA_MODEL Move/Lot) |
| Delivery partners on `route:{id}` would receive sales, rates, prices and trace | Three channels: `route:` (admin, accountant), `delivery:` (driver; stops and counts only), `shop:`. An explicit projection table per event type (ARCHITECTURE §5.3) |
| `since` replay plus `resync_required` is a lot to build on three clients in 14 days, and the per-channel cursor was ill-defined | No server replay in the prototype. Clients subscribe, buffer, fetch a snapshot carrying `as_of_seq`, drop buffered events at or below it. `seq` is a route-wide cursor with gaps. Replay is a scale seam (ARCHITECTURE §5.4) |
| 20+ entities and a full contract before the slice works | Every entity and path is tagged `core` or `deferred`; prompt 12 builds `core` first. Khata, reorder, Tally export, FCM, Lyzr and audit UI are `deferred` |
| Raw transcripts on every sale go beyond minimal data | Raw transcripts are never stored. Only parsed lines and the matched words per line (60 chars max). Logs never contain request bodies (ARCHITECTURE §8) |

## Codex only (judged)
| Point | Decision |
|---|---|
| Giver's partial yes is allocated in answer-arrival order; a receiver can be silently cut | **Accepted.** A lot's requests resolve together; supply goes to the fastest seller first; a receiver whose quantity drops gets a new request. A giver's partial yes also triggers a re-plan |
| In-process task queue is not durable | **Accepted.** The `agent_cycle` row is the job (status + lease), claimed by a polling loop in the same process. No Redis |
| Open offers are not invalidated by later sales or stock counts | **Accepted.** Requests carry `lot_version` and `expires_at`; answers are re-checked under the route lock; infeasible → `409 request_closed`, reason `offer_changed` |
| Stale route version "accepted but flagged" is too loose | **Accepted.** Driver count is only a submitted record. Stock changes when the owner confirms that exact count against the current stop. Pick-up and drop are separate records |
| Idempotency scope and concurrent retries | **Accepted.** Key scoped by actor + endpoint, unique constraint, body hash, `in_progress` state, `409 idempotency_in_progress` |
| `route_ids` in the JWT go stale; helper role too broad | **Accepted.** JWT holds `sub`, `distributor_id`, `role`; scope is read from assignments on every request and subscribe. Helpers: onboarding and stock counts for assigned shops only |
| The hand-written YAML could become a second contract | **Accepted.** The YAML header says it is design input; prompt 12's generated `openapi.json` replaces it and the draft is deleted then |
| Too many event types | **Accepted.** 12 event types, each carrying the entity's `version`, `correlation_id` and `actor_id` |

## Gemini only (judged)
| Point | Decision |
|---|---|
| Supabase's transaction pooler breaks session advisory locks; holding a transaction during CP-SAT or NIM exhausts connections | **Accepted.** One process, so a per-route `asyncio.Lock` plus a short `SELECT … FOR UPDATE` on the route row. Solver and LLM calls never run inside a transaction. `pg_advisory_xact_lock` is the multi-instance seam |
| UPI notification can arrive before the final transcript | **Accepted.** The shop app waits up to 1.5 s for the final transcript before posting the sale |
| Late stock counts can overwrite newer sales | **Accepted.** `StockCount.observed_at`; if the lot changed after it, the count is kept and flagged, not applied |
| Agent run while one is running | **Accepted.** `409 cycle_in_progress` |
| Missing `sale.updated`, `demo.reset`, speech stream messages | **Accepted.** All three added |
| Demo shop picker could mix Bansal's cache or outbox with School Road's | **Accepted.** Room rows keyed by `shop_id`; each outbox row is sent with its own shop's session |
| Seed expiry dates fixed to 7 Dec will be expired by the 27 Dec finale | **Accepted.** Seed dates are relative to the reset day |
| Region latency | **Accepted.** Azure Central India and Supabase Mumbai |
| Checksum runs on the phone or the server? | **Accepted.** The phone totals Manual-mode tiles for instant feedback; the server always re-runs `reconcile()` |

## Rejected
None outright. Gemini proposed dropping cursors entirely; we kept `as_of_seq` on snapshots because Codex's point about an event landing between snapshot fetch and subscribe is real and costs one integer.
