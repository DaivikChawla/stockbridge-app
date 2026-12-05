# DATA_MODEL: entities, fields and relations

**Status:** v1, 26 Nov 2026 (prompt 02); built in prompt 12 (27 Nov) with the changes listed in "As built" at the end. Read with `docs/ARCHITECTURE.md` and `backend/openapi.draft.yaml`.
**Scope tags:** `core` = built first in prompt 12 because the PRD §0 slice needs it. `deferred` = designed now, built only after the slice is green (PRD §2 SHOULD/COULD).
**Twin marker:** a field marked **T** is read by the route twin (`backend/twin/`) to compute stock, selling rates, days of cover and at-risk lots.

## Conventions
- Postgres (Supabase) through SQLModel; schema changes only through Alembic migrations.
- Table names are singular snake_case (`sale_line`). API resources are plural (`/sales`).
- Primary keys are UUIDv7 (`id`), sortable by creation time, so they also serve as cursor keys.
- Every tenant table has `distributor_id` (multi-tenant by distributor). Every query is scoped by it before any role check.
- Money is integer **paise** (`*_paise`). The catalogue uses whole rupees today, so the checksum stays exact.
- Times are `timestamptz` in UTC (`*_at`). Calendar dates are `date` in IST (`*_on`).
- Mutable rows have `version int` (bumped on every update) and `updated_at`. Events carry the version; clients ignore older ones.
- Soft state changes use a `status` enum, never deletes, so the trace and audit stay complete.

## ER diagram (core)

```mermaid
erDiagram
    DISTRIBUTOR ||--o{ ROUTE : runs
    DISTRIBUTOR ||--o{ CATALOGUE_ITEM : sells
    DISTRIBUTOR ||--o{ USER : employs
    ROUTE ||--o{ SHOP : serves
    SHOP ||--o{ CONSENT : records
    USER ||--o{ CONSENT : gives
    CATALOGUE_ITEM ||--o{ BATCH : "made in"
    BATCH ||--o{ LOT : "held as"
    SHOP ||--o{ LOT : holds
    SHOP ||--o{ SALE : makes
    SALE ||--|{ SALE_LINE : has
    SALE ||--o| PAYMENT_EVENT : "closed by"
    SALE_LINE }o--|| LOT : "drawn from"
    SHOP ||--o{ STOCK_COUNT : "counted in"
    ROUTE ||--o{ AGENT_CYCLE : runs
    AGENT_CYCLE ||--|{ PROPOSAL : "plans in rounds"
    PROPOSAL ||--o{ MOVE : proposes
    MOVE ||--|{ REQUEST : "asks owners"
    REQUEST ||--o| ANSWER : "answered by"
    MOVE ||--o{ DOCUMENT : drafts
    ROUTE ||--o{ ROUTE_PLAN : "plans a day"
    ROUTE_PLAN ||--|{ STOP : orders
    STOP ||--o{ DELIVERY : "confirmed by"
    MOVE ||--o{ DELIVERY : "picked up / dropped"
```

## Entities

### Distributor `core`
The tenant. One FMCG distributor (e.g. Nandi Distributors, Bengaluru).

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| name | text | |
| city | text | |
| gstin | text null | Shown on draft documents |
| policy | jsonb | **T** Twin policy: `return_window_days` 30, `min_sell_days` 7, `lead_days` 2, `clearance_discount` 0.6, `rate_window_days` 14, `horizon_days` 90 (from `twin.Policy`) |
| doc_seq | jsonb | Next number per document type (`CN`, `INV`, `CLR`, `CLM`) |

### Route `core`
The unit of scale: one van, 25–40 shops, its own lock, plan, events and channels.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| distributor_id | uuid → Distributor | |
| name | text | "Route 4, Jayanagar to JP Nagar" |
| depot_lat, depot_lng | numeric | **T** Start point for stop ordering |
| visit_days | int[] | ISO weekdays the van runs (Tue, Thu in the seed messages) |
| event_seq | bigint | Bumped under the route lock for every event; the client cursor |
| twin_today | date null | Demo only: pins "today" for the seed; null = real date |

