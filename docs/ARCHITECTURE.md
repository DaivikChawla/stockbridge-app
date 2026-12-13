# ARCHITECTURE: Stockbridge prototype

**Status:** v1, 26 Nov 2026 (prompt 02). Scope comes from `docs/PRD.md`; entities from `docs/DATA_MODEL.md`; the API draft is `backend/openapi.draft.yaml`; choices are recorded in `docs/DECISIONS.md`.
**Reviewed:** Codex and Gemini, reconciled in `docs/reviews/2026-11-26-p02-plan-decision.md`.

**Design rule for the 14-day build:** one API process, one database, three clients. Everything that only matters at scale is written down as a seam (§13), not built.

---

## 1. System diagram

```mermaid
flowchart LR
  subgraph Phones["Android (Kotlin, Compose)"]
    SHOP["Shop app<br/>counter, inbox, stock, consent<br/>Room cache + outbox"]
    DEL["Delivery app<br/>route, stops, counts<br/>Room cache + outbox"]
  end
  WEB["Distributor dashboard<br/>Next.js on Vercel"]

  subgraph API["API service: FastAPI, one process on Azure App Service (Central India)"]
    REST["REST /v1"]
    HUB["WebSocket hub /v1/ws/route, /v1/ws/shop<br/>projections route:, delivery:, shop:"]
    SPX["Speech proxy /v1/ws/speech/{shop_id}<br/>audio in memory only"]
    WRK["Agent worker loop<br/>claims agent_cycle jobs"]
    CORE["Pure core<br/>twin, planner (CP-SAT), checksum, parsers"]
  end

  PG[("Postgres on Supabase (Mumbai)<br/>domain tables + event outbox")]
  SARVAM["Sarvam Saaras<br/>streaming STT + keyterms"]
  NIM["NVIDIA NIM<br/>LLM parse, owner wording"]
  FCM["Firebase Cloud Messaging<br/>(SHOULD)"]
  LYZR["Lyzr messaging agent<br/>(SHOULD, if credits)"]
  TALLY["Tally file import / export<br/>(Simulated)"]

  SHOP -- "REST + Idempotency-Key" --> REST
  DEL -- "REST + Idempotency-Key" --> REST
  WEB -- "REST (TanStack Query)" --> REST
  SHOP <-- "events" --> HUB
  DEL <-- "events" --> HUB
  WEB <-- "events" --> HUB
  SHOP -- "PCM frames after VAD" --> SPX
  SPX <--> SARVAM
  REST --> CORE
  WRK --> CORE
  CORE -. "parse fallback chain" .-> NIM
  REST --> PG
  WRK --> PG
  HUB -. "after commit" .- PG
  WRK -. "push when app closed" .-> FCM
  FCM -.-> SHOP
  FCM -.-> DEL
  WRK -. "owner message text" .-> LYZR
  WEB -- "upload sample file" --> TALLY
  TALLY --> REST
```

Dotted lines are SHOULD items or fallbacks. Everything inside the API box runs in **one** Python process in the prototype.

## 2. Components

| Component | Runs where | Job | Notes |
|---|---|---|---|
| Shop app | Android, min SDK 29; S24 in the demo | Counter (Auto and Manual), UPI listener, inbox, stock list, stock check, consent, onboarding | `NotificationListenerService`, foreground mic service with on-device voice activity detection (VAD), Room cache + outbox |
| Delivery app | Android | Today's stops, counts, live re-order | Never receives prices or sales (§8) |
| Dashboard | Next.js on Vercel | Twin, at-risk lots, refusal card, planner, trace, documents, evals | Reads REST, listens on `route:{id}` |
| REST API | FastAPI | All writes, all snapshots | Every write goes through the route lock (§3) |
| WebSocket hub | same process | Fans committed events out to channels | Holds sockets in memory; per-connection auth from DB assignments |
| Speech proxy | same process | Streams PCM from the phone to Sarvam, returns partial and final transcripts and parsed items | Sarvam key stays on the server; audio never touches disk |
| Agent worker | same process, asyncio loop | Claims `agent_cycle` rows (status + lease) and runs detect → refuse → plan → ask | Durable: a restart picks the job up again |
| Pure core | library inside `backend/` | `twin`, `planner`, `checksum`, `capture` | Same functions the evals and tests call; no I/O |
| Postgres | Supabase, Mumbai | Source of truth + event outbox | Pooler URL; no session-level locks (§3) |
| Sarvam | external | Speech to text with catalogue keyterms | MUST path for Auto mode |
| NVIDIA NIM | external | LLM parse constrained to catalogue ids; 12 s timeout | Falls back to the rule parser silently |
| FCM | external | Wake a closed app for a new offer or route change | SHOULD; WebSocket covers the open app |
| Lyzr | external | Answers an owner's questions about one request (`POST /v1/requests/{id}/ask`), grounded on that request only | SHOULD; off until `LYZR_API_KEY` is set, then NIM, then a template (§8.4); never decides moves |
| Sarvam Bulbul | external | Reads requests and bill outcomes aloud in the owner's language | Cached per message; never user audio (§8.4) |
| Tally | simulated | Sample file import (catalogue + opening stock), document export | "Simulated" tag in the UI |

