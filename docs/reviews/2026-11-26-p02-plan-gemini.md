# Gemini review: p02-plan (2026-11-26)

**Question:** Find weaknesses in this architecture for a live demo on 3 devices plus a web dashboard: race conditions, missing events, privacy leaks, over-engineering for a 14-day build.

**Input:** the prompt 02 plan (first draft), plus AGENTS.md, docs/PRD.md and stockbridge/agent.py read by the reviewer.

Here is a senior review of the Prompt 02 architecture plan against [AGENTS.md](AGENTS.md), [docs/PRD.md](docs/PRD.md), and [stockbridge/agent.py](stockbridge/agent.py). No files were edited.

---

### Critical / High Severity

#### 1. Privacy Leak: `route:{route_id}` channel exposes sales, rates, and prices to `delivery_partner`
- **Where:** Plan → *Real-time* & *Privacy*.
- **The bug:** The plan subscribes `distributor_admin`, `accountant`, and `delivery_partner` to the same `route:{route_id}` channel, while the privacy table states: *"delivery partner sees stops, items and counts, no sales or prices."* Meanwhile, `route:{route_id}` carries `sale.saved`, `twin.rates_changed`, `document.drafted` (amounts), and `agent.trace_appended`. The plan only mentions filtering so a *shop channel* never sees another shop's sales—not filtering within `route:{route_id}`.
- **What to change:** Split into `route:{route_id}` (distributor_admin, accountant) and `delivery:{route_id}` (delivery_partner, receiving only `route.updated`, `delivery.*`), **or** enforce role-based projection per WebSocket connection in the hub. Splitting the channel is simpler and keeps `seq` monotonic per channel.

#### 2. Supabase Pooler vs. Postgres Advisory Locks (`pg_advisory_lock`)
- **Where:** Plan → *Route is the unit* & *Hosting*.
- **The bug:** The plan mandates **"use the pooler URL"** on Supabase **and** **"Postgres advisory lock on `route_id`"**. Supabase's transaction-mode pooler (Supavisor, port 6543) breaks session-level `pg_advisory_lock` (locks can leak across pooled connections or deadlock). Transaction-level `pg_advisory_xact_lock` works with transaction pooling, *but* holding a DB transaction open while running OR-Tools CP-SAT or calling NVIDIA NIM will exhaust free-tier connections.
- **What to change:** Since the prototype is explicitly **one FastAPI process**, replace Postgres advisory locks with an in-process `asyncio.Lock` per `route_id` (plus `SELECT ... FOR UPDATE` on the `route` row only during the short DB commit that bumps `event_seq`). Document `pg_advisory_xact_lock` / worker queue under *Seams for scale*.