### Shop `core`
| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| distributor_id | uuid | |
| route_id | uuid → Route | |
| name | text | "Sri Sai Super Mart" |
| shop_type | text | kirana, provision store, mart |
| address, lat, lng | text, numeric | **T** `lat/lng` for distance in the planner and route order |
| languages | text[] | e.g. `{en,hi}`; first is the app default |
| weekly_budget_paise | int | **T** Owner's cap on extra stock per week |
| spent_this_week_paise | int | **T** Reset each Monday; includes approved moves |
| onboarded_at | timestamptz null | Set by the first saved sale |
| assisted_by_user_id | uuid null → User | JanAI Café helper who onboarded it |

### User `core`
| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| distributor_id | uuid | |
| phone | text | E.164, unique per distributor. Login id (OTP simulated in the prototype) |
| name | text | |
| role | enum | `shop_owner`, `helper`, `distributor_admin`, `accountant`, `delivery_partner` |
| helper_org | text null | "JanAI Café, Jayanagar 9th Block" for café helpers |
| locale | text | `en`, `hi` (Punjabi removed by ADR-020, migration 0005) |

**Assignment** (`user_scope`, `core`): `user_id`, `shop_id null`, `route_id null`. Owners and shop helpers get a `shop_id`; drivers get a `route_id`; café helpers get one row per assigned shop. Scope is always read from here, never from the token.

### Consent `core`
One row per grant. Revoking sets `revoked_at`; a new grant is a new row.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| shop_id | uuid | |
| user_id | uuid | Who agreed (the owner) |
| kind | enum | `microphone`, `notification_access`, `data_use` |
| text_version | text | Which consent text was shown (`mic-v1`) |
| locale | text | Language it was shown in |
| granted_at | timestamptz | |
| revoked_at | timestamptz null | |
| assisted_by_user_id | uuid null | Helper present at the time |

The server refuses `/speech/stream` without a live `microphone` consent and `/payments` without `notification_access`.

### CatalogueItem `core`
| Field | Type | Notes |
|---|---|---|
| id | text | Stable slug, e.g. `surf_20` (matches `backend/app/seed/catalogue.py`) |
| distributor_id | uuid | |
| name, pack | text | "Surf Excel", "₹20 pack" |
| category | text | |
| mrp_paise | int | **T** Retail price; the checksum adds these |
| unit_cost_paise | int | **T** Distributor's landed cost; value at risk, credit notes |
| shelf_life_days | int | |
| aliases | text[] | What people say: `surf`, `surf bada`. Shared aliases across packs are intentional; the UPI amount resolves them |
| local_names | jsonb | `{"hi": ["सर्फ़"]}`: display and STT keyterms |
| active | bool | |

### Batch `core`
A manufacturer batch of one item, known at distributor level.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| distributor_id | uuid | |
| item_id | text → CatalogueItem | **T** |
| batch_code | text | **T** "B2307" |
| expiry_on | date | **T** |
| mfg_on | date null | |

### Lot `core`
A quantity of one batch sitting at one shop. The twin's main input.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| shop_id | uuid → Shop | **T** |
| batch_id | uuid → Batch | **T** (item and expiry via the batch) |
| qty | int | **T** Units on the shelf |
| reserved_qty | int | **T** Units approved to leave on a move but not yet picked up. Planner capacity is `qty − reserved_qty` |
| source | enum | `opening` (Tally import), `delivery`, `move` |
| version | int | Requests record it; an answer against an older version is re-checked |