## 3. Concurrency: the route is the unit

Every write that touches stock, the agent or the route belongs to exactly one route. The API serialises them per route.

- **Per-route `asyncio.Lock`** in the single process. Held around: sale ingest, sale edits, answers, commit and allocation, delivery submit and confirm, stock counts, demo reset.
- Inside the lock, one short DB transaction: `SELECT … FROM route WHERE id = :r FOR UPDATE`, write domain rows, bump `route.event_seq`, insert `event` rows, commit. After commit the hub sends the events.
- **CP-SAT and NIM never run inside a DB transaction.** The worker reads a twin snapshot, solves outside the lock (under 2 s for 40 shops, PRD §5), then takes the lock and re-checks lot versions before writing the proposal.
- Why not Postgres advisory locks: Supabase's transaction pooler does not keep session-level locks, and holding a transaction through a solve would tie up the free tier's few connections. `pg_advisory_xact_lock(route_id)` is the swap-in when there is more than one API instance (§13).

**Races this removes, and how:**

| Race | Handling |
|---|---|
| Two owners answer at the same moment | Serialised by the lock; the second sees the first's effect |
| An answer arrives while a re-plan is being solved | The re-plan writes under the lock after re-checking; the answer is applied first or the request is `cancelled (superseded)` and the owner sees "This offer changed" |
| A sale uses up an at-risk lot after the offer went out | Answer is re-validated: if `lot.qty − lot.reserved_qty` no longer covers it, `409 request_closed` with reason `offer_changed`, and a re-plan is queued |
| Run agent clicked twice | Only one non-final cycle per route: `409 cycle_in_progress` |
| A helper's offline stock count arrives after newer sales | `stock_count.observed_at` < lot's last change → recorded as `flagged`, not applied |
| Outbox retry while the first request is still running | Idempotency record `in_progress` → `409 idempotency_in_progress`; the client retries later and gets the stored response |
| UPI notification lands before the final transcript | Shop app waits up to 1.5 s for `transcript.final` before posting the sale (inside the 3 s target) |

## 4. The agent cycle

The prototype's in-memory `RouteAgent` (`backend/agent/agent.py`) becomes rows. The steps and the hard rules stay the same.

```mermaid
stateDiagram-v2
  [*] --> pending: Run agent / schedule
  pending --> running: worker claims (lease)
  running --> waiting_answers: detect, refuse, plan, ask
  running --> done: nothing to move
  waiting_answers --> running: all requests for a lot resolved and some were declined or partial (re-plan)
  waiting_answers --> done: all answered, nothing left to plan
  running --> failed: error (trace says why)
```

1. **Detect.** `twin.at_risk()` on a snapshot; store the list and value on the cycle.
2. **Refuse.** Lots in mode `claim` or `expired` get a draft `brand_claim` and a `refuse` trace line. The dashboard shows the refusal card from that line.
3. **Plan.** `planner.plan()` with `excluded`, `caps` and locked lots derived from earlier answers in this cycle. Writes a `proposal` (round n, solver, ms) and its `move` rows (`proposed`).
4. **Ask.** One `give` request per lot to the holder (skipped if the holder already agreed in an earlier round: the `memory` line), one `take` request per move to each receiver. Requests carry `lot_version` and `expires_at`.
5. **Answers.** Each answer is applied under the lock. When **all requests for one lot** are answered, that lot resolves together:
   - supply = the holder's accepted quantity (all, part or none);
   - it is allocated to accepted receivers, fastest seller first, each capped at what it accepted;
   - a receiver who would get less than it accepted gets a **new** request for the smaller number (never a silent cut);
   - resolved moves become `approved`: units are reserved on the source lot, receivers' `spent_this_week` goes up, drafts are written (credit note + invoice, or clearance bill), and the route plan gets a new version.
6. **Re-plan.** If any `take` was declined or partial, or a `give` was partial, the cycle goes back to `running` for round n+1 (`trigger=answer`). Declines and caps from this cycle are respected; a holder who already agreed is not asked again.
7. **Done** when every request is final and the last round planned nothing new.

Requests that pass `expires_at` become `expired`; the dashboard lists them as "no answer, try next week".

## 5. Real-time

Built in prompt 13 (ADR-015). Code: `backend/app/realtime/`.

### 5.1 Streams
One stream per screen, chosen by the path. The token is never in the URL: the first client message is `{"type":"auth","token":…,"last_seq":n|null,"route_id":…|null}`, within 10 s (`route_id` is the route the cursor came from, as `ready` and `ping` report it).

| Stream | Who may open it | Projection | Carries |
|---|---|---|---|
| `GET /v1/ws/route/{route_id}` | distributor_admin, accountant of that distributor | `route:{id}` (admin, or accountant without sales, requests, rates) | Stock, twin, agent steps, requests and answers (all shops), moves, documents, route plan, deliveries |
| same path | delivery_partner assigned to that route | `delivery:{id}` | Route plan and stops (items and counts, no prices), delivery records, demo reset |
| `GET /v1/ws/shop/{shop_id}` | the shop's owner and counter helpers (not JanAI Café helpers) | `shop:{id}` | Its own sales, its own lots, requests addressed to it, moves where it gives or takes, its stop, its documents |