#### 3. Race / State Bug: When does `twin.move_units` happen—at `commit` or at `delivery.confirmed`?
- **Where:** [stockbridge/agent.py](stockbridge/agent.py#L204) vs. [docs/PRD.md](docs/PRD.md#L191) (§3g step 4) vs. Plan → *Outbox and idempotency*.
- **The bug:** In `agent.py`, `_commit_ready()` calls `self.twin.move_units(m.lot_id, m.to_shop, qty)` immediately when both owners approve. In PRD §3g step 4, the twin moves units when the driver + owner confirm delivery.
  - If moved at `commit`: a partial/short delivery or "retry" stop leaves the twin wrong.
  - If moved at `delivery.confirmed`: between `commit` and `delivery.confirmed`, a second `run_cycle()` or a sale at `from_shop` sees those units as still available at `from_shop` and can double-allocate them.
- **What to change:** Add `reserved_qty` (or `in_transit_qty`) to `Lot` in `DATA_MODEL.md`. `commit` increments `reserved_qty` on the source lot; `delivery.confirmed` decrements `qty` + `reserved_qty` at `from_shop` and adds `qty` at `to_shop` (using the confirmed count, flagging any variance).

#### 4. Over-Engineering for a 14-Day Build: Kafka-style `since` / `<500` replay + 24+ entities
- **Where:** Plan → *Real-time (Reconcile)*, *DATA_MODEL.md*, *openapi.draft.yaml*.
- **The risk:** With 13 days to the vertical slice gate (9 Dec) and 16 days to demo freeze (12 Dec), building a custom `event` replay protocol (`since` seq tracking in Room/TanStack Query, `<500` event replay, `resync_required` fallback, `version` conflict resolution) on **both** FastAPI and Android/Web is a major time sink and source of subtle desync bugs.
- **What to change:**
  - Keep the `event` table as an append-only audit/outbox log, **but drop `since` replay and `resync_required` for the prototype**. On WebSocket connect/reconnect (including app foreground), the client simply fetches the REST snapshot (`GET /v1/routes/{id}/snapshot` or `GET /v1/shops/{id}/inbox`). On 3 devices with 8 shops, that snapshot is a few KB and guarantees zero missed-event bugs.
  - Defer `KhataEntry` (COULD) and `ReorderSuggestion` (SHOULD) out of the initial `openapi.draft.yaml` / Alembic schema so Prompt 12 and Prompt 18 only build MUST entities first.

---

### Medium Severity

#### 5. Race Condition: UPI notification arrives before Sarvam/LLM finishes parsing
- **Where:** Plan → *Core design* & [docs/PRD.md](docs/PRD.md#L116-L126) (Journey a).
- **The bug:** At a real counter (and in live demos), a customer often scans the QR and pays *while* still finishing their sentence. If the Android `NotificationListenerService` immediately fires `POST /v1/sales` with an incomplete item list, the checksum either fails or locks in a wrong match.
- **What to change:** Specify a short settle/debounce window (e.g., 800–1200 ms after UPI notification if the speech stream is still active/pending final parse) before running checksum, keeping total notification-to-saved-bill under the 3 s target.

#### 6. Race Condition: Sales or stock counts arriving between Agent Round 1 and Round 2
- **Where:** [stockbridge/agent.py](stockbridge/agent.py#L84-L115) & Plan → *Outbox*.
- **The bug:**
  1. If `from_shop` sells 2 units of an at-risk lot while `to_shop` is answering an offer, Round 2 (`_plan_round`) or `_commit_ready` can commit more units than remain on the lot.
  2. If a JanAI Café helper records a `StockCount` offline and it flushes an hour later after a move or sales, blindly setting `lot.qty = counted_qty` clobbers newer transactions.
- **What to change:**
  - Clamp `Move` quantities against `lot.qty - lot.reserved_qty` inside `_commit_ready` under the route lock.
  - Give `StockCount` an `observed_at` timestamp; if `lot.updated_at > observed_at`, accept the row for audit (`stockcount.recorded`) and flag it rather than overwriting `lot.qty`.
  - Define what happens if `POST /v1/agent/cycles` is called while a cycle is already `active` (reject with `409 cycle_in_progress` or cancel the prior cycle).

#### 7. Missing Events & Contradictory Checksum Location
- **Where:** Plan → *Real-time (Event types)* & *Outbox*.
- **Gaps:**
  1. **Checksum location contradiction:** [docs/PRD.md](docs/PRD.md#L104) says *"Sale ingest API that runs the checksum"*, while the Plan says offline Manual mode runs a local checksum on the phone. Clarify that the client runs checksum for instant local UX / offline Manual mode, and the server **re-validates** on `POST /v1/sales` (returning `422 checksum_ambiguous` if unresolved).
  2. **Missing `sale.updated` event:** PRD §3d notes cash bills stay editable from the bill list; editing a cash bill must update the twin and emit `sale.updated` (or `twin.rates_changed` + `twin.lots_changed`).
  3. **Missing `demo.reset` event:** For 5 consecutive rehearsals and the live finale, `POST /v1/demo/reset` needs a broadcast event so all 3 phones and the dashboard clear local state/Room cache without manual app restarts.
  4. **Missing `stop.updated` / `delivery.retry`:** Journey g step 5 ("Owner not there -> stop marked 'retry'") has no dedicated event unless `delivery.flagged` covers it—explicitly document that.
  5. **`/v1/speech/stream` schema:** Journey a shows live item chips as the customer speaks, so `/v1/speech/stream` needs explicit `transcript.partial`, `transcript.final`, and `items.parsed` server messages in `openapi.draft.yaml`.

#### 8. Privacy Leak: Phone 2 Demo Shop Picker & 30-day Transcript Storage
- **Where:** Plan → *Auth* & *Privacy*.
- **The bug:**
  1. Phone 2 switches between Bansal and School Road via the Demo drawer. If Room's cache/outbox and the WS `shop:{shop_id}` subscription aren't keyed/cleared on shop switch, Phone 2 can display Bansal's offers or flush Bansal's outbox item under School Road's session.
  2. Storing raw `Sale.transcript` for 30 days risks retaining customer PII spoken at the counter (names, phone numbers, udhar mentions).
- **What to change:**
  - Key Room tables by `shop_id` (and pause/clear non-active shop WS subscriptions on switch).
  - Never include `transcript` in `sale.saved` events or distributor endpoints; restrict it to an internal eval/debug field or strip non-catalogue words.

---

### Low Severity / Demo-Day Traps

#### 9. Hardcoded Seed Dates vs. 27 Dec Finale
- **Where:** [stockbridge/agent.py](stockbridge/agent.py#L25) (`BASE_DATE = dt.date(2026, 12, 7)`).
- **The issue:** The plan notes converting integer `today` to real dates. If seed batch expiry dates are hardcoded relative to Dec 7, by the **27 Dec finale** those batches will already be expired and the agent will refuse everything instead of planning moves!
- **What to change:** Make `POST /v1/demo/reset` (and the seed script) compute batch expiry dates **relative to `CURRENT_DATE`** (e.g., Bread `today + 2d`, Horlicks `today + 41d`, Good Day `today + 25d`).

#### 10. Region Pinning & `SpeechRecognizer` / Sarvam Latency
- **Where:** Plan → *Hosting and cost per shop*.
- **The issue:** Azure App Service B1 + Supabase Free Tier in different regions will add 50–100 ms per DB query, hurting the `< 3 s` sale latency target.
- **What to change:** Pin Azure App Service and Supabase to the same region (e.g., Central India / Mumbai) and keep the `/v1/ws` + `/v1/speech/stream` endpoints warm.

---

### Summary of Recommended Plan Changes (Before Writing Docs)
1. **Fix `route:{route_id}` privacy:** Separate `delivery:{route_id}` for `delivery_partner` so sales/prices/documents never reach the delivery app.
2. **Simplify locking & sync for 14 days:** Use `asyncio.Lock` per `route_id` (no `pg_advisory_lock` over Supabase's pooler) and REST-snapshot-on-reconnect instead of `since` / `<500` WS event replay.
3. **Add `reserved_qty` to `Lot`:** Prevent double-allocation between `commit` and `delivery.confirmed`.
4. **Add demo-critical events & date-relative seeding:** Add `sale.updated`, `demo.reset`, `/v1/speech/stream` chip messages, and relative expiry dates in `seed`.