### Sale `core`
One bill at the counter.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| shop_id | uuid | **T** |
| mode | enum | `auto`, `manual` |
| status | enum | `saved`, `needs_answer`, `flagged`, `cash_confirmed`, `voided` |
| paid_paise | int null | From the UPI amount; null for cash |
| total_paise | int | Sum of lines |
| payment_source | enum | `upi`, `cash`, `simulated_upi` (the demo button; shown with a "Simulated" tag) |
| parser | enum | `llm`, `rules`, `tiles` |
| checksum_result | enum | `match`, `ask`, `mismatch`, `cash_confirm`, `empty` (from `checksum.reconcile`) |
| question | jsonb null | The one-tap question while `needs_answer` |
| client_created_at | timestamptz | **T** When it happened at the counter (outbox items arrive late) |
| idempotency_key | uuid | From the device |
| created_by_user_id | uuid | |
| version | int | Cash bills stay editable |

No transcript and no audio are stored (ARCHITECTURE §8).

### SaleLine `core`
| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| sale_id | uuid | |
| item_id | text | **T** |
| qty | int | **T** |
| unit_price_paise | int | MRP at sale time |
| heard | text(60) | The matched words only ("teen parle g"), never the full utterance |
| lot_id | uuid null | **T** FEFO lot it was drawn from (set by the twin) |