Scope comes from `user_scope` in the database when the stream opens, again on every heartbeat, and at once when an admin changes a user (the broker evicts the stream; the client reconnects and is authorised again). A shop moved to another route (no API for it yet) is caught at the next heartbeat and closed with 4001. Close codes: 4400 bad first message, 4401 sign in again, 4403 role can't use this stream, 4404 not found or not yours, 4408 no auth in time, 4001 access changed (reconnect), 1013 too slow (reconnect and resume).

**SSE fallback** for the dashboard: `GET /v1/routes/{route_id}/events/stream` (and `/v1/shops/{shop_id}/events/stream`), the same events and rules, `Authorization` header (a fetch-based SSE client), resume with `Last-Event-ID` or `?after_seq=`. **JSON catch-up:** `GET /v1/routes/{route_id}/events?after_seq=` (and the shop equivalent). `scripts/tail-events.sh` prints a stream live.

### 5.2 Event types
Envelope (`EventOut` in `openapi.json`):

```json
{ "type": "request.answered", "channel": "shop:…", "seq": 1842,
  "occurred_at": "2026-12-12T10:41:07Z", "entity": "request", "entity_id": "…",
  "version": 3, "actor_id": null, "correlation_id": "…", "data": { } }
```

`actor_id` is shown to office roles, and to a shop or driver only when they are the actor. The registry is `EventType` in `app/realtime/events.py`; writing an unknown type fails.

| Type | When | `data` (canonical; §5.3 says who sees what) |
|---|---|---|
| `sale.saved` | A bill saves (UPI match, one-tap answer, cash confirm) | Sale with lines, plus `day` and `item_qty` |
| `sale.needs_answer` | The checksum needs the owner's one tap | Sale with the question |
| `sale.updated` | A cash bill is edited or voided, or a flagged bill is fixed | Sale with lines |
| `stock.changed` | Lot quantities or reservations change (import, count, move) | `shop_id`, `lot_ids`, `reason` |
| `twin.updated` | Selling rates or at-risk lots recomputed | Summary + `by_shop` |
| `agent.cycle_started` | A cycle or a re-plan round starts | Cycle summary |
| `agent.step` | Each trace line: `detect`, `refuse`, `plan`, `ask`, `answer`, `replan`, `commit` | `{step, msg, data}` |
| `request.created` | The agent asks an owner | Request with message key and params |
| `request.answered` | The owner answered | Request + answer |
| `request.updated` | Cancelled, expired or superseded ("This offer changed") | Request |
| `move.committed` | Both owners agreed: units reserved, drafts written | Move |
| `move.updated` | Picked up, delivered, discrepancy, cancelled | Move |
| `document.drafted` | A draft is created, revised or voided | Document |
| `route.updated` | New route plan version | Full stop list + `changed_stop_ids` |
| `delivery.updated` | The driver submits a count | Delivery |
| `stop.confirmed` | The owner confirms or disputes the count | Delivery |
| `consent.changed` | A consent is granted or withdrawn | Status only |
| `demo.reset` | Seed reset (demo drawer / dashboard) | `{}`; clients drop caches and re-fetch |

FCM push (ADR-009) for `request.created`, `route.updated` and `sale.needs_answer`: data-only messages with ids and a deep link (`stockbridge://shop/{shop_id}/requests/{id}`, `…/sales/{id}`, `…/route`, `stockbridge://delivery/route/{route_id}`), never prices, items, names or sales. Recipients are read from the database at send time.

### 5.3 What each audience receives
Events are stored once in canonical form and **projected per audience** when sent (`app/realtime/projection.py`). A rule is needed for every (type, audience); without one nothing is sent. Payload conventions: `shop_id` names the shop an event is about; `office` holds office-only detail; `by_shop` holds per-shop detail (a shop gets only its own entry).

| Event | `route:` admin | `route:` accountant | `delivery:` driver | `shop:{id}` owner, helper |
|---|---|---|---|---|
| `sale.saved` / `sale.updated` | Shop id, day, status, item totals (no bill lines, amounts or payer) | never | never | Full sale, **only for its own shop** |
| `sale.needs_answer` | never | never | never | Its own only |
| `stock.changed` | yes | yes | never | Its own lots |
| `twin.updated` | yes | never | never | Its own slice of `by_shop` |
| `agent.cycle_started` / `agent.step` | yes | yes, without rates | never | never |
| `request.*` | yes | never | never | **Only requests addressed to this shop** |
| `move.committed` / `move.updated` | yes | yes, without rates | never | Moves where this shop gives or takes, without `office` |
| `document.drafted` | yes | yes | never | Documents addressed to this shop |
| `route.updated` | yes | yes, without rates | **Allow-listed** stop fields: items and counts, places and times, no prices | Only its own stop (or `stop: null` when it was removed) |
| `delivery.updated` / `stop.confirmed` | yes | yes | Allow-listed fields (its route) | Deliveries at its own stop (for the confirm tap) |
| `consent.changed` | yes (status) | never | never | Its own |
| `demo.reset` | yes | yes | yes | yes |

### 5.4 How clients reconcile
- `seq` is a route-wide cursor. A stream sees only some events, so gaps are normal. Keep the last `seq` received and its `route_id` (events carry `seq`; `ready`, `resync` and `ping` carry `head_seq` and `route_id`). A cursor from another route (the shop moved) always gets `resync`, and an event from another route never moves the cursor.
- **Reconnect** (including app resume): send `last_seq`. The server subscribes first, reads `head_seq`, replays the stream's events in `last_seq < seq <= head_seq` from the `event` table, sends `ready{head_seq}`, then live events above `head_seq`. Nothing is missed and nothing arrives twice.
- **First connect, or `resync`**: no replay (`resync` when `last_seq` is ahead of the server, older than the oldest kept event, or more than 500 events behind). Buffer live events, fetch REST state (it is at least `head_seq`), then apply the buffer. Apply = upsert by `entity_id`, ignoring an event whose `version` is older than what the client holds; `stock.changed` names lots to refetch. Snapshot endpoints added by later prompts (plan, inbox) return `as_of_seq` read in their transaction.
- Server `ping` every 15 s; the client may `ping` and gets `pong`. A client that misses two pings reconnects.
- Events are kept 30 days; idempotency keys 7 days (hourly purge, `app/realtime/housekeeping.py`). A demo reset deletes the demo distributor's events and keys: an outbox write from before a reset runs again on the fresh data (accepted for the demo).
- The broker is in-process (`LocalBroker`) behind a `Broker` interface; a broker over Postgres `LISTEN/NOTIFY` or Redis can replace live fan-out for more than one API process, since replay already reads Postgres (§13).

## 6. A move from plan to shelf

Approval is not movement. Stock changes only when people on both ends confirm a count.

```mermaid
stateDiagram-v2
  [*] --> proposed: planner
  proposed --> approved: holder and receiver both said yes (units reserved on the source lot)
  proposed --> cancelled: a decline or offer_changed
  approved --> picked_up: driver count + holder confirms (source qty drops, in transit)
  approved --> cancelled: holder or distributor cancels (reservation released, drafts voided)
  picked_up --> delivered: driver count + receiver confirms (receiver lot created)
  picked_up --> discrepancy: counts differ or receiver disputes
  discrepancy --> delivered: distributor resolves
```

- **Documents** are drafted at `approved` with the approved quantity and revised (`revised`) to the delivered quantity, or voided if the move is cancelled.
- **Delivery records.** The driver's count creates a `delivery` with status `submitted` and the plan version they saw. The owner's app shows "Driver counted 9 Horlicks. Confirm?" Only the owner's confirm changes stock. If the stop changed after the driver's version, the owner sees both numbers and confirms the counted one or disputes.
- **Owner not there:** the stop goes to `retry`; stock stays on the van (`picked_up`) and shows as in transit on the dashboard.

## 7. Online-first with an outbox

The server is the source of truth and every screen is live. Room on Android holds a start-up cache and an outbox.

| Item in the outbox | Endpoint | Offline behaviour |
|---|---|---|
| Sale (Manual mode or cash) | `POST /v1/sales` | Saved as "Waiting to send" |
| Answer to an offer | `POST /v1/requests/{id}/answer` | Saved; if the offer changed meanwhile, the server returns `409 request_closed` and the inbox shows "This offer changed" |
| Delivery count (driver) | `POST /v1/stops/{id}/deliveries` | Saved |
| Delivery confirm (owner) | `POST /v1/deliveries/{id}/confirm` | Saved |
| Stock count (helper) | `POST /v1/stock-counts` | Saved with `observed_at` |

- Each row gets a UUID **`Idempotency-Key`** when it is created on the phone, and is sent in order per kind with backoff.
- Server: `idempotency_record` unique on (actor, endpoint, key) with a body hash. Same key and body → stored response. Same key, different body → `422 idempotency_mismatch`. Still running → `409 idempotency_in_progress`.
- Room rows are keyed by `shop_id`, and each outbox row is sent with that shop's session. On phone 2 (Manjunatha and New Hira via the Demo picker) one shop's items never go out under the other.
- **Offline sales are Manual mode only.** Tiles name exact packs, so the phone totals them for instant feedback; cash bills are owner-confirmed. The server always re-runs `checksum.reconcile()` when the sale arrives. Auto mode needs the network (Sarvam), so offline it shows "Switch to Manual". There is no Kotlin port of the checksum.

## 8. Privacy and consent

### 8.1 Who can read what

| Data | shop_owner / shop helper | JanAI Café helper | distributor_admin | accountant | delivery_partner |
|---|---|---|---|---|---|
| Its own sales and bill lines | Read, write | No (only onboarding + stock count) | **No bill lines**; item totals per shop per day | No | No |
| **Another shop's sales or selling rates** | **Never** | **Never** | Totals and rates, all shops (own tenant) | No | **Never** |
| Its own lots and expiry | Read | Read + stock count, assigned shops | Read, all shops | Read | No |
| Requests (offers) | Only those addressed to its shop; a `take` offer quotes only its own selling rate | No | All | No | No |
| Moves and route stops | Its own stop and its own moves | No | All | Moves | Stops on its route, items and counts, **no prices** |
| Documents | Those addressed to it | No | All | All (drafts to post) | No |
| Agent trace | No | No | Yes | Yes | No |
| Khata (udhar) | Its own | No | **No** | No | No |
| Consent records | Its own | Those it witnessed | Yes (status only) | No | No |
| UPI payment events | Its own (amount, app, time) | No | Amount totals only | No | No |
| Audio | Never stored anywhere | | | | |
| Raw transcripts | Never stored anywhere | | | | |