Selling rates are computed from `sale_line` × `sale.client_created_at` over the last `rate_window_days` (a true rolling window; the prototype's `old + qty/w` never decays).

### PaymentEvent `core`
A UPI notification parsed on the phone.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| shop_id | uuid | |
| amount_paise | int | |
| upi_app | enum | `phonepe`, `gpay`, `paytm`, `bhim`, `simulated` |
| posted_at | timestamptz | Notification time |
| notification_hash | text | SHA-256 of app + amount + time + reference. Unique per shop; kept 30 days to stop double counting |
| sale_id | uuid null | The bill it closed |

Payer name and VPA are dropped on the phone and never sent.

### StockCount `core`
The helper's weekly check (PRD C4).

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| shop_id, lot_id | uuid | |
| counted_qty | int | |
| system_qty | int | `lot.qty` when the count was made |
| observed_at | timestamptz | On the device |
| status | enum | `applied` (lot set to the count), `flagged` (the lot changed after `observed_at`; a person decides) |
| counted_by_user_id | uuid | |

Applied counts feed the twin (**T**) through `lot.qty`.

### AgentCycle `core`
One run of the agent on one route. Also the durable job row.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| route_id | uuid | |
| status | enum | `pending`, `running`, `waiting_answers`, `done`, `failed` |
| lease_until | timestamptz null | Claimed by the worker loop; another claim waits until it passes |
| trigger | enum | `manual` (Run agent), `schedule`, `answer` (re-plan) |
| at_risk | jsonb | Snapshot of `twin.at_risk()` at detect (value, mode per lot) |
| value_at_risk_paise | int | ₹5,018 in the seed |
| trace | jsonb[] | `{t, step, msg, data}` in order: `detect`, `refuse`, `plan`, `ask`, `approve`, `partial`, `decline`, `memory`, `replan`, `commit`, `done` |
| started_at, finished_at | timestamptz | |

Only one non-final cycle per route (`409 cycle_in_progress`).

### Proposal `core`
One planning round inside a cycle (round 1, the re-plan after "only 3" is round 2).

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| cycle_id | uuid | |
| round | int | |
| solver | enum | `cp_sat`, `greedy` |
| solve_ms | int | Shown in the trace |
| status | enum | `asking`, `resolved` |

### Move `core`
A planned transfer of units from one lot to one receiving shop. Also the transfer's life on the road.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| proposal_id | uuid | |
| lot_id | uuid → Lot | Source lot |
| from_shop_id, to_shop_id | uuid | |
| item_id | text | |
| mode | enum | `take_back` (credit note + fresh invoice), `clearance` (shop-to-shop at a discount) |
| planned_qty | int | From the planner |
| approved_qty | int | After both answers |
| picked_qty, delivered_qty | int null | Confirmed counts |
| unit_price_paise | int | What the receiver pays |
| status | enum | `proposed`, `approved` (units reserved), `picked_up`, `delivered`, `discrepancy`, `cancelled` |
| version | int | |

**Twin effect by status:** `approved` adds `approved_qty` to the source lot's `reserved_qty`. `picked_up` removes `picked_qty` from source `qty` and `reserved_qty` (in transit). `delivered` creates or tops up a receiver lot with `delivered_qty` (same batch). `cancelled` releases the reservation.

### Request `core`
A question to one owner about one move or one lot (the prototype's `Request`).

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| proposal_id | uuid | |
| move_id | uuid null | Null for a `give` request that covers several moves of one lot |
| lot_id | uuid | |
| shop_id | uuid | Who is asked |
| kind | enum | `give` (holder) or `take` (receiver) |
| qty | int | |
| unit_price_paise | int | |
| message_key | text | i18n key, e.g. `request.give.take_back` |
| message_params | jsonb | Only the asked shop's own numbers (its own selling rate for `take`) |
| lot_version | int | Lot version when asked |
| expires_at | timestamptz | End of the day before the next van visit |
| status | enum | `pending`, `accepted`, `partial`, `declined`, `cancelled`, `expired` |
| cancel_reason | enum null | `holder_declined`, `offer_changed`, `superseded`, `expired` |

### Answer `core`
| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| request_id | uuid | unique |
| user_id | uuid | Who tapped |
| accepted_qty | int | 0 = Decline, `qty` = Approve, else Only N |
| answered_at | timestamptz | On the device (outbox answers arrive later) |
| idempotency_key | uuid | |

**Agent memory** is derived from answers, not stored separately: a `take` decline excludes (shop, item) for the rest of the cycle; a partial caps it at what was taken; a `give` decline locks the lot; an earlier `give` accept is reused so the holder is not asked again.

### Document `core`
Drafts only. An accountant posts them.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| distributor_id | uuid | |
| type | enum | `credit_note`, `invoice`, `clearance_bill`, `brand_claim` |
| number | text | `CN-101`, `INV-101`, `CLR-101`, `CLM-101` from `distributor.doc_seq` |
| shop_id | uuid | Addressee |
| counterparty_shop_id | uuid null | Buyer on a clearance bill |
| move_id | uuid null | Null for brand claims |
| lot_id | uuid | |
| lines | jsonb | `[{item_id, batch_code, qty, unit_paise, amount_paise}]` |
| amount_paise | int | |
| status | enum | `draft`, `revised` (delivered count differed), `void` (move cancelled), `exported` (simulated Tally export, `deferred`) |
| label | text | Always "Draft for the accountant" in the UI |

### RoutePlan `core` (supporting)
The day's ordered stops. A new version every time a commit or cancel changes the route.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| route_id | uuid | |
| run_on | date | Delivery day |
| version | int | Driver confirmations carry it |
| driver_user_id | uuid | |

### Stop `core`
| Field | Type | Notes |
|---|---|---|
| id | uuid | Stable across plan versions while the shop and action stay |
| route_plan_id | uuid | |
| seq | int | Order: pick-ups first, then drops, nearest next (`agent.route()`) |
| shop_id | uuid | |
| action | enum | `pick_up`, `drop` |
| items | jsonb | `[{move_id, item_id, label, qty}]`, no prices (drivers never see prices) |
| status | enum | `pending`, `awaiting_owner`, `done`, `retry`, `skipped` |
| changed_in_version | int null | Lets the app highlight changed stops |

### Delivery `core`
One count at one stop for one move: the driver submits, the owner confirms.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| stop_id | uuid | |
| move_id | uuid | |
| kind | enum | `pick_up`, `drop` |
| expected_qty | int | Stop quantity in the plan version the driver saw |
| counted_qty | int | Driver's count |
| route_plan_version | int | |
| status | enum | `submitted`, `confirmed`, `disputed`, `superseded` |
| owner_user_id | uuid null | Who confirmed on the shop app |
| confirmed_at | timestamptz null | |
| idempotency_key | uuid | |

Stock moves only on `confirmed` (**T**). If the stop's quantity changed after the driver's version, the owner sees both numbers and confirms the counted one, or disputes.

### KhataEntry `deferred`
Udhar (credit) book per shop. COULD in the PRD.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| shop_id | uuid | |
| customer_label | text | What the owner calls them ("Raju, gali 3"); no phone number required |
| amount_paise | int | Positive = given on credit, negative = paid back |
| sale_id | uuid null | |
| noted_at | timestamptz | |

Visible only to that shop's users. Never sent to the distributor.

### ReorderSuggestion `deferred`
PRD journey j.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| shop_id | uuid | |
| for_on | date | Next van day |
| lines | jsonb | `[{item_id, suggested_qty, owner_qty, reason_key}]`, sized from **T** rates and cover |
| budget_left_paise | int | |
| status | enum | `suggested`, `edited`, `sent`, `accepted` |

### AuditEvent `core` (table) / `deferred` (UI)
Who did what, for money, legal and personal-data steps (approvals, consents, document changes, demo resets).

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| distributor_id | uuid | |
| actor_user_id | uuid null | Null = the agent |
| action | text | `request.answered`, `consent.granted`, `document.revised` … |
| entity, entity_id | text, uuid | |
| at | timestamptz | |
| detail | jsonb | No sale lines, no transcripts |

### Event `core` (supporting)
The transactional outbox and live-update log. Written in the same transaction as the change.

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| route_id | uuid | |
| seq | bigint | From `route.event_seq` |
| type | text | One of the types in ARCHITECTURE §5.2 (`EventType` in `app/realtime/events.py`; checked on write) |
| entity, entity_id, entity_version | text, uuid, int | |
| audiences | text[] | Channels it goes to (`route:…`, `delivery:…`, `shop:…`) |
| payload | jsonb | Full canonical entity; projected per audience when sent |
| actor_user_id, correlation_id | uuid | |
| occurred_at | timestamptz | |

Kept 30 days in the prototype (hourly purge). A client whose cursor is older gets `resync`.

### IdempotencyRecord `core` (supporting)
| Field | Type | Notes |
|---|---|---|
| actor_user_id | uuid | |
| endpoint | text | `POST /v1/sales` |
| key | uuid | |
| body_hash | text | |
| status | enum | `in_progress`, `completed` |
| response_status, response_body | int, jsonb | |
| created_at | timestamptz | Purged after 7 days, hourly (ADR-015) |

Unique on (`actor_user_id`, `endpoint`, `key`).

### DeviceToken `core` (supporting, prompt 13)
An FCM registration token for a signed-in app. Replaces `app_user.fcm_token`, which stays in the schema unused (a user can have several phones).

| Field | Type | Notes |
|---|---|---|
| id | uuid | |
| distributor_id, user_id | uuid | Composite key to `app_user` |
| token | text | 20 to 4096 chars. Never returned by the API or logged |
| app | enum | `shop`, `delivery` |
| platform | enum | `android` |
| created_at, last_seen_at | timestamptz | `last_seen_at` moves on every re-registration |

Unique on (`user_id`, `token`): the demo's phone 2 is signed in for two shops, so one token can belong to two users. Kept across a demo reset. Deleted when FCM reports it unregistered.

## What feeds the twin (summary)
| Twin input | From |
|---|---|
| Stock by batch and expiry | `lot.qty`, `lot.reserved_qty`, `batch.expiry_on`, `batch.item_id` |
| Selling rate per shop and item | `sale_line.qty` × `sale.client_created_at` (saved and cash-confirmed sales) over `policy.rate_window_days` |
| Budgets | `shop.weekly_budget_paise`, `shop.spent_this_week_paise` |
| Prices and value at risk | `catalogue_item.mrp_paise`, `catalogue_item.unit_cost_paise` |
| Geography | `shop.lat/lng`, `route.depot_lat/lng` |
| Rules | `distributor.policy` |
| Corrections | `stock_count` (applied), `delivery` (confirmed) |

## As built (prompt 12)
The schema is `backend/app/models/tables.py` and the migration `backend/migrations/versions/0001_core_schema.py`.
Differences from the tables above, from the plan review (`docs/reviews/2026-11-27-p12-plan-decision.md`):
- **Tenant keys everywhere.** Every tenant table has `distributor_id`, including `lot`, `sale_line`, `consent`, `user_scope`, `event` and `idempotency_record`. Parents expose `UNIQUE (distributor_id, id)` and children use composite foreign keys, so no row can point across tenants. `catalogue_item`'s key is `(distributor_id, id)`: two distributors can both have `surf_20`.
- **Same-shop rules in the schema.** `sale_line` carries `shop_id`, with keys to its sale and its lot at that shop; `stock_count` and a `move`'s source lot are keyed the same way.
- **`user` is `app_user`** (`user` is reserved in Postgres). `phone` is unique across all distributors, so OTP login is never ambiguous. `disabled_at` added; role and status are read from here on every request.
- **`user_scope`** holds exactly one of `shop_id` / `route_id` (CHECK), with partial unique indexes per shape.
- **`lot`**: one row per (shop, batch), `UNIQUE (distributor_id, shop_id, batch_id)`; imports and deliveries top it up. `stock_changed_at` moves only with `qty`, so a stock count is flagged only when stock really changed after it was observed.
- **`consent`**: at most one live grant per (shop, kind) (partial unique index).
- **`distributor.is_synthetic`** marks seeded data; the API exposes it as `synthetic`.
- **Types.** Enums are `text` with CHECK constraints (cheaper to extend than Postgres ENUMs); `event.type` is text checked against the registry in code (ADR-015). `agent_cycle.trace` is a `jsonb` array. Lists (`aliases`, `languages`, `audiences`) are `text[]`.
- **`idempotency_record.endpoint`** is the method plus the concrete path (it includes the shop id).
- **Seed policy:** the demo distributor uses `rate_window_days` 28, not 14. Slow movers need the longer window to show a rate, and with whole units it reproduces the prototype's rates exactly (₹5,018 at risk).

## Seed
`backend/app/seed/` turns the prototype seed (`demo_data.py`) into rows. Expiry dates are **relative to the reset day** (bread +2 days, Good Day ₹20 +25, Horlicks +41…), so the same story plays on 12 Dec and 27 Dec. Every seeded row is shown with a "Synthetic data" tag.

## As built (prompt 13)
Migration `backend/migrations/versions/0002_device_tokens.py`: adds `device_token` (RLS on, Data API grants revoked like 0001). Additive only: `app_user.fcm_token` stays, unused. `event.type` is checked against `EventType` on write; p12's `twin.changed` rows are now written as `stock.changed`. ADR-015.

## As built (prompt 15)
Migration `backend/migrations/versions/0004_agent_v2_memory_recovery_approvals.py`, additive (ADR-017):
- **`shop_memory`** (new): `shop_id`, `kind` (`decline`, `cap`, `answer_time`, `channel`), `item_id` null, `value` jsonb, `note` (plain English for the trace), `expires_at` null, `source_request_id`. Unique per (shop, kind, item). RLS on, Data API grants revoked.
- **`request.reminded_at`, `request.whatsapp_at`**: stamped in the same transaction as the reminder or the simulated WhatsApp, so a restart never sends one twice.
- **`answer.channel`** (`app`, `whatsapp`).
- **`move.run_on`**: the van day the move rides on; moves to the next visit day when a stop fails.
- **`stop.fail_reason`** (`shop_closed`, `owner_absent`, `other`).
- **`document.approved_by_user_id`, `document.approved_at`**: the accountant who approved the simulated export.
- **`khata_entry.source`** (`voice`, `tap`), **`khata_entry.created_by_user_id`**.
- **`shop.gstin`** null: most kiranas are unregistered, so their clearance bill is a bill of supply.
- **`agent_cycle.trigger`** also allows `recovery` (a failed stop freed stock).