Enforcement: tenant filter (`distributor_id`) on every query, then the role scope from `user_scope`, in one repository layer, **plus** the per-audience projection for events (§5.3). Prompt 12 adds a pytest privacy suite that logs in as Manjunatha and tries REST (`/sales?shop_id=sharma`, guessed UUIDs, cursors, snapshots) and asserts nothing about Sri Sai's sales or rates comes back; prompt 13 adds the same for streams (`/v1/ws/shop/{sharma}` → 4404, and none of Sri Sai's events reach Manjunatha's stream, live or replayed).

### 8.2 Audio, transcripts, notifications
- **Audio** is captured only while the foreground mic service runs (visible indicator) and only after VAD detects speech. Frames go from memory to Sarvam through the proxy and are dropped. Nothing is written to disk, the database or logs.
- **Transcripts** are used in memory to parse items. Only the matched words per line (`sale_line.heard`, 60 chars max) are stored. Request bodies are never logged.
- **UPI notifications:** the phone parses the amount, the app and the time, computes a hash for de-duplication and drops the payer's name and VPA before anything is sent.
- **Processors:** Sarvam (audio) and NVIDIA NIM (item words) are listed in the consent text and the README.

### 8.3 Consent
- Three kinds, each a separate screen with a plain "why": `microphone`, `notification_access`, `data_use`. Each grant is a row with the text version, language, time and the helper present (journey h).
- Refusing the mic → Manual mode only. Refusing notifications → amount typed or cash. Refusing data use → the shop's sales stay on its own phone and are not used for the twin (it cannot receive offers).
- The server refuses `/v1/ws/speech/{shop_id}` (close 4403) and `/v1/counter/{shop_id}/heard` without a live `microphone` consent, and `/v1/payments/notification` without `notification_access` (`403 consent_missing`). The socket re-checks consent on every final transcript.

### 8.4 Owner messages, questions and voice (prompt 16, ADR-018)

- **Text.** Every message the agent sends or speaks comes from `backend/messaging/templates.json` (en, hi), filled from the request's stored `message_params` through the key's allow-list. A `take` key lists only the receiver's own numbers (qty, item, expiry, van day, its own weekly sales, prices), never the giver's name, batch, stock or sales; a test renders it with poisoned params. Hindi is marked "needs native review", all wording "needs brand review".
- **Questions.** `POST /v1/requests/{id}/ask` (the shop's owner and counter helpers, and the admin): **Lyzr → NIM → template**. The prompt holds that one request and a fixed policy, the owner's question wrapped as data, and earlier questions (never earlier answers). Each answer is checked: no number outside the grounding (Devanagari and Gurmukhi digits included), no other shop's name (names are loaded only by the check), at most 600 characters. The trace line (`explain`) and the audit row say who answered and why the others were skipped; the question text is not stored. No DB transaction is open during the model call; the trace line is written under the route lock.
- **Voice.** `GET /v1/requests/{id}/audio`, `GET /v1/sales/{id}/audio` (bills: owner and counter helpers only). Sarvam Bulbul, cached on disk per (model, speaker, locale, text): audio of our own messages, never anything a user said. One live call per message, even under repeated taps; 503 `tts_unavailable` → the app hides Listen.
- **WhatsApp fallback (Simulated).** The agent's reminder sweep and the "prefers WhatsApp" memory send the owner's message, in the owner's language, through `MessageSender`. The simulated sender logs key, locale and length (never the text or a phone number); the audit row keeps the text and `"label": "Simulated WhatsApp"`.

## 9. Auth and tenancy

- **Phone + OTP, simulated** for the demo: `POST /v1/auth/otp/request`, `POST /v1/auth/otp/verify`. The OTP is fixed in demo mode and the screen says "Simulated OTP".
- The token (JWT, 12 h) holds only `sub`, `distributor_id` and `role`. Which shops or routes a user can reach is read from `user_scope` on every request and when a stream opens; an admin's change ends the user's streams at once (§5.1).
- Roles: `shop_owner`, `helper` (a shop's counter helper, or a JanAI Café helper with `helper_org`, limited to onboarding and stock counts for assigned shops), `distributor_admin`, `accountant`, `delivery_partner`.
- Multi-tenant by distributor: every tenant table has `distributor_id`; cross-tenant ids return `404`, not `403`, so ids can't be probed.
- **Demo shop picker** on phone 2 keeps two signed-in sessions (Manjunatha, New Hira), tagged "Demo".

## 10. Journeys: requests and events

Notation: `→` REST call, `⇒` event (channels in brackets). All writes in §3's route lock.

### a. Sale in Auto mode (MUST)

```mermaid
sequenceDiagram
  participant C as Customer
  participant S as Shop app (S24)
  participant API
  participant SV as Sarvam
  participant DB as Postgres
  participant D as Dashboard
  S->>API: WS /v1/ws/speech/{shop_id} (consent checked)
  C->>S: "bhaiya teen parle g ek surf dena"
  S->>API: PCM frames (after VAD)
  API->>SV: stream with catalogue keyterms
  SV-->>API: partial / final transcript
  API-->>S: transcript.partial, transcript.final, items.parsed (chips)
  API->>DB: counter_line rows (matched words only)
  Note over S: UPI notification ₹50 parsed on the phone (payer dropped)
  S->>API: POST /v1/payments/notification {amount 5000, app, posted_at, hash} + Idempotency-Key
  API->>API: unconsumed lines of the last 120 s → checksum.reconcile_pool → match
  API->>DB: sale + lines + payment_event + lot FEFO + event rows
  API-->>S: 201 sale (saved)
  API-->>D: ⇒ sale.saved, stock.changed [route:, shop:sharma]
```
Failures: Sarvam error → socket sends `fallback`, the phone uses on-device text; NIM slow or down → rule parser; payment with nothing heard → `waiting` + Manual prompt (words in the next 90 s still close it, after 30 s as a confirm question; a payment still waiting at the next payment gets an empty flagged bill: ADR-043). Each writes an `agent.step` fallback event. No network → Manual + outbox (journey i). As built in prompt 14: ADR-016.

### b. Sale in Manual mode (MUST)
| Step | Call | Event |
|---|---|---|
| Helper taps Maggi ×2, Lay's ×1; phone totals ₹38 | — | — |
| UPI ₹38 parsed | `POST /v1/sales {mode: manual, parser: tiles, paid 3800}` | `sale.saved`, `stock.changed` [route:, shop:] |
| Mismatch | server returns `status: flagged` | `sale.saved` with flagged status; owner edits → `PATCH /v1/sales/{id}` → `sale.updated` |

### c. Ambiguous bill, one tap (MUST)

```mermaid
sequenceDiagram
  participant S as Shop app
  participant API
  participant D as Dashboard
  S->>API: POST /v1/sales {lines: [surf ×1 {surf_10, surf_20}], [goodday ×1 {goodday_10, goodday_20}], paid 3000}
  API->>API: reconcile → ask (two fits), question on line 0 (Surf)
  API-->>S: 201 sale {status: needs_answer, question: "Surf ₹10 ya ₹20?"}
  Note over S: Two large buttons. Never saved on a guess.
  S->>API: POST /v1/sales/{id}/answer {line: 0, item_id: surf_20} + Idempotency-Key
  API->>API: apply_answer + reconcile → match (Surf ₹20 + Good Day ₹10)
  API-->>S: 200 sale (saved)
  API-->>D: ⇒ sale.saved, stock.changed [route:, shop:sharma]
```
A sale in `needs_answer` does not touch the twin.

### d. Cash sale (MUST)
| Step | Call | Event |
|---|---|---|
| Parsed Tata Salt 1 kg; no UPI within the window; owner taps **Cash ₹28** and confirms | `POST /v1/sales {payment_source: cash, paid: null, owner_confirmed: true}` | `sale.saved` (status `cash_confirmed`), `stock.changed` |
| Owner later fixes a line | `PATCH /v1/sales/{id}` | `sale.updated`, `stock.changed` |

### e. Agent cycle: detect, refuse, plan, ask, partial, decline, re-plan, commit (MUST)

```mermaid
sequenceDiagram
  participant D as Dashboard
  participant API
  participant W as Agent worker
  participant SH as Sri Sai (S24)
  participant B as Manjunatha (phone 2)
  participant SR as New Hira (phone 2, Demo picker)
  participant V as Delivery app
  D->>API: POST /v1/routes/{id}/agent-cycles
  API-->>D: 202 cycle (pending) ⇒ agent.cycle_started [route:]
  W->>W: claim job, detect (5 lots, ₹5,018), refuse bread (brand claim)
  W-->>D: ⇒ agent.step (detect, refuse), document.drafted (CLM) [route:]
  W->>W: plan round 1 (CP-SAT, outside the lock), re-check lot versions, write
  W-->>SH: ⇒ request.created give 9 Horlicks [shop:sharma]
  W-->>B: ⇒ request.created take 7 Horlicks, quotes only Manjunatha's rate [shop:bansal]
  W-->>SR: ⇒ request.created take 2 Horlicks [shop:school]
  SH->>API: POST /v1/requests/{give}/answer {accepted_qty: 9}
  B->>API: POST /v1/requests/{take}/answer {accepted_qty: 3}
  SR->>API: POST /v1/requests/{take}/answer {accepted_qty: 2}
  API->>API: lot L1 resolved: 3 to Manjunatha, 2 to New Hira → moves approved, 5 reserved, drafts
  API-->>D: ⇒ request.answered, move.committed, document.drafted (CN, INV ×2), route.updated v1
  API->>W: re-plan job (Manjunatha was partial)
  W->>W: round 2: 4 left, New Hira can sell 4 more, Sri Sai already agreed → memory, not asked
  W-->>D: ⇒ agent.step (replan, memory)
  W-->>SR: ⇒ request.created take 4 Horlicks [shop:school]
  SR->>API: POST /v1/requests/{take2}/answer {accepted_qty: 4}
  API-->>D: ⇒ move.committed, document.drafted, route.updated v2
  API-->>V: ⇒ route.updated v2 [delivery:] (Sri Sai pick-up 9, New Hira drop 6)
```
Same shape for Bournvita (Mahaveer declines → `decline` remembered → round 2 asks Raghavendra) and Dettol. A holder's decline cancels that lot's `take` requests (`request.updated`, reason `holder_declined`).

### f. Clearance shop to shop (SHOULD for its UI)
| Step | Call | Event |
|---|---|---|
| Agent offers Sri Sai's 13 × Good Day ₹20 (past the return window) at ₹10 each | worker | `request.created` (give, mode clearance) [shop:sharma]; `take` at the clearance price to Manjunatha and Mahaveer [their shops] |
| All approve | `POST /v1/requests/{id}/answer` ×3 | `move.committed`, `document.drafted` (clearance bill), `route.updated` |

### g. Delivery day with a live re-plan (MUST)

```mermaid
sequenceDiagram
  participant V as Delivery app
  participant API
  participant SH as Sri Sai (S24)
  participant D as Dashboard
  V->>API: WS /v1/ws/route/{id} (delivery: projection), GET /v1/routes/{id}/plan/today (as_of_seq)
  Note over V: New Hira approves 4 more (journey e) while the van is out
  API-->>V: ⇒ route.updated v2, changed_stop_ids [Sri Sai, New Hira]
  Note over V: List re-orders in place, changed stops highlighted
  V->>API: POST /v1/stops/{sharma}/deliveries {move, kind: pick_up, counted 9, plan v2}
  API-->>SH: ⇒ delivery.updated (submitted) [shop:sharma] "Driver counted 9 Horlicks. Confirm?"
  SH->>API: POST /v1/deliveries/{id}/confirm
  API->>API: move picked_up, L1 qty −9, reserved −9
  API-->>D: ⇒ stop.confirmed, move.updated, stock.changed [route:]
  API-->>V: ⇒ stop.confirmed [delivery:]
```
Count differs → `discrepancy`, flagged on the dashboard. Owner not there → stop `retry`, stock stays in transit. Driver offline → outbox; on reconnect the snapshot shows the latest plan.

### h. Onboarding through a JanAI Café helper (MUST, minimal)
| Step | Call | Event |
|---|---|---|
| Helper signs in (Simulated OTP), picks the assigned shop | `POST /v1/auth/otp/verify` | — |
| Owner grants mic, notification access, data use | `POST /v1/shops/{id}/consents` ×3 (`assisted_by` = helper) | audit rows only |
| **Load catalogue** (Simulated Tally file) | `POST /v1/shops/{id}/imports/tally` | `stock.changed` [route:, shop:] |
| First sale | journey a or b | `sale.saved`; shop `onboarded_at` set |
| Weekly **stock check** | `POST /v1/stock-counts {lot, counted, observed_at}` | `stock.changed` (applied) or flagged on the dashboard |

### i. Network drop and recovery (MUST)

```mermaid
sequenceDiagram
  participant S as Shop app
  participant R as Room outbox
  participant API
  participant D as Dashboard
  Note over S: Airplane mode on: "Offline" banner, Auto disabled
  S->>R: Manual sale, Cash ₹28 → "Waiting to send" (key K1)
  Note over S: Airplane mode off: socket reconnects with last_seq, missed events replayed
  R->>API: POST /v1/sales + Idempotency-Key K1
  API-->>R: 201 → "Sent"
  API-->>D: ⇒ sale.saved, stock.changed [route:]
  R->>API: retry of K1 (lost response)
  API-->>R: 201 stored response, no second sale
```

### j. Reorder within the budget (SHOULD, `deferred`)
| Step | Call | Event |
|---|---|---|
| Suggestion for Thursday (Manjunatha: ₹6,240 of ₹8,000 spent) | `GET /v1/shops/{id}/reorder-suggestions` | — |
| Owner trims a line and sends | `POST /v1/reorder-suggestions/{id}/send` | `request.created`-style item on `route:` for the distributor; nothing invoiced before the owner's yes |

## 11. Where the existing code goes

Prompt 03 moves files; prompts 12 and 15 make the changes.

| From | To | What changes |
|---|---|---|
| `stockbridge/twin.py` | `backend/twin/` | Pure functions over a `TwinState` loaded per route. Integer `today` → real dates. `reserved_qty` respected (capacity = `qty − reserved_qty`). The rate update `old + qty/w` (never decays) → a true rolling window from `sale_line`. `move_units()` is split into reserve / pick up / drop. `events` list → `event` table |
| `stockbridge/planner.py` | `backend/planner/` | Core kept (CP-SAT with greedy fallback, 2 s limit). Inputs from `TwinState`; solver and ms recorded on `proposal` |
| `stockbridge/agent.py` | `backend/agent/` | In-memory `requests`, `declined`, `caps`, `locked_lots`, `committed` → `request`, `answer`, `move` rows; memory derived from answers. Commit per lot after all its answers (not answer order); partial givers re-plan; receivers cut short get a new request. `_done` attribute → `move.status`. `move_units()` at approval → reservation. English f-strings → message keys + params in en/hi. `route()` → `route_plan` + `stop` rows with versions. Document numbers from `distributor.doc_seq`. `BASE_DATE` removed |
| `stockbridge/checksum.py` | `backend/capture/checksum.py` | Unchanged pure logic; catalogue per distributor from the DB |
| `stockbridge/capture.py` | `backend/capture/` | Unchanged rule and LLM parsers; aliases and local names from `catalogue_item` |
| `stockbridge/llm.py` | `backend/speech/llm.py` | Model name only from env; timeouts and fallback unchanged. Sarvam client added in prompt 14 |
| `catalogue.py`, `demo_data.py` | `backend/app/seed/` | Seed script; expiry dates relative to the reset day; `POST /v1/demo/reset` |
| `server.py`, `ui/` | removed after prompt 12 | Replaced by the FastAPI app and the three clients |
| `evals/`, `tests/` | `backend/evals/`, `backend/tests/` | Keep running against the pure core; new privacy, idempotency and concurrency tests |

## 12. Hosting and cost per shop

### Hosting
| Piece | Where | Why |
|---|---|---|
| API (REST, WS, speech proxy, worker) | Azure App Service B1 Linux, **Central India**, Always On, WebSockets on, one instance | Paid from Azure for Students credit; long-lived sockets need Always On |
| Postgres | Supabase free tier, **Mumbai**; pooler URL | Same region as the API. Free projects pause after a week idle, so a scheduled ping runs |
| Web | Vercel Hobby | Next.js native; preview per PR |
| Speech | Sarvam API | |
| LLM | NVIDIA NIM hosted API (free developer access in the prototype) | |

### Cost per shop per month (all inputs **indicative**; prompts 14 and 17 measure the real numbers)

`cost per shop = fixed infra ÷ active shops + speech hours × Sarvam price per hour + LLM tokens × price per token`

| Input | Value used | Source |
|---|---|---|
| API host (B1 Linux) | about ₹1,100 a month | Indicative; check the Azure price calculator in prompt 33 |
| Supabase, Vercel | ₹0 on free tiers | Prototype only |
| Spoken bills per shop per day | 40 | Assumption (synthetic) |
| Speech streamed per bill | 8 s, with on-device VAD | Assumption |
| Sarvam STT price | about ₹30 per audio hour | Indicative; confirm on Sarvam's pricing page in prompt 14 |
| LLM parse | about 600 tokens per bill | Measured roughly from the prompt size in `capture.py`; price per token to be confirmed |

Worked example: 40 × 8 s × 30 days = 2.7 audio hours a month ≈ **₹80 per shop** for speech. Infra spread over 1,000 shops ≈ ₹1. LLM volume ≈ 0.7 M tokens per shop per month; its rupee cost is measured in prompt 17.

**What this tells us:** speech is the cost. Streaming the counter all day (12 h × 30 days = 360 h) would cost about ₹10,800 a shop, so VAD gating is required, and the on-device `SpeechRecognizer` path (free; SHOULD in the PRD) is the main lever against a ₹150 price. These numbers go in the deck only with the "indicative" label until measured.

## 13. Scalability: what changes at 1,000 routes

At 25–40 shops a route, 1,000 routes is about 30,000 shops.

**Stays the same**
- The route is the unit of locking, planning, events, channels and snapshots. Routes never wait on each other.
- CP-SAT problem size per route (≤ 40 shops, a few dozen at-risk lots) does not grow with the number of routes.
- The REST contract and event types.

**Changes**
| Concern | Prototype | At 1,000 routes |
|---|---|---|
| API instances | 1 | N behind a load balancer |
| Route lock | `asyncio.Lock` | `pg_advisory_xact_lock(route_id)` inside the write transaction |
| Fan-out | In-process broker (`LocalBroker`) | Postgres `LISTEN/NOTIFY` per instance, then Azure Web PubSub when sockets outgrow the instances |
| Agent work | Polling loop in the API | Separate worker pool, same `agent_cycle` job rows (`FOR UPDATE SKIP LOCKED`), one route per job |
| Missed events | Replay from `event` by `seq` on reconnect (up to 500), else snapshot | Same; partition `event` by month |
| `event` table | Kept 30 days | Partitioned by month, pruned |
| Database | Supabase free | Supabase Pro or Azure Postgres Flexible; read replica for dashboards |
| Phones in the background | WebSocket while open | FCM push for offers and route changes |
| Onboarding | Team by hand | JanAI Café helpers, paid per active shop (PRD E5) |
| Cost line | Infra | Speech, so on-device STT first |

## 14. Failure modes on stage

| Failure | What the audience sees | Built where |
|---|---|---|
| Real UPI notification late | Presenter taps **Simulated payment** (tagged) | Shop app demo drawer |
| Sarvam slow or down | "Switch to Manual" banner | Shop app |
| NIM slow or down | Nothing: rule parser takes over; trace says so | `capture.parse` |
| CP-SAT unavailable | Greedy plan; trace says so | `planner.plan` |
| Socket drops | Reconnect with `last_seq`; missed events replayed (or `resync` + snapshot) | All clients |
| API restarts mid-cycle | Worker reclaims the cycle after its lease | `agent_cycle` |
| Messy state between rehearsals | `POST /v1/demo/reset` ⇒ `demo.reset` clears all clients | Seed |
