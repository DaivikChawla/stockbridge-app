# DECISIONS: architecture decision records

Each entry: context, decision, consequences, status. A change to the stack or the API contract needs a new entry here approved by Daivik (AGENTS.md §4). Newer entries can supersede older ones; old entries are never deleted.

| # | Decision | Status | Date |
|---|---|---|---|
| 001 | Native Kotlin + Jetpack Compose for both Android apps | Accepted | 2026-11-25 |
| 002 | Online-first, with a Room outbox and idempotency keys | Accepted | 2026-11-25 |
| 003 | FastAPI + SQLModel on Postgres (Supabase) | Accepted | 2026-11-25 |
| 004 | One contract, generated from FastAPI | Accepted | 2026-11-26 |
| 005 | Sarvam streaming STT, with on-device speech as the second path | Accepted | 2026-11-26 |
| 006 | NVIDIA NIM for LLM calls, rule parser as fallback | Accepted | 2026-11-25 |
| 007 | Lyzr for owner messaging only | Accepted | 2026-11-26 |
| 008 | MapLibre with free tiles | Accepted | 2026-11-26 |
| 009 | Firebase Cloud Messaging for push | Accepted | 2026-11-26 |
| 010 | One API process, transactional event outbox, per-route lock | Accepted | 2026-11-26 |
| 011 | Speech proxied through the API; audio and transcripts never stored | Accepted | 2026-11-26 |
| 012 | Approval reserves stock; only confirmed counts move it | Accepted | 2026-11-26 |
| 013 | No field interviews; E1/E3 on desk research; team-recorded speech clips | Accepted, partly superseded 16 Dec (team talked to 4 kirana stores) | 2026-11-26 |
| 014 | Async SQLAlchemy; tenant isolation by composite keys and a query guard; RLS only closes Supabase's Data API | Proposed | 2026-11-27 |
| 018 | Owner messages: server templates in en/hi (pa removed by ADR-020), Lyzr → NIM → template for questions, cached Bulbul voice | Proposed | 2026-11-27 |

---

## ADR-001: Native Kotlin + Jetpack Compose
**Context.** The live demo runs on a Galaxy S24 at 120 Hz. The shop app needs a `NotificationListenerService` (UPI alerts), a foreground microphone service and Android `SpeechRecognizer`. The judges score working prototype and polish.
**Decision.** Kotlin, Jetpack Compose, Material 3 Expressive (material3 1.5.x), Hilt, type-safe Navigation Compose, Ktor client + kotlinx.serialization, Coil, DataStore, Room for cache and outbox. Two apps (`app-shop`, `app-delivery`) in one Gradle project with shared `core/*` modules. Min SDK 29.
**Consequences.** Full access to the native services the core features need, and Compose motion that holds 120 Hz. No iOS. Cross-platform frameworks (Flutter, React Native) were rejected: the notification listener and foreground mic service would need native bridges anyway, and the team's design system is Compose-first.

## ADR-002: Online-first, with an outbox
**Context.** Kirana networks are patchy (booklet condition C3), but the agent, the twin and the live demo all need a single shared truth. Offline-first sync (CRDTs, conflict resolution) would cost days we don't have.
**Decision.** The server is the source of truth and every screen is live. Room holds a start-up cache and an outbox for exactly four kinds of write: sales, answers to offers, delivery counts and confirmations, stock counts. Each outbox row carries a device-made `Idempotency-Key`. Offline sales are Manual mode only. Details: ARCHITECTURE §7.
**Consequences.** The airplane-mode beat (F6) works without a sync engine. Auto mode is unavailable offline (it needs Sarvam). An offline answer to an offer that changed meanwhile gets `409 request_closed` and the owner sees "This offer changed". Never cut a feature or animation to support offline use.

## ADR-003: FastAPI + Postgres (Supabase)
**Context.** The agent, planner (OR-Tools) and evals are already Python. We need relational data (lots, moves, documents), transactions and a free hosted database.
**Decision.** FastAPI with SQLModel on Postgres hosted by Supabase (Mumbai region, pooler URL), Alembic migrations for every schema change. API on Azure App Service (Central India) from Azure for Students credit. Web on Vercel.
**Consequences.** One language for agent and API; the pure core is reused unchanged by tests and evals. Supabase's free tier pauses after a week idle, so a scheduled ping is needed. Supabase's own client libraries and row-level security are not used for app access; all access goes through the API so privacy rules live in one place.

## ADR-004: One contract, generated from FastAPI
**Context.** Three clients in two languages will drift from a hand-written API if each reads its own copy.
**Decision.** `backend/openapi.json` is generated from FastAPI and committed. Web types come from `openapi-typescript` into `web/src/lib/api/`; Android models are kotlinx.serialization classes in `core/model`. Generated files are never hand-edited. `backend/openapi.draft.yaml` (this prompt) is **design input only**: prompt 12 implements it in FastAPI, generates `openapi.json`, and deletes the draft. WebSocket message schemas are generated from the same Pydantic models.
**Consequences.** A change to the API is a change to Python models plus a regenerate; CI fails if `openapi.json` is stale. The draft can be wrong in small ways without harm, because it is replaced.

## ADR-005: Sarvam streaming STT, with on-device speech as the second path
**Context.** Counter speech is code-mixed Hindi, Punjabi and English with brand names. Speech is the largest running cost (ARCHITECTURE §12).
**Decision.** MUST: Sarvam Saaras streaming STT with the distributor's catalogue (aliases, local names) as keyterms, then the LLM parse, then the rule parser. On-device voice activity detection gates streaming so only speech is sent. SHOULD: Android `SpeechRecognizer` (free, on-device) as a second path, chosen per shop.
**Consequences.** Best accuracy for code-mixed speech on the demo path. Cost per shop is dominated by streamed audio minutes, so VAD is required, and the on-device path is the main cost lever at scale. Results on team-recorded clips are reported with their label (ADR-013).
**Update 2026-12-16 (Daivik).** The shop app's default is the phone's own recognizer again; Sarvam stays an option in Settings. p51 had made Sarvam the default, but Daivik found it less reliable than the phone's own in testing, and judges install the app fresh. Only an owner's pick in Settings is stored, so a phone where nobody picked starts on the phone's own recognizer.

## ADR-006: NVIDIA NIM for LLM calls
**Context.** The parser needs a capable instruction model for code-mixed text, constrained to catalogue ids. The team has free NIM access; the prototype already uses its OpenAI-compatible API (`stockbridge/llm.py`).
**Decision.** NIM through the OpenAI-compatible endpoint, model chosen by environment variable, 12 s timeout, JSON output validated against catalogue ids. On any failure the rule parser runs silently. The LLM never decides prices, pack sizes or moves: the checksum and the planner do.
**Consequences.** No vendor lock-in beyond an env var. The demo never breaks on a slow free API. Token volume per shop is tracked in prompt 17.

## ADR-007: Lyzr for owner messaging only
**Context.** The organisers offer Lyzr credits. The booklet rewards acting in external systems, but the agent's decisions must stay deterministic and testable.
**Decision.** If credits arrive, a Lyzr agent writes the wording of owner messages (vernacular, tone) from the request's message key and parameters. It never chooses moves, quantities or prices, and it never sees another shop's data. Without credits, messages come from our own i18n templates and any Lyzr surface is tagged "Simulated".
**Consequences.** A clean place to show the platform without risking the core loop. It is fourth in the PRD cut order.

## ADR-008: MapLibre with free tiles
**Context.** The delivery app and dashboard can show the route on a map (SHOULD). Google Maps needs billing; Mapbox has usage limits and a proprietary SDK licence.
**Decision.** MapLibre Android and MapLibre GL JS with a free tile source (OpenFreeMap or a MapTiler free key), attribution shown.
**Consequences.** No billing account. Tile style and attribution must follow the provider's terms. The ordered stop list, not the map, remains the delivery app's main screen.

## ADR-009: Firebase Cloud Messaging for push
**Context.** WebSockets only reach an app that is open. An owner should hear about a new offer, and a driver about a route change, with the app closed.
**Decision.** FCM (SHOULD). Push carries only an id and a short localised title; the app fetches details over the authenticated API. WebSocket stays the path for live updates while open.
**Consequences.** No personal or sales data in push payloads. The demo works without FCM because all three phones keep their apps open.

## ADR-010: One API process, transactional event outbox, per-route lock
**Context.** Three phones and a dashboard must see the same state within a second, with concurrent answers, re-plans and confirmations. We have 14 days and three builders. Review (`docs/reviews/2026-11-26-p02-plan-decision.md`) showed Supabase's transaction pooler doesn't keep session advisory locks.
**Decision.** One FastAPI process hosts REST, the WebSocket hub, the speech proxy and the agent worker loop. Every write takes a per-route `asyncio.Lock`, then one short transaction that locks the route row, writes domain rows and `event` rows, and bumps `route.event_seq`. After commit the hub sends the events, projected per audience. The agent cycle row is the durable job. CP-SAT and LLM calls run outside transactions. Clients reconcile by snapshot + `as_of_seq`. Details: ARCHITECTURE §3–5.
**Consequences.** No Redis, broker or worker container. One instance is a single point of failure, accepted for the prototype. The scale path (advisory xact locks, LISTEN/NOTIFY or Azure Web PubSub, worker pool, event replay) is written in ARCHITECTURE §13 and needs no API change.

## ADR-011: Speech proxied through the API; audio and transcripts never stored
**Context.** Consent rules: audio is processed and deleted, never stored; minimal data. A Sarvam key on a phone could be extracted.
**Decision.** The shop app streams PCM frames to `/v1/speech/stream`; the API relays them to Sarvam from memory and returns partial and final transcripts and parsed items. No audio is written to disk, the database or logs. Raw transcripts are not stored; only the matched words per sale line (60 chars max). The endpoint refuses to start without a live microphone consent.
**Consequences.** One extra network hop (same region, small). The server holds the only Sarvam key. Evals use team-recorded clips stored separately with the team's consent, not counter audio.

## ADR-012: Approval reserves stock; only confirmed counts move it
**Context.** The prototype moves units in the twin as soon as both owners approve (`stockbridge/agent.py`, `_commit_ready`). Both reviewers flagged that a missed pick-up or a short count would leave the twin wrong.
**Decision.** A move goes `proposed → approved → picked_up → delivered` (or `discrepancy` / `cancelled`). Approval reserves units on the source lot; a pick-up confirmed by the holder removes them; a drop confirmed by the receiver adds them. The driver's count alone changes nothing. Documents are drafted at approval and revised to the delivered quantity.
**Consequences.** The dashboard shows reserved and in-transit stock honestly. The delivery beat needs the owner's tap on the shop app, which the demo script already has.

## ADR-013: No field interviews; desk research for E1/E3; team-recorded speech clips
**Context.** The team has no time to visit shops in the prototype window (decision of 26 Nov; `PROGRESS.md`, prompt 05 rewritten). The PRD planned 10 kirana and 2 distributor interviews for problem relevance (E1) and business model (E3), and counter clips for the speech eval.
**Decision.** No field interviews. E1 and E3 rest on desk research (`docs/research/MARKET.md`) and are expected to score lower; we say so rather than overstate. The speech eval uses 30 clips recorded by the three of us from a script (prompt 05: `docs/field/clip_script.md`, `clips_truth.csv`), labelled "team-recorded, not real shop counters" everywhere they appear.
**Consequences.** PRD §7 keeps the interview questions as open gaps and deck assumptions. Pricing stays an ESTIMATE. The eval page and `EvalResult.label` carry the `team_recorded_clips` label. If a field visit becomes possible later, a new ADR supersedes this one.
**Update (16 Dec).** The team talked to the owners of 4 kirana stores while building (Daivik). Form field 7 now says so; the speech-clip part of this decision stands.

## ADR-014: Async SQLAlchemy; tenant isolation by composite keys and a query guard; RLS only closes Supabase's Data API
**Context.** Prompt 12 builds the database layer. ADR-010 needs `async` handlers (a per-route `asyncio.Lock`, then sockets). Supabase serves the `public` schema over its Data API to anyone with the anon key. The plan review (`docs/reviews/2026-11-27-p12-plan-decision.md`) asked how a forgotten tenant filter is contained when the API connects as the table owner, which bypasses RLS.
**Decision.**
- SQLModel on async SQLAlchemy 2 with psycopg 3, through Supabase's **session pooler** (IPv4; supports prepared statements and Alembic).
- Tenant isolation in three layers: composite foreign keys that include `distributor_id` (the schema rejects cross-tenant rows); a session-level guard that adds `distributor_id = :caller` to every ORM query in a signed-in request (`app/db.py`); explicit filters and scope checks in every endpoint, with 404 outside the scope.
- RLS is turned on for every table with no policies, and `anon`/`authenticated` lose their privileges. That shuts the Data API; it is not the tenant boundary.
- One phone number is one user across all distributors.
**Consequences.** No per-request `SET` of a tenant variable, so it works through any pooler. A raw SQL string bypasses the guard, so raw SQL is kept to migrations, the seed and health checks. Scale seam: a least-privilege app role plus RLS policies on `current_setting('app.distributor_id')` set per transaction, when there is more than one API instance or third-party SQL access.


## ADR-015: Real-time streams: one path per screen, prompt 13's event names, replay from the event table
**Context.** Prompt 13 asks for `/ws/route/{id}` and `/ws/shop/{id}`, its own event names, resume from the last event id and a 48 h idempotency window. ARCHITECTURE §5 (prompt 02) had one `/v1/ws` with `subscribe`, 12 different names, snapshot-only reconcile and 7 days. Later prompts (14, 15, 25–29) use the prompt's names and paths. Plan review: `docs/reviews/2026-11-27-p13-plan-decision.md`.
**Decision.**
- **Paths** `/v1/ws/route/{route_id}` (office → `route:` projection; assigned driver → `delivery:`) and `/v1/ws/shop/{shop_id}` (owner, counter helpers). The architecture's security stays: first-message auth (no token in the URL), scope from `user_scope`, per-audience projection. SSE fallback on the same code (`/v1/routes/{id}/events/stream`).
- **Event names** from the prompt, plus the states its list misses: `sale.updated`, `request.updated` (cancelled, expired, superseded), `move.updated`, `delivery.updated` (driver's count), and `consent.changed`, `demo.reset`. p12's `twin.changed` becomes `stock.changed`. One registry; an unknown type can't be written, and a type without a projection rule is sent to nobody.
- **Resume**: the client sends `last_seq`; the server subscribes, reads the head, replays the stream's events from `event`, then goes live, so nothing is missed or doubled. `resync` (refetch REST state) when the gap is ahead of the server, purged, or over 500 events.
- **Idempotency** on every write endpoint, keys kept **7 days** (covers the prompt's 48 h; a phone may sit offline over a weekend). Events kept 30 days.
- **Push** through FCM (Firebase Admin SDK) for `request.created`, `route.updated`, `sale.needs_answer`: data-only, ids and a deep link, recipients read at send time. `device_token` table (migration 0002, additive) replaces the unused `app_user.fcm_token`.
- **Broker** in-process behind a `Broker` interface (ADR-010 still holds).
**Consequences.** ARCHITECTURE §5 and DATA_MODEL are rewritten to match. The Android and web clients follow §5.4. Push is off until a Firebase project exists (`FCM_CREDENTIALS_FILE`); the apps and the demo do not depend on it (ADR-009). More than one API process needs a shared broker (LISTEN/NOTIFY or Redis); replay already reads Postgres.

## ADR-016: Counter capture: the server matches payments to heard lines; Sarvam's realtime endpoint
**Status.** Proposed (prompt 14), needs Daivik.
**Context.** ARCHITECTURE §10 a had the phone wait for the transcript and post the whole sale. Prompt 14 asks for an open counter session on the server that a payment event closes, and the plan review (`docs/reviews/2026-11-27-p14-plan-decision.md`) asked what breaks with two customers and a TV. Sarvam documents two streaming sockets; only the realtime one gives partials and keyterms on `saaras:v4`.
**Decision.**
- **Heard lines are the unit.** Each final transcript is parsed at once (LLM with constrained JSON over the shop's catalogue, rule parser behind it) into `counter_line` rows: qty, candidate packs, matched words, server time. `counter_session` only groups them (one open per shop, split after 90 s of quiet). Migration 0003, additive.
- **A payment takes lines.** `POST /v1/payments/notification`: the unconsumed lines of the last 120 s (newest 10) go through `checksum.reconcile_pool`. Whole set fits → saved; two packs fit → `needs_answer` (one question); fits only with lines left out → `needs_answer` with a yes/no confirm, never saved on its own; nothing fits → flagged, lines kept for the next payment. A payment with nothing heard waits 30 s for late words. Both clocks are the server's. Everything runs under the route lock, so two payments never share a line.
- **Paths.** `WS /v1/ws/speech/{shop_id}` (first-message auth like ADR-015; PCM in, transcripts and parsed items out), `POST /v1/counter/{shop_id}/heard` (on-device text), `GET /v1/counter/{shop_id}`, `POST /v1/counter/{shop_id}/close` (cash), `POST /v1/sales` (Manual mode), `POST /v1/sales/{id}/answer`.
- **Sarvam** `wss://api.sarvam.ai/speech-to-text-realtime/ws`, `saaras:v4`, `codemix`, VAD endpointing, ≤ 50 keyterms from the shop's best sellers (cached per shop per day). Audio is forwarded in memory and dropped.
- **LLM default** set in `app/config.py` by measured latency (prompt 14 PR); 2 s timeout, then rules.
- **Fallbacks** write `agent.step` events (`step: fallback`, stage, from, to, reason) on the route stream.
**Consequences.** The phone no longer computes the bill in Auto mode; Manual mode offline still posts `POST /v1/sales` from the outbox (§6). Raw notification text reaches the server only in demo mode. Real counter noise is untested until the team clips exist (prompt 17).
## ADR-017: Agent v2: the cycle on rows, shop memory, recovery and drafts
**Status.** Proposed (prompt 15), needs Daivik.
**Context.** Prompt 15 asks the agent to meet CRITERIA A1–A7 on the database: persistent cycles that survive a restart, memory per shop, recovery, approvals and documents. ARCHITECTURE §4 already maps the prototype's `RouteAgent` to rows. The plan review is `docs/reviews/2026-11-27-p15-plan-decision.md`.
**Decision.**
- **Rows are the job.** `agent_cycle` + `proposal` + `move` + `request` + `answer`. A worker loop in the API process (`app/agent/worker.py`) claims cycles with a 60 s lease (`FOR UPDATE SKIP LOCKED`). One step is one transaction under the route lock; a crash rolls back and the lease runs out, so the next worker repeats the step. The CP-SAT solve runs outside the lock; the write re-solves under the lock if `route.event_seq` moved.
- **Memory is a table** (`shop_memory`, migration 0004): `decline` and `cap` for 14 days, `answer_time` (median minutes), `channel` (`whatsapp` once a shop answers after the fallback). In-cycle rules stay derived from answers (DATA_MODEL). The shop's owner or the admin can forget a row.
- **Recovery:** reminders after 4 h (or twice the shop's usual answer time), a WhatsApp fallback after 8 h (**Simulated**), expiry at the start of the van day (treated as a no, then re-plan), a re-ask for the smaller number when a receiver is cut short, at most 4 rounds, and `POST /v1/stops/{id}/fail` (moves go to the next visit day, or are cancelled if they would expire first).
- **Approval in code:** a move is approved only after both owners' yes; the reservation and the budget are conditional updates (a race → `offer_changed`, re-plan). Documents are drafts; only an accountant approves the (simulated) Tally export. `audit_event` records answers, approvals, exports, reorder sends, failed stops, forgotten memory and simulated messages.
- **No model in money decisions.** Detection, refusal and planning are rules and CP-SAT; the LLM stays in counter capture (prompt 14). Owner messages are a message key plus the asked shop's own numbers.
- **PDF drafts with `fpdf2`** (pure Python, no system libraries; a library, not a stack change). GST fields come from one indicative table (`backend/docs_gen/gst.py`) that the CA must check.
**Consequences.** One API process is assumed (the asyncio lock; the row lock also guards). `spent_this_week` has no weekly reset yet. Pick-up and drop confirmation stay with prompts 25 and 26.

## ADR-018: Owner messages: server templates, Lyzr → NIM → template, cached Bulbul voice
**Status.** Proposed (needs Daivik). Prompt 16.
**Context.** The agent's requests reach owners as a message key plus the asked shop's own numbers (ADR-017). Prompt 16 adds the text in three languages, a spoken version, a WhatsApp fallback and an agent that answers owners' questions, using Lyzr when credits arrive (ADR-007). There is no Lyzr key and no brand voice guide yet, and Sarvam credits are limited.
**Decision.**
- **Templates on the server** (`backend/messaging/templates.json`) are the source of truth for every text the agent *sends or speaks* (the request, reminders, closed offers, answers, bill outcomes, the WhatsApp text). Each key lists its params; filling is one regex pass over `{name}` with cleaned values. Apps keep their own string resources for UI chrome and may show the server text (`GET /v1/requests/{id}/message`). Hindi and Punjabi are marked "needs native review", all wording "needs brand review".
- **Privacy rule in the template:** a receiver's keys list no field about the giving shop; a test renders them with poisoned params.
- **Questions** (`POST /v1/requests/{id}/ask`): Lyzr if `LYZR_API_KEY` and `LYZR_AGENT_ID` are set, else the NIM model with the same prompt, else a template answer. Grounding is that one request's allow-listed params and a fixed policy. Each model answer is checked (no number outside the grounding, no other shop's name, length); a failed check passes to the next. The trace and audit log record who answered and why the others were skipped, never the question text. Earlier *questions* may be sent as context; earlier answers are not, so they can't be forged.
- **Voice:** Sarvam Bulbul (`bulbul:v3`), cached on disk per (model, speaker, locale, text), one call per message even under concurrent taps; 503 `tts_unavailable` when off.
- **WhatsApp:** a `MessageSender` seam with a simulated sender (logs key, locale and length; the audit row keeps the text). The real WhatsApp Business Platform sender must send after commit.
**Consequences.** The live Lyzr path is untested until a key exists (mocked tests only). The TTS cache is per process disk; with more than one instance, move it to object storage. No migration.


## ADR-019: A read-only route twin endpoint for the dashboard
**Status.** Proposed (needs Daivik). Prompt 27.
**Context.** The dashboard's twin page needs each shop's selling rate, days of cover and what is at risk. The distributor may see "totals and rates, all shops" but **no bill lines** (ARCHITECTURE §8.1), so it cannot read `/v1/sales`, and no endpoint exposed the twin the agent plans with. Computing it in the browser would also duplicate `twin.py` and drift from the agent.
**Decision.** Add `GET /v1/routes/{route_id}/twin` (office only), built from `twin.store.load_twin`: shops (with their data-use consent state), lots by batch and expiry with `unsold_before_expiry` and the at-risk mode, cells (stock, rate per day, days of cover, `running_out` at 3 days of cover or less when at least one sale is expected before the next van), 14 days of item totals per shop per IST day for the sparkline, and the total value at risk. The **accountant** gets stock and expiry only (no rates, totals or risk), matching the realtime projection. A shop or driver gets 404. Additive: no existing shape changes; clients regenerated.
**Consequences.** One more read per twin refresh (the dashboard refetches it on `sale.saved`, `stock.changed`, `twin.updated`, move and route events). Rates use the policy window ending at the route's day, so a sale saved today moves stock and today's bar at once and the rate from the next day, as the agent does.

## ADR-020: English-first product; Punjabi removed; Hindi and Kannada optional
**Status.** Decided by Daivik on 4 Dec (supersedes the 3 Dec proposal). Code and AGENTS.md changes follow in their own PR.

**Context.**
- The apps were built Hindi-first, with Punjabi as the third language (AGENTS.md §5, PRD §5, CRITERIA C1), for a Patiala pilot story.
- The finale is in Bengaluru (27 Dec), and the judges are most likely local.

**Decision (Daivik, 4 Dec).**
1. **English is the main language** of all three surfaces, and the design is done in English.
2. **Punjabi is removed completely:** `values-pa`, `pa.json`, Gurmukhi fonts, and Punjabi in speech and evals.
3. **Hindi may be added** as a language switch.
4. **Kannada only if there is time,** after Hindi.
5. Latin digits and Indian money grouping stay.

**Consequences.**
- AGENTS.md §5 ("every string in English, Hindi and Punjabi") must change to match. That change needs its own PR with Daivik's approval.
- **Docs to update:** PRD personas and scope, CRITERIA C1, DEMO_SCRIPT, and the design/v2 brief files.
- **Fonts:** the design v2 winner needs good Latin first. Devanagari matters only if Hindi ships.
- **Patiala story versus a Bengaluru audience:** still open. Either keep Patiala, or move the demo route to Bengaluru.
- **Hindi or Kannada strings** need a native speaker's check before the demo.

**Done in c1 (5 Dec).** Punjabi is out of the backend (locale enum, templates, speech, parser words, seed; migration
0005 moves old `pa` rows), the web (`pa.json`, the picker, Anek Gurmukhi, `:lang(pa)`), Android (`values-pa`,
`IndicLanguages`) and the docs. The clip script's 8 Punjabi lines became English with the same items and totals.
Left on purpose:
- the Gurmukhi words in the UPI notification filter, because other apps' notifications follow the phone's language;
- the Gurmukhi digits in the answer number check (a safety net);
- the synthetic eval generator's "veerji"/"te", which go at the next eval run with the NIM key. (Gone in c2: they became
  "boss"/"and", and the evals were re-run with the key.)

## ADR-021: Design v2 "paper world" and the st-bridge logo replace the p06/p07 look
**Status.** Decided by Daivik on 5 Dec ("the design and logo are final … should be followed from now onwards"). On the same day he also chose a Bengaluru demo and a white delivery icon tile (below).

**Context.**
- The p06/p07 look (also called "Bahi": ink blue `#1F3A75` on cream, Noto Sans, a red arch logo, pill buttons) is now **"Bahi v1"**. The team found it generic.
- Design v2 explored 19 directions with blind panels (`docs/reviews/2026-12-05-design-look-decision.md`). Daivik chose one final design and a new logo.

**Decision.**
1. **The look to build is design v2**, the "paper world" of the kirana trade:
   - **Spec:** `design/v2/final/FINAL_DIRECTION.md`.
   - **Live design** (with animations): `design/v2/final/canvas-export.html`.
   - **Stills:** `design/v2/final/boards/`.
   - It covers ledger rules, chits, rubber stamps, strike-and-rewrite, the four fates, and the carton unfold as the dashboard's hero.
2. **Type:**
   - Anek Latin (and Anek Devanagari) for everything printed, at widths 125, 100 and 75;
   - Kalam 700 in munim red for the agent's voice only.
   - No serif, no monospace and no pills.
3. **Palette:**
   - grounds: paper `#F7F3EA`, white, kraft (cartons only);
   - inks: ink `#1E2230`, ink-soft `#545A6E`, rule `#C9D3E3`;
   - accents: munim red `#D2401E`, stamp green `#1E7A4C`, haldi `#D99A1E`, carbon `#3B3F8F`;
   - dark theme: the "carbon sheet".
4. **Logo:** the **st-bridge** wordmark (one pen stroke from the s over into the t). The app icon is "st" in ink on a haldi tile.
   - Files: `design/brand/logo/`, `design/brand/app-icons/`, `design/brand/web/favicon.svg`.
   - The arch logo inside the design export is superseded.
5. **Tokens:** `design/tokens.json` v2.0.0 encodes the design, and `scripts/gen-tokens.mjs` writes the Compose theme and the web tokens.
   - Error text uses a deeper red, `#B83518`, because munim red is 4.2:1 on paper. Munim red as text is only for the large red hand.
   - Haldi is a fill under ink, never text.
6. **What stays valid from before:** the screen inventory, flows, states and copy in `design/screens/` (prompts 08–10). Rebuild those screens in the v2 look; ignore their colours, type and shapes.

**Consequences.**
- **Android (prompt 18):** bundle the variable Anek Latin and Kalam fonts in `core/designsystem/res/font` (Anek's width axis needs the variable file), and swap `StockbridgeFonts`.
  - Build the launcher icons from `design/brand/app-icons/`: background, foreground and monochrome layers. Convert them to vector drawables with plain path attributes.
- **Shop vs delivery icon (decided 5 Dec):** shop = ink "st" on a haldi tile; delivery = the same "st" drawn in haldi on a white tile.
- **Web:** the dashboard already uses the v2 tokens, the Anek and Kalam fonts and the st-bridge wordmark. Its pages still need the v2 layout and objects (prompts 28–30).
- **Exploration:** the 19 directions, panels, logo rounds and the first render were removed from the tree. They are kept under the git tag `design-v2-exploration`.
- **Still open:**
  - **Demo city (decided 5 Dec): Bengaluru.** The demo seed, AGENTS.md §6 and the docs move from Patiala to Bengaluru shops (Jayanagar to JP Nagar), in their own PR.
    **Done in c2 (5 Dec):** the seed uses the design v2 boards' names (Sri Sai Super Mart at the counter, Manjunatha
    Provisions, New Hira Provisions, Nandi Distributors, Route 4) on a Jayanagar to JP Nagar route, with the depot in
    JP Nagar 6th Phase. Only names, addresses and the depot moved: the internal shop keys, the distributor and route id
    slugs, positions, budgets, lots, products and MRPs are unchanged, so the agent's story and its numbers hold. GST
    place of supply is Karnataka (29). Reasons: `docs/reviews/2026-12-05-c2-plan-decision.md`.
  - The logo ink `#1C2433` was aligned to the token ink `#1E2230`.

## ADR-022: Autopilot: Claude Code runs the remaining prompts and merges its own PRs
**Status.** Decided by Daivik on 5 Dec. He asked for this setup, so that "Claude Code does everything … and only asks me when it genuinely needs me", and he chose "autopilot merges".

**Context.**
- Seven days remain to the 12 Dec demo freeze, with about 15 prompts left.
- Parv's Claude trial ends on 5 Dec.
- Waiting on a human for every plan approval and merge would stall the chain of dependent Android prompts.

**Decision.**
1. **A parent session runs the queue** in `playbook/AUTOPILOT.md` (skill `/autopilot`, under `/loop`). It starts one `prompt-runner` subagent per task (`.claude/agents/prompt-runner.md`). Each runner works in a clean context, on its own branch.
2. **Plan approval** comes from the `second-opinion` review (Codex and Gemini), with the reasoning recorded in `docs/reviews/`.
3. **The parent merges** a PR only when:
   - every CI check has finished green;
   - the gate output and review records are in the PR;
   - a fresh reviewer subagent found no blocking issue.
4. **The autopilot decides** additive API changes and choices inside the fixed stack, and records them as ADRs. Under this rule ADR-019 (additive and already merged) is accepted.
5. **Humans are asked only for** logins and passwords, secrets, device actions, recordings, payments, stack changes and removing features. These go in `playbook/HUMAN_NEEDED.md`, with a notification.

**Consequences.**
- Daivik reviews after the fact: PROGRESS entries, PR summaries and `docs/reviews/`. He can stop the loop at any time and revert any merge.
- Claude usage is the limit. Runners go one at a time, or two when the web and Android tracks both have work.
- The only direct commits to main are the parent's queue-status lines.

## ADR-023: Android foundation choices (prompt 18)
**Status.** Decided by the autopilot on 5 Dec, inside the fixed stack (ADR-022 rule 4). Plan reviews: `docs/reviews/2026-12-05-p18-plan-decision.md`.

**Context.**
- Prompt 18 sets up both Android apps on AGP 9.5.3 with built-in Kotlin, which brings Kotlin Gradle plugin 2.2.10 at runtime.
- The current libraries are built with newer Kotlin metadata. kotlinx.serialization 1.13 and Coil 3.6 use 2.4; Ktor 3.6 and Dagger 2.61 use 2.3. A 2.2 compiler can't read 2.4 metadata.

**Decision.**
1. **Kotlin 2.4.21.** KGP goes on the root `buildscript` classpath, as the AGP 9 release notes describe. The serialization and Compose compiler plugins use the same version. KSP 2.3.15 (KSP2) is declared once, as a plugin.
2. **Token storage.**
   - The session lives in DataStore, encrypted with AES-GCM under a non-exportable key in the Android Keystore (`KeystoreTokenStore`). EncryptedSharedPreferences is deprecated.
   - The session records the server that issued it, and the bearer token is sent only to that server.
3. **Room 2.8.5, not Room 3.** Room 3 (`androidx.room3`) is a new KMP-first artifact line. Room 2.8 is stable, works with KSP, and is enough for the outbox and one cache table.
4. **The outbox is bound to its session.**
   - Each row stores the server URL, the user id and the shop or route it was made under, with a phone-made `Idempotency-Key`.
   - Rows drain only under the matching session, in order per kind.
   - `409 request_closed` is "rejected". `422 idempotency_mismatch` and other 4xx are final. Offline, timeouts, 408, 429, 5xx and `409 idempotency_in_progress` retry.
   - Sending happens in-process at once: on enqueue, when the network returns, and when the stream goes live. WorkManager (with HiltWorkerFactory; the default initializer is removed) is the backstop.
5. **The stream cursor** is keyed by server, user and stream. It moves only after the app has applied an event or a snapshot. A first connect, a `resync` or a `demo.reset` triggers a snapshot through a Hilt set of `SnapshotLoader`s, which the screen prompts fill (inbox in 22, route in 25).
6. **Build types and the debug menu.**
   - `debug` is for development.
   - `demo` is for the stage: R8 like release, signed with the debug key, and it includes the debug menu (server switch, the Simulated demo mode toggle, demo sign-in, event log).
   - `release` has no debug menu and HTTPS only.
7. **Hindi is optional** (ADR-020), so lint's `MissingTranslation` is a warning. A CI grep blocks string literals in Compose `Text(` calls.
8. **Bottom navigation is our own `SbNavigationBar`.** M3's bar always draws a pill indicator, which design v2 bans. Ours uses the shared selection shape morph.
9. **FCM, Coil and MapLibre** are in the version catalog but are wired by the prompts that use them (22, 20 to 23, and 25). FCM needs `google-services.json`.
10. **Java 17** is the bytecode target in every module. Gradle runs on JDK 21.

**Consequences.**
- The KGP override must be revisited when AGP 9.6 lands (its default KGP is 2.4.20).
- Phone 2's two demo shop sessions (ARCHITECTURE section 7) need a token store keyed by shop. Outbox rows and cursors already carry their scope, so prompt 31 can add this without a migration.
- The baseline profile module is a scaffold. Generating the profile needs a device: run `./gradlew :app-shop:generateReleaseBaselineProfile` on the S24.

## ADR-024: Shop onboarding: consent truth, helper setup, and local network on Android 17 (prompt 19)
**Status.** Decided by the autopilot on 5 Dec, inside the fixed stack (ADR-022 rule 4). Plan review: `docs/reviews/2026-12-05-p19-plan-decision.md`; PR review: `docs/reviews/2026-12-05-p19-pr-decision.md`.

**Context.**
- A JanAI Café helper must be able to set a shop up from the shop app (journey h), but only the admin could change a shop's budget or mark it onboarded.
- Consent gates the microphone and payment alerts. A copy on the phone can go stale when the owner withdraws on another phone or on the dashboard.
- The apps target API 37. Android 17 blocks local-network traffic for such apps unless they hold the new `ACCESS_LOCAL_NETWORK` runtime permission, so debug and demo builds could not reach an API on the emulator host or a laptop on the LAN.

**Decision.**
1. **`POST /v1/shops/{id}/setup`** (additive). The owner may set the weekly budget at any time. A JanAI Café helper assigned to the shop may call it **once**, while the shop is not yet onboarded. Both need a live `data_use` consent (409 `consent_required`). The call locks the shop row, marks the shop onboarded and records the assisting helper. Office roles keep `PATCH /shops/{id}`.
2. **Only a JanAI Café helper records assisted consent.** A plain counter helper gets 403. After the hand-off, the owner's first sign-in shows "Check what was agreed", with Turn off for each grant.
3. **Consent on the phone is the server's, held in memory only.** Until the shop's consents are loaded, every kind counts as off. They are refreshed on start, after a hand-off and on `consent.changed` stream events, and cleared on sign-out. Turning one off takes effect on the phone at once. The phone remembers only which kinds the owner declined, so it doesn't ask again.
4. **Android permission after consent.** The microphone permission dialog and the notification-access settings page open only after the owner's grant is saved on the server. A stub `PaymentAlertListener` is declared so Stockbridge appears in that list; it ignores every notification until prompt 20.
5. **`ACCESS_LOCAL_NETWORK` in debug and demo builds only.** It is declared in `src/debug/AndroidManifest.xml`, which the demo build shares. `StockbridgeActivity.LocalNetworkAccess` asks once while the server is plain HTTP. Release builds use the hosted HTTPS API and don't declare it.

**Consequences.**
- The owner sets the budget later from the Reorder screen (prompt 23). When the owner declined data use during the helper's visit, the shop stays not onboarded until then.
- The S24 demo build will ask for "nearby devices" access once on first launch when it points at a laptop.

## ADR-025: Documents read "Simulated" from the approval's audit row; what-if is a read-only planner dry run (prompt 29)
**Status.** Decided by the autopilot on 6 Dec, inside the fixed stack (ADR-022 rule 4). Plan review: `docs/reviews/2026-12-05-p29-plan-decision.md`; PR review: `docs/reviews/2026-12-06-p29-pr-decision.md`.

**Context.**
- Issue #60: a credit note, invoice or clearance bill drafted after the dashboard's demo panel answered for an owner looked like one the owners approved.
- Prompt 29 asks for a what-if (demand, a late van, a closed shop) comparing what expires without and with the agent.

**Decision.**
1. **No new column.** Since p28, `approve_move` writes the `move.approved` audit row with `"simulated": true` in the same transaction as the drafts. Audit rows are never updated, and the demo reset deletes them together with the documents. `simulated_moves()` reads that row. `DocumentOut.simulated`, the `document.drafted` event (projected to the accountant too), the PDF's disclaimer box and the Tally CSV's `simulated_approval` column all come from it. The flag is now computed before drafting, so the first event already carries it.
2. **`GET /v1/documents/{id}/tally`** (additive, office only, after the accountant's approval). It returns a CSV in `docs/TALLY_EXPORT.md`'s columns. Every row says "Simulated Tally export".
3. **`POST /v1/routes/{id}/what-if`** (additive, admin only, writes nothing, no Idempotency-Key). It runs the agent's own twin and CP-SAT planner on an in-memory copy, with the shops' remembered noes and caps. "With" is labelled **Indicative: assumes every owner says yes**. A brand claim's stock still counts as expiring.
4. **`GET /v1/evals`** (additive, office only) serves the committed `evals.json` as is. `evals.report --json-only` rebuilds that file from the saved results without re-running anything. It was used once, to add the already-measured LLM p95.

**Consequences.**
- If documents ever need to outlive their audit rows (an archive, a purge), add a `document.simulated` column, backfilled from the same rows, in a migration.
- The what-if is only as good as the twin's forecast: FEFO by selling rate, with moved stock arriving after the lead days. It shows no recovered ₹ for claims.

## ADR-026: The Auto counter on the phone (prompt 20)
**Status.** Decided by the autopilot on 5 Dec, inside the fixed stack (ADR-022 rule 4). Plan review: `docs/reviews/2026-12-05-p20-plan-decision.md`; PR review: `docs/reviews/2026-12-05-p20-pr-decision.md`.

**Context.**
- The server matches heard words and UPI payments by when they reach it (120 s of words before a payment, 30 s after). It stamps both on arrival.
- Only Google Pay's "money received" alert has been captured on a real phone (Galaxy S24, Android 17). PhonePe, Paytm and BHIM have not.
- The counter must keep listening with the screen off, and must stop the moment the owner's consent goes.

**Decision.**
1. **Online, the server matches; offline, the phone pairs.** Online, each final result goes to `/counter/{shop}/heard` and each payment to `/payments/notification`. Offline, a payment and the words heard before it (at most two minutes old, kept in memory only) become one `POST /sales` in the outbox, with the notification hash, so a replay can't join two customers. The outbox accepts the caller's idempotency key, treats 409 `not_waiting` and `payment_used` as already done, retries `route_changed`, and blanks a row's body once it is sent.
2. **Only a verified alert shape closes a bill by itself.** Google Pay's captured shape is verified. A credit from any other app asks the owner "₹X received on PhonePe?" first. An app is verified once its capture is in the fixtures.
3. **The listener reads nothing before consent.** Order: UPI package, signed-in session, live `notification_access` consent on the server (one refresh on a cold start; unknown means drop), then the text. Only app, paise, post time and a SHA-256 digest of app, amount, notification key and time leave the callback. The payer's name is never kept, logged or sent. Debug builds also read `adb shell cmd notification post` as Simulated payments.
4. **A foreground service of type microphone**, started only from the visible Counter screen, never sticky. Pause frees the mic; Stop ends it. It stops at once when the consent, Auto mode, the session or Android's permission goes.
5. **Two engines behind one interface.** The phone's SpeechRecognizer (on-device when the phone has it; the default and free) and Sarvam through our `WS /v1/ws/speech` proxy. If Sarvam isn't ready, the phone's own recognizer takes over and the screen says so.
6. **A plain energy VAD** (adaptive noise floor, pre-roll, hang-over) gates the Sarvam path, instead of Silero or WebRTC VAD: no native dependency, cheap, tested on the JVM. Silero is the follow-up if the S24 counter proves too noisy.
7. **"Wrong one? Reopen" is an undo window, not an endpoint.** A tap on a basket is sent after 4 s (or at once when the screen goes or a new payment comes). The PAID stamp lands only when the server says saved.

**Consequences.**
- PhonePe, Paytm and BHIM need one tap until their alerts are captured on the S24.
- A bill made offline is a Manual-mode bill on the server (the same checksum), and arrives when the network is back.
- Words heard while offline and never paid for are dropped after two minutes.


## ADR-027: The server confirms consent for every alert read and every mic start; no cached grant (task 20b)
**Status.** Decided by the autopilot on 6 Dec (ADR-022), fixing the P0s left in PR #63. Amends ADR-026 point 3. Plan and review: `docs/reviews/2026-12-06-p20b-plan.md`, `-plan-decision.md`, `-pr-decision.md`.

**Context.** Consent before reading notifications and before capturing audio is a judged rule (AGENTS.md section 5). After #63 the phone still trusted a consent read up to 30 s old, and a grant up to 2 minutes old when the server could not be reached, before reading a UPI alert. Pause then Resume could open the mic without asking the server.

**Decision.**
1. **Alerts.** Before any of an alert's text is read, the server is asked now (`ConsentRepository.confirmLive`: that read's own answer for the kind, masked by a withdrawal pending on the phone; a read overtaken by a local change counts as no answer). Yes: read it. No, or a different session: drop it unread. No answer: hold the notification unread, under the session it arrived in, asking again every 5 s for at most 30 s from its post time (the server's window for a payment to meet its words), at most 8 at once. A yes in time makes it a one-tap question for the owner, even from Google Pay, because the server matches it on arrival. Past the window it is dropped unread and the counter says "add this bill in Manual".
2. **Mic.** Start and every Resume go through one `MicGate` job: Android's permission and the server's yes now, for the same session and shop, then the engine. Pause and Stop cancel the job, so a check still on its way never opens the mic.
3. **Tickets.** A held payment's retries, its offline pairing and the owner's Yes run only under the ticket (user, shop, server) the alert was read under.

**Consequences.**
- One consent read per alert (small, about one per customer).
- If our server is down, UPI alerts are not read; the owner adds those bills in Manual. The offline pairing of ADR-026 still covers a payment whose consent was confirmed but whose post then failed.
- Inside a listening session, recognizer restarts and the Sarvam to device fallback do not ask again; the 30 s re-check and the stop-on-withdrawal watch cover an open mic (its 2-minute grace stays, for task 24 to review).

## ADR-028: Manual bills, the late-alert hand-off, and changing a bill within 10 minutes (task 21)
**Status.** Decided by the autopilot on 6 Dec (ADR-022). Additive API and one additive migration (0006). Plan and reviews: `docs/reviews/2026-12-06-p21-plan.md`, `-plan-decision.md`, `-pr-decision.md`.

**Context.** Prompt 21 adds Manual mode, a shared one-tap answer, cash with khata and Bills with edits. Two risks were open: a late UPI alert confirmed by the owner was matched by the server on arrival (two customers with the same total could get the wrong basket, #65), and `POST /sales` accepted captured data (spoken words, an alert's payment) without the server checking consent.

**Decision.**
1. **Late alerts go to Manual.** A late alert's Yes is never posted as a payment. It is handed to Manual and saved with that bill only (`notification_hash`), online only, under the ticket it was read under, with the alerts consent confirmed right before. It never enters the outbox; without a network the draft waits, or the owner types the amount or takes cash, which drops the alert.
2. **Consent on Manual bills.** `POST /sales` needs a live `microphone` consent when it carries `text` and a live `notification_access` consent when it carries a `payment_id` or `notification_hash` (not for `simulated_upi`), checked before an idempotent replay and again under the route lock.
3. **Spoken items are read back first.** `POST /counter/{shop}/parse` turns words into lines and writes nothing (no pool, no transcript); an unclear pack is asked with the one-tap chips. Manual always saves `items`. Hold-to-talk opens the on-device recognizer only through a `MicGate` whose check is the counter's `micStart`; Sarvam is not used in Manual (its socket writes into the Auto pool).
4. **Cash is the total the owner saw.** `confirmed_total_paise` must equal the server's total (409 `total_changed`). `khata_label` makes the cash bill and its khata entry (with `sale_id`) in one transaction.
5. **Changing a bill.** `POST /sales/{id}/edit` with the `version` the owner saw. Saved and cash bills: 10 minutes from `settled_at` (when first saved; an answer given later starts the clock then). Flagged bills: any time. A saved UPI bill must still add up to the amount paid (422 `does_not_add_up`); a khata bill can't change its total; a bill whose lots were counted since is refused (409 `stock_counted`). Old units go back to their own lots, then FEFO takes the new ones, all under the route lock. Each change keeps the lines it replaced in `sale_edit` (shop data, RLS, no API grants); `audit_event` gets `sale.edited` with statuses only, no amounts or lines.
6. **Answers carry the bill's version**, so a late tap never answers a newer question; `sale.taps` counts answers, for the counter's mode hint.

**Consequences.**
- A late alert's bill needs the network; a typed amount or cash always works offline.
- The `/sales` consent check also covers task 24's "replay consent" item for Manual bills.
- Follow-ups: a server claim on a waiting payment while Manual is open (today a 409 `payment_used` shows the bill that took it), a khata balance adjustment on edit, Sarvam transcribe-only mode for Manual, a Room cache for the tiles.

## ADR-029: Shop offers: push without the Firebase plugin, answers through the outbox, actions bound to the login (task 22)
**Status.** Decided by the autopilot on 6 Dec (ADR-022). Additive API and one additive migration (0007, not applied to the shared Supabase). Plan and reviews: `docs/reviews/2026-12-06-p22-plan.md`, `-plan-decision.md`, `-pr-decision.md`.

**Context.** Prompt 22 makes the agent's offers reach the owner: an FCM push, an inbox, the stock chit and an answer from the app or from the notification. Three risks: the Firebase client config is a per-project file that must not be committed and that CI does not have; a tap from the shade answers money without opening the app; and a receiving shop must never see the giving shop.

**Decision.**
1. **Firebase without the google-services plugin.** `app-shop/build.gradle.kts` reads a git-ignored `google-services.json` with `providers.fileContents`, picks the client for the app's package (a file without one fails the build) and writes four `BuildConfig` fields. `PushSetup.init` starts Firebase by hand in `Application.onCreate`. With no file (CI, a fresh clone) the fields are empty and push is off; everything else works. The delivery app's file is copied and ignored but not wired (task 25).
2. **Every answer goes through the outbox first**, under the login that saw the offer (`Outbox.enqueueFor(session, …)`), with its own idempotency key; one answer per offer (held answer or pending row), checked under a lock. Offline it waits as "Saved on this phone. Sending."; a 409 `request_closed` shows "This offer changed".
3. **Notification actions are bound to the login.** Approve and Decline carry a ticket (server, user, shop, a digest of the token) and answer only if the phone is still signed in as exactly that owner; otherwise the app opens. Android 12+ only, with `setAuthenticationRequired(true)`, immutable PendingIntents with a request code per (offer, action), an unexported receiver. Helpers and Android 10 to 11 get a tap-only notification. The push carries ids and a deep link only; the summary is read again from the server with the signed-in login, with a 5 s cap and a plain note if it is slow.
4. **Privacy by whitelist.** The server drops the giver's fields from a take offer (`shown_params`, REST and events), and the app reads only a fixed list of params (a take never holds a credit note), with "A nearby shop on your route" in place of a name.
5. **API (additive):** `GET /v1/requests/{id}`, `status=all` on the list (Recent offers), an optional decline `reason` (`no_space`, `not_selling`, `price`, `have_enough`; only with 0), `RequestOut.decline_reason` and `document_ids`, and a 409 after the deadline. `POST /v1/devices` turns a concurrent duplicate into a refresh.

**Consequences.**
- Push needs the Firebase file on the building machine; the S24 build must be made where the file is.
- A resync makes the server's list the truth: an answer still in the outbox stays, "Answered just now" lines for offers the server no longer has go.
- Follow-ups: One UI lock-screen behaviour of the actions and haptics on the S24 (HUMAN), the delivery app's push (task 25).

## ADR-030: A failed stop's new van day needs both owners' yes (task c3)
**Status.** Decided by the autopilot on 6 Dec (ADR-022). Additive API and one additive migration (0008, not applied to the shared Supabase). Plan and reviews: `docs/reviews/2026-12-06-c3-plan.md`, `-plan-decision.md`, `-pr-decision.md`.

**Context.** Until now `POST /v1/stops/{id}/fail` moved each move on the stop to the next van day, rebuilt both days' route plans and published them, with no owner tap. AGENTS.md §5: the owner approves every route change. Raised by the A track in #56.

**Decision.**
1. **Record at once, change nothing yet.** The stop becomes `retry`. The `stop.failed` audit row keeps shop, route and van day, and adds `staged` (`rescheduled` is now always empty). A trace line says what happened. No route plan is rebuilt and the plan version stays.
2. **Stage, then ask both owners.** Each approved move on the stop that still sells in time gets `move.pending_run_on` = the next van day after the later of the plan day and today. Both its owners get a `reschedule` request through the usual request and answer flow: the same words for both (item, quantity, old and new day), no shop names and no prices (`RESCHEDULE_PARAMS` whitelist). The two questions share a `change` id. A move already staged, or already on another day, is not asked again.
3. **Settle under the route lock.** Both yes: `run_on` becomes the new day and only that day's route is rebuilt and published (`route.updated`). A No, or no answer by midnight before the new day: the staged day is dropped, the other question is withdrawn and the move keeps its day. The dashboard says "the office decides what next". A new van day is a yes or a no; a partial answer is 422. These questions never reserve, draft, remember or count toward a planning round.
4. **Protective cancels stay immediate.** A move that would expire before the next van day is cancelled at once: the reservation is released and the drafts voided. No money moves and nothing new is promised.
5. **API (additive):**
   - `RequestOut.kind` gains `reschedule`; `MoveOut.pending_run_on`;
   - `StopOut.change` (state, new day, who is waiting, who said no);
   - `RoutePlanOut.changes` and `awaiting_owners`;
   - `StopFailOut.pending_move_ids` and `awaiting_owners`;
   - `GET /shops/{id}/requests?kind=`, whose default stays give and take.
6. **Gated in the shop app until it can show them.** The shop app renders an unknown kind as a take offer at ₹0. So the inbox default leaves `reschedule` out, and the push dispatcher skips its `request.created` (`PUSHED_REQUEST_KINDS`). The questions can be answered through `GET /requests/{id}` and `POST /requests/{id}/answer`, from the dashboard's Simulated demo answers, and through the Simulated WhatsApp fallback.

**Consequences.**
- The A track adds a Yes/No card for `reschedule` in the shop app (inbox and push), then asks with `kind=all` and adds `reschedule` to `PUSHED_REQUEST_KINDS`.
- Task 26:
  - the delivery app reads `StopOut.change` and `RoutePlanOut.changes`;
  - a confirm must refuse a move whose `run_on` is not the plan day, or whose `pending_run_on` is set;
  - a failed drop after a confirmed pick-up (stock on the van) is its case to design;
  - rebuilding a day still resets its stops' statuses.
- An approved move kept on a past day after a No waits for an office action (ask again or cancel), which is not built yet. *Amended by ADR-038: the agent cancels it once that day is over.*

## ADR-031: One van day per move after a failed stop, failed legs keep their state, move events per shop (task c4)
**Status.** Decided by the autopilot on 6 Dec (ADR-022). Amends ADR-030 point 3. No migration; the API change is additive (descriptions, and `StopFailOut.pending_move_ids` also lists moves asked when their other stop failed first). Plan and reviews: `docs/reviews/2026-12-06-c4-plan.md`, `-plan-decision.md`, `-pr-decision.md`.

**Context.** After c3 the other stop of a cancelled or staged move stayed on the failed day's plan as a normal pending stop, and after both yeses only the new day was rebuilt, so a move could be listed on two days. Rebuilding a day also reset every stop to pending. Separately, `move.committed` and `move.updated` gave a receiving shop the giver's shop id and lot (and the reverse), against "a receiving shop never sees another shop's sales" (AGENTS.md §5; Codex P0-1 on #69).

**Decision.**
1. **Rebuild the failed day when it loses a move, while that day is not over.** `fail_stop` rebuilds the failed day when a move was cancelled (it would expire first). Both yeses rebuild the old day and the new day. A No or no answer rebuilds the old day only if an earlier rebuild left the move off it (it stays on its day, as ADR-030 says). A day that is already over is never rebuilt after an answer: its plan is history, and a rebuild would send a route update and a push about a past van. No date moves without both yeses. Staging alone does not rebuild the failed day (the route stays as it is, ADR-030); once that day is rebuilt for any reason, a move whose owners are being asked rides no van on it.
2. **Failed legs keep their state.** A rebuild remembers, per move and action, the state of every non-pending stop in earlier versions of that day. Those legs form their own stop with that state (`retry` and its reason); the rest are pending. A failed leg never comes back as pending.
3. **The settle check is strict.** The date moves only when the pair is exactly the giver's and the receiver's question, both accepted, and the move is still on the day the question was about.
4. **The second leg is visible.** The `stop.failed` audit row adds `waiting` (moves already asked when the other stop failed first), the move gets a `move.updated` (same version) so office views refresh, and `/delivery` shows "Waiting for owners" for it.
5. **Move events per shop.** A shop's copy of `move.*` events carries its own side of the move only: the giver's copy has no receiver id, the receiver's no giver id or lot. `document_ids` become the drafts that shop is a party to (`by_shop`); events written before c4 give a shop none. The office keeps the full payload and the accountant its allow-list. A shop's copy of `route.updated` drops the giver's lot from drop items and shows its pending stop first; stops carry `fail_reason`. The shop app does not read `move.*` events today (checked in `android/`). **Documents are different, deliberately:** a clearance bill is a GST invoice between the two parties, so the giver's `document.drafted` (and its void) carries `counterparty_shop_id`, the receiver, and `/documents` serves the bill naming both parties to both (issue #56, point 1). Pinned by `test_documents_between_two_shops_name_each_other`.

**Consequences.**
- Task 26: a confirm must refuse a drop whose pick-up leg is not done (a failed pick-up whose move stays on its day after a No keeps its drop pending).
- Task 26 no longer needs to handle "rebuilding a day resets its stops' statuses" for failed stops; a done state it adds is kept the same way.
- Still open: the take offer's `lot_id` (`RequestOut`, read by the shop app) and the invoice's lot through document REST, the REST `MoveOut` and `RouteChangeOut` if a shop ever reads them, and a day picker on `/delivery` when the old day's plan is emptied.

## ADR-032: The driver's day: one delivery-plan read, re-read on every route event, free map tiles (task 25)
**Status.** Decided by the autopilot on 6 Dec (ADR-022). No migration; the API change is additive (`GET /v1/routes/{route_id}/delivery-plan`, `DeliveryPlanOut`). Plan and reviews: `docs/reviews/2026-12-06-p25-delivery-route-plan.md`, `-plan-decision.md`, `docs/reviews/2026-12-06-p25-pr-decision.md`.

**Context.** The delivery app needs the day's stops with shop names, places, batches, use-by dates and the papers to hand over. The `route.updated` event the driver gets is a projection without names or places, and the shop-side endpoints are scoped to one shop. The map must work in India with no paid key.

**Decision.**
1. **One read for the driver.** `GET /v1/routes/{id}/delivery-plan` returns the newest plan version for the run day (`run_on`, default the route's next van day): stops in order with shop name, address, lat/lng, items with batch code and use-by date, and the papers (credit note, invoice, clearance bill, brand claim) whose shop or counterparty is that stop's shop. No prices. Office roles and the driver whose login lists the route may read it; anyone else gets 404, the same as no plan.
2. **Events say "read again".** The app does not patch its day from events. Any `route.updated`, `delivery.updated` or `stop.confirmed` re-reads the plan. Reads carry a ticket, and an answer older than one already applied is dropped. A read that fails throws, so the stream keeps its cursor and replays the event after reconnecting. A 404 is a valid empty day. The day is cached in Room per server, user and route for start-up.
3. **A visit is keyed by shop and action, not stop id.** Stop ids change with every plan version, so a selection, a "Changed" tag and the stop screen survive a re-plan. When a day holds two stops for the same shop and action (a failed leg kept with its state, ADR-031), the open one keeps the plain key and the other adds its status.
4. **Changes are shown only for updates seen in this session**, against the plan last read from the server, never against a cached plan from hours ago.
5. **Map tiles from OpenFreeMap** (free, no key; Liberty in light, Dark in dark, Positron if a style fails to load), OpenStreetMap credited on screen. Navigation hands off to Google Maps (`google.navigation:`), then any `geo:` app.

**Consequences.**
- Task 26 adds confirm and failed-stop actions on top of `Visit.stopId` (the latest row) and can keep the same re-read rule.
- The item name for biscuits reads "Good Day ₹20 pack": that is the pack variant printed on the pack, from the catalogue, not a price shown to the driver. Daivik may still prefer a name without ₹.
- Not checked on a real phone yet: GPS in the van, sunlight contrast, the map at 120 Hz (S24, HUMAN item).

## ADR-033: The shop's own stock view, weekly report, exact budget override and khata read-back (task 23)
**Status.** Decided by the autopilot on 7 Dec (ADR-022). No migration (Alembic head stays 0008). The API change is additive:
- `GET /v1/shops/{id}/stock` and `GET /v1/shops/{id}/weekly-report`;
- `POST /v1/shops/{id}/khata/parse`;
- `?customer=` on khata;
- new fields: `ReorderOut.over_budget_paise`, `ReorderSend.over_budget_accepted_paise`, `KhataCreate.source`, `KhataBalance.since`, `KhataEntryOut.sale_id`.

Plan and reviews: `docs/reviews/2026-12-06-p23-plan.md`, `2026-12-07-p23-plan-decision.md`, `2026-12-07-p23-pr-decision.md`.

**Context.** The shop app needs its own shelf by urgency with each batch's fate, a daily expiry alert, khata by voice or tap, a weekly order that can't pass the budget by accident, and a weekly report. The distributor's twin covers the whole route; a shop must never see another shop's sales.

**Decision.**
1. **The shop's stock is read from a twin of that shop alone.** `GET /shops/{id}/stock` builds a `RouteTwin` from this shop's lots and its own 14-day selling rates.
   - Fates follow the agent: `claim`, `will_expire`, `cutting_close`, `sells_in_time`. With no sales history the fate is null, never guessed.
   - The owner and a counter helper see rates, fates, waiting offers and claims. A JanAI Café helper sees the shelf and batches only, for the stock count.
   - Lot ids are stripped from reorder lines for shop roles.
2. **The over-budget override is exact.** A send over the budget is refused (409 `over_budget`) unless `over_budget_accepted_paise` equals the overage, computed under a row lock on the shop. The owner's "Send anyway" dialog shows that amount. The overspend goes on the audit row.
   - At most one sent order per shop and van day, checked under the same shop lock (409 `already_sent`, naming the sent order).
   - A retry of the same order keeps its idempotency key.
   - A van day's order that is already sent opens as its receipt.
   - Orders never go through the outbox: a money step waits for the owner on screen.
3. **Voice khata is read back before it is saved.** `/khata/parse` turns the words into a name and an amount and writes nothing; it needs the microphone consent. The owner's tap saves the entry with `source="voice"`.
4. **A bill edited after it went on khata adds a linked adjustment** for the difference (the same customer, `sale_id` set). This replaces the old 409 `on_khata`. The app shows it as "Bill changed", not as a payment.
5. **The weekly report is the owner's alone.** It covers sales, bills, UPI, cash and khata counted apart, 7 days, top and slow items, documents saved from expiring, taps and flags, and one suggestion. It is labelled synthetic while the sales are seeded, and "Simulated" when any bill was paid by simulated UPI (`simulated`). It is shared as a fixed-size image through a FileProvider.
6. **The daily expiry alert is a local WorkManager job** around 9:00 shop time, for the signed-in owner only. It lists will-expire and claim items due within 7 days. Its link `stockbridge://shop/{id}/stock/expiring` opens the Stock list on Expiring.

**Consequences.**
- Task 24 can build on `/stock` for the counter's "running low" hints.
- Open P1s are listed in `docs/reviews/2026-12-07-p23-pr-decision.md`:
  - an alert for shops with no history;
  - a report week with zero bills;
  - a retryable receipt lookup;
  - a retention window for shared images.
- Not checked on a real phone yet (S24, HUMAN):
  - voice khata in shop noise;
  - the 9:00 alert on a locked phone;
  - sharing the report to WhatsApp;
  - haptics.

## ADR-034: The hand-over at a stop: count, the owner's yes by tap or code, papers per leg, exceptions through c3 (task 26)

**Context.** The driver must count what changes hands at each stop, the batch must be checked against the packs, and nothing moves in stock without the owner's yes (AGENTS.md §5). Owners are busy at the counter, phones go offline at the door, and a stop can fail (shop closed, owner away, count refused). Task c3 already decides what happens to a failed stop: both owners are asked about the next van day.

**Decision.**
1. **The count waits for the owner.** `POST /stops/{id}/count` (the plan's driver only; an admin gets 403, since the count is the driver's word) takes one line per move, `batch_checked: true` and the papers handed over. It never moves stock: the stop becomes `awaiting_owner`. The count can only go down from the agreed number (409 `count_too_high`). A recount supersedes the waiting one. A drop needs its move `picked_up` (409 `not_picked_up`).
2. **The owner's yes is a tap on their phone or a 4-digit code read out.** `POST /stops/{id}/owner-answer`:
   - every count is a `handover` row; its id (`submission_id`) is in `StopCountOut`, the driver's day (`DeliveryStop.submission_id`) and the owner's waiting count. Every answer names it and is checked under the route lock: same shop, action and van day as the stop, still open, and its rows are exactly the stop's current submitted rows. Otherwise 409 `count_changed` (the app loads the fresh count) or `not_waiting`;
   - the shop's owner taps Confirm or Not right (no code);
   - the driver sends `accept: true` with the code the owner read out. The code is an HMAC over the server secret and the submission id; it is never sent to the driver's app. It lives 30 minutes (409 `code_expired`). A door takes five tries per van day over every recount, counted on the `handover` rows in the database (429 `too_many_codes`), so a restart or a recount resets nothing. The answer closes the `handover` in the same transaction, so a code works once.
   - `GET /shops/{id}/deliveries` gives the owner the waiting counts with the code. A `delivery.updated` push (owners only) opens it.
3. **Confirm moves stock at both ends.** A short pick-up releases the unused budget and rebuilds the day, so the drop shows the new number with a plain-words reason. A short drop marks the move `discrepancy` and counts as done. Zero picked cancels the move first.
4. **Not right and the other exceptions go through c3.** A refused count disputes its deliveries, then `fail_stop(owner_refused)`. A failed drop of a picked-up move is handled like a failed pick-up; moves that would expire in the van are listed `in_van` on the audit row. The app treats a reported stop as over for today and holds its drop ("nothing to drop here today"); nothing on the route changes until both owners agree.
5. **Papers are tracked per leg.** `delivery.paper_ids` (migration 0009) records what was handed over; the delivery plan shows `handed_over` per paper. The driver never sees prices or PDFs.
6. **Writes carry an idempotency key; only the count is queued.** The count goes through the outbox when offline. The code, the owner's tap and a failure report are sent at once: the other side is waiting at the door.
7. **The delivery app gets its own push**, bound to the signed-in driver and their routes like the shop's (#68). The build passes without `google-services.json`.

**Consequences.**
- Additive API changes: two new endpoints for the stop, one for the shop, `owner_refused` as a fail reason, `counted` and `handed_over` on the delivery plan. openapi.json and both clients are regenerated.
- Open items: the reschedule Yes/No card in the shop app (c3), the socket scope for the assigned driver, and a check on the S24 (two phones at one door, haptics, sunlight).

## ADR-035: One login id per sign-in; bound sends; the reschedule card in the shop app (task 24)
**Date:** 7 Dec 2026 · **Status:** accepted (autopilot, ADR-022) · **Decided by:** task 24 runner, plan reviewed by Codex and Gemini

**Context.** The token held only `sub`, `distributor_id`, `role`, `iat` and `exp`, so two sign-ins of the same owner in the same second minted the same JWT. The shop app compared logins by a digest of the token, and several checks (alert consent, Manual parse and save, the Sarvam socket, push actions, the stock refresh) ran as "whoever is signed in when the request leaves". The c3 reschedule question was held back from the shop app until it had a Yes/No card.

**Decision.**
- Every token carries a random `sid` claim (128 bits), returned as `SessionOut.session_id` (additive). Nothing is stored on the server; old tokens without `sid` still work until they expire.
- The app keeps it as `StoredSession.sessionId`; `loginId` (that id, or a token digest for a session saved before) is the login's identity for alert tickets, push identity and notification tags.
- A request that must run as a captured login carries that login's own bearer to that login's own server (`asSession`); `AuthPlugin` leaves an explicit `Authorization` alone. Used by the alert and mic consent reads, Manual parse and save, and the Sarvam socket URL.
- Sign-out awaits each app's `SignOutStep` (the shop app clears its notifications) before the session ends.
- `reschedule` joins `SHOP_APP_REQUEST_KINDS`: the shop's stream, push and default inbox carry it, and the app shows a Yes/No card (no money, no partial). The prototype's phones are all built from this repo, so no old client would read it as a take offer.
- `/sales`: a bill that references a payment skips the early idempotency lookup, so a replay is decided after the consent guard under the route lock; `ManualSaleIn.typed` marks demo words typed, the only text that may skip the mic consent on a Simulated bill.
- `khata_entry.client_key` and `client_hash` (migration 0010), unique per shop: a khata replay after the idempotency record expired returns the same entry.
- A wrong delivery code's 422 is stored with its idempotency key in the same commit as the try.

**Consequences.** Additive contract change (`session_id`, `typed`, reorder list `for_on` and `status` filters). Migration 0010 must be applied to the shared database when this merges. A same-user re-sign-in now counts as a login change: its notifications clear and the device re-registers.

## ADR-036: Consent under the lock for every capture write; server-owned demo lines; no foreign lot ids; khata heard needs its read-back (task 24b)
**Date:** 7 Dec 2026 · **Status:** accepted (autopilot, ADR-022; reviewed by Codex and Gemini)

**Context.** Reviews of #74 found gaps against AGENTS.md §5: a stored spoken bill could come back after the mic
consent was withdrawn during parsing; the client's `typed` flag alone let a Simulated bill skip the mic consent; a
receiving shop got the giver's lot id on requests, request events and documents; `/khata/heard` wrote money without
the read-back that ADR-033 promises.

**Decision.**
1. `/sales` (whenever a consent applies), `/counter/{id}/heard` and `/payments/notification` return a stored
   response only after their consent is checked again under the route lock (`route_write` guard). `/heard` closes a
   waiting real payment only while the alerts consent is live.
2. The demo's consent exemption takes only a server demo line by its number (`ManualSaleIn.demo_line`, listed by
   `GET /v1/counter/demo-lines`, the `SAMPLE_SALES` transcripts). It works only in demo mode, and only as a Simulated
   bill with no `payment_id` or `notification_hash`. `typed` is ignored: typed words need the mic consent like spoken
   ones, and any payment reference needs the alerts consent. A committed `/sales` retry returns its stored bill. The
   total is checked only for a new write.
3. A shop viewer never gets another shop's lot id: `RequestOut.lot_id` and `DocumentOut.lot_id` become a stable
   stand-in (`authz.lot_stand_in`, UUIDv5 of the request or document id); the `request.*` event carries `lot_id`
   only for a give. A stored `/answer` reply is masked the same way on replay. The office sees real ids.
4. `POST /shops/{id}/khata/heard` writes only with `read_back` equal to what the words say; otherwise 409
   `read_back_required` with the parsed values. Additive field (`KhataHeardSave.read_back`).
5. The shop app sends heard words, payment posts and their outbox rows as the login that captured them.

**Consequences.** Contract: additive (`KhataHeardSave`, `ManualSaleIn.demo_line`, `GET /v1/counter/demo-lines`, descriptions). No migration. A replay of a consent-bound
write may re-run the parse before it is returned (cost only). Outbox rows are bound to the account and server, not
to the login id (a Room migration; left for later, see the plan decision).

## ADR-037: Demo lines are fixtures: rule-parsed, with their story amount; the panel in both modes (task 24c)
**Context.** Task 24b made the demo's consent exemption take only a server demo line by its number. The shop app
still sent typed words, so on stage it worked only with both consents on, and only in Auto mode. On the emulator the
LLM read "do maggi aur ek lays" as one Maggi, so the demo bill came out ₹24 against ₹38 paid.

**Decision.**
1. `DemoLineOut` gains `paid_paise` (the seed story's amount; null for its cash line). Additive.
2. A `/sales` with `demo_line` is parsed by the rule parser only, never the LLM: fixed words give the same bill every
   time, so the pre-filled amount matches. Owners' words still go to the LLM first.
3. The shop app's demo panel lists the server's lines (radio rows), pre-fills the amount, and sends
   `demo_line` with no words, no `typed` and no payment reference. It shows in Manual mode too, with the Simulated
   outcome. The cash line is not offered (a demo bill is a Simulated UPI bill).
4. Outside demo mode the server refuses any Simulated payment: `/payments/notification` with `upi_app=simulated` and
   `/sales` with `simulated_upi` or `upi_app=simulated` return 422 `demo_only` (review P0: a Simulated alert could
   otherwise close a real basket with no money). A Simulated payment or bill stored while demo mode was on settles
   nothing once it is off: heard words skip it, `/sales` refuses to attach it, and answer or edit refuse it (422).

**Consequences.** Contract: additive (`DemoLineOut.paid_paise`). No migration. The LLM is not exercised by the demo
panel; the live mic path still shows it. Demo mode only; every consent rule of ADR-036 stands.

## ADR-038: An approved move that never left is cancelled once its van day is over (task 32a)
**Status.** Decided by the autopilot on 11 Dec (ADR-022), from the review of #79. Amends ADR-030 (point 3 and its last
consequence). No migration, no contract change.

**Context.** After a No or no answer about a new van day, a move kept its day, and nothing looked at it again once that
day was over. The same happened when nobody reported the stop. The move stayed `approved` and its units stayed
reserved for good. Until task 32a those units still counted as at risk. Now that reserved units don't, the lot left the
at-risk list and the plan, and the units would have expired unseen.

**Decision.**
1. **The worker's sweep cancels it** through `cancel_move`: the reservation and the receiver's budget are released and
   the drafts voided (an exported one is flagged for reversal). It writes a `move.cancelled` audit row (reason
   `van_day_over`, and whether the new day was not agreed or no pick-up was reported) and a trace line.
   A recovery cycle plans the stock again: at once, or when the open cycle is done (that cycle was planned while
   the units were reserved; a failed stop's protective cancel does the same). Every new move still needs both owners'
   yes. The holder's earlier yes is used up by any move that was approved and then cancelled, so it never carries
   over to the freed units.
2. **Only goods that never left.** The move must still be `approved`. Left alone: a picked-up move (its drop may still be
   open), a move whose owners are still asked about a new day, and a move the driver counted at the pick-up on its
   van day and whose owner hasn't answered. A count from an earlier van day can't be answered any more and holds
   nothing.
3. **When.** Never during the van day. By the route's pinned day in the demo. On the real clock at noon the next day: a
   count made with no network can still arrive in the morning. A real route frees stock only between 8 am and 9 pm
   IST, so owners are never asked again in the night.
4. **An unanswered new day still ends by itself** at its deadline (midnight before that day, or 12 hours on a pinned
   day); the same sweep then cancels the move.
5. **The past day stays history** (ADR-031): its plan is not rebuilt and no route update goes out. The delivery view
   says the move was cancelled; goods in the van after a No say "the office decides".
6. **A simulated clock counts.** The demo's tick with `now` frees stock like any other sweep, as it already expires
   questions. A pinned route uses its pinned day instead.

**Consequences.**
- A shop that never records its pick-ups in the delivery app gets its moves cancelled and is asked again after each van day.
- Still open for the office: a count the owner never answers keeps its units reserved (they may be in the van), and
  picked-up goods whose drop failed and whose new day was refused.
- A No to a new van day is not remembered, so after a later failed stop the same owners can be offered the same lot
  again. They can say no again; nothing moves without their yes.
- The sweep's query runs every 2 seconds without its own indexes. That's fine at the size of the demo route; a
  partial index on approved moves is a migration for later.
- The shop app's reschedule card still says "If you say no, the office decides." Its words can follow in an Android task.

## ADR-039: Glide is the page change in both apps, with no shared-element movement (task 32c)
**Status.** Decided by Daivik on 11 Dec ("go with glide", after trying the motion preview), built by the autopilot (ADR-022) and cut to its core on 12 Dec for the prototype submission. Amends AGENTS.md section 6 ("shared-element transitions where content moves between screens"). No API change. Plan and reviews: `docs/reviews/2026-12-12-p32c-plan.md`, `-plan-decision.md`, `-pr-decision.md`.

**Decision.**
1. **Glide in the shop and delivery NavHosts.**
   - **Open:** the new page slides in from the right as a solid page on top. The page under it moves left by 28% of the width under a black scrim rising to 20% (Compose's `veilOut`/`unveilIn`). Neither page fades.
   - **Back:** the same in reverse, with the leaving page on top. Navigation 2.10.2 puts the popped entry on top.
   - **Spring:** one critically damped spring (damping ratio 1.0, stiffness 270), settling to the pixel. Predictive back uses the same moves on a linear timing.
   - The values are in `design/tokens.json` (`motion.glide`). The one implementation is in `core/designsystem/.../Glide.kt`.
2. **No shared-element movement.** The preview he chose has none, so bills, offers, stock items and the onboarding language word no longer fly between pages. This is an exception to AGENTS.md section 6, by Daivik's choice.
3. **Tabs don't slide.** The new tab's scrolling content fades in over 150 ms while scaling up from 0.985. The tab bar moves into each tab page, so a page opened from a tab glides over the bar with no layout jump.
4. **Safety.**
   - A leaving page takes no taps, and back acts only on the page on top, so a quick double back can't leave a blank page.
   - A tap opens a page only once the page on top has settled.
   - A page opened from a notification simply appears.
5. **Reduced motion:** pages simply change.

**Follow-ups, after selection:**
- Onboarding and sign-in steps keep their old slide.
- The press scale on tappable cards, rows and buttons.

## ADR-040: Render's free plan is the fallback API host if Azure is unavailable (task 31b)
**Status.** Decided by the autopilot on 12 Dec (ADR-022), on the coordinator's instruction. Azure App Service (Central
India) stays the decided host (the stack ADR above and ADR-010). This adds a fallback; it changes no stack choice, no
migration and no contract.

**Context.** On 12 Dec it was unclear whether an Azure for Students subscription would be available for the API.
Render's free plan needs no card and runs the existing backend image unchanged. Supabase (Mumbai) and Vercel stay.

**Decision.**
1. `render.yaml` at the repo root: one free web service in **Singapore** (the closest Render region to India), built
   from `backend/Dockerfile` with `backend/` as the context, health check `/v1/readyz`, auto-deploy **off**: Render
   starts the new instance before stopping the old one, and in that overlap two processes hold separate event hubs and
   workers (ADR-010). Deploys are manual, outside the demo, followed by a reload of the dashboard and the apps.
2. **One process.** The image CMD runs one Uvicorn worker on `$PORT`. The agent worker and its sweep, housekeeping,
   push, route locks and live sockets share it (ADR-010).
3. **No migration on start.** No alembic in the CMD or the lifespan, no `preDeployCommand`. Supabase is migrated by hand
   (DEPLOY.md §1).
4. **Secrets by hand.** Every variable is `sync: false`, with no value in git. A blank variable now takes the code's
   default where that default isn't blank (`app/config.py`), so an unfilled field can't crash the start or empty the
   demo code.
5. **`DEMO_OTP` is `123456`** (Daivik's choice). The sign-in page prints it, so anyone with a seeded number can sign in to
   the synthetic demo tenant. Accepted for the prototype: the data is synthetic and five wrong codes lock a number.

**Consequences (the trade-offs).**
- **Cold start.** The service sleeps after 15 minutes with no HTTP request or WebSocket message, and takes about a
  minute to wake. Rule for demo day: wake it with `curl /v1/readyz` until 200, open the dashboard 2 minutes before
  judging and keep it open; its live socket pings every 15 s and keeps the service awake.
- **Loops pause while asleep.** The sweep (ADR-038), reminders and expiries run only while awake; they catch up on the
  next pass after a wake. A cycle cut by a sleep or restart is claimed again when its lease runs out.
- **512 MB, 0.1 CPU.** CP-SAT runs with `num_workers = 8` and a time limit, with the greedy plan as its hint, so a slow
  CPU gives a time-limited plan no worse than greedy. Memory under 512 MB was not measured (task 31b skipped it): measure
  it after the first deploy (DEPLOY.md §2b).
- **Restarts at any time.** Sockets reconnect and replay from `last_seq`; the outbox on the phones resends.
- **Latency.** The API in Singapore and the database in Mumbai: every SQL statement crosses regions, and the heaviest
  calls run 25 to 55 statements (docs/PERF.md). Time it after the deploy; don't quote a number before.
- **Health check.** `/v1/readyz` is 503 on a database blip or a schema behind the code. A deploy ahead of the database
  never goes live (good), but 60 s of a Supabase outage restarts the service (accepted).
- **750 free hours a month** per workspace: enough for one always-awake service.
- **Open (pre-existing, not changed here):** in demo mode the fixed code signs in any enabled account in the database,
  not only synthetic tenants. Safe while the shared database holds only the synthetic demo tenant; before a real tenant
  shares a demo server, the fixed code must require `Distributor.is_synthetic` (review of task 31b).

## ADR-041: A clean public copy for the judges; the working repo stays private (task 33a)
**Status.** Decided by Daivik on 12 Dec 2026. Answers the question AGENTS.md section 1 leaves for prompt 33.

**Context.** The submission form requires a GitHub repository link. Daivik doesn't want the working repository, with its full history, public. The old public repo `DaivikChawla/stockbridge` is the frozen Homingo submission and is not this project.

**Decision.**
1. `DaivikChawla/stockbridge-app` stays private.
2. Once everything is final, a **new public repository** (`DaivikChawla/stockbridge-tech4bharat`) is made from the final `main` by `git archive` and **one fresh commit**, so no history, removed file or secret can leak. It holds all the code and everything that helps selection, including the process folders (`playbook/`, `docs/reviews/`, `PROGRESS.md`, `.claude/agents` and `skills`).
3. Never copied: env files, `google-services.json`, signing keys, `.claude/settings.local.json`, the team's media in the main checkout's root, worktrees and caches. A gitleaks scan, a pattern grep and a README check run before the push.
4. The plan and exact commands: `docs/submission/PUBLIC_REPO.md`. The link is `<PUBLIC_REPO_LINK>` in the README, the deck and the checklist until then.

**Consequences.** The public copy is a snapshot; later work stays private and a refresh repeats the same steps. Nothing public is created before the final day.

## ADR-042: Label simulations once per surface and at the fake control, not on every row (task 33c)
**Status.** Decided by Daivik on 12 Dec 2026. **Amends** AGENTS.md section 5, "Label every simulation", and the README's "Simulated integrations" wording.

**Context.** Judges open the product cold. A 12 Dec review (`docs/reviews/2026-12-12-ux-simplify.md`) counted about 118 "Simulated" and "Synthetic" tags on the dashboard after one demo round: 30 on the Day book alone, 12 on Documents and one per delivery stop. They hide the product and read as noise. Everyone knows the prototype runs on demo data.

**Decision.** Simulated labels: once per surface, plus on controls that fake an outside system; sources only where a number could pass for a real-world claim. A simulation is labelled honestly at three levels, and nowhere else:
1. **Data:** one "Demo data" note on every dashboard page header and on each sign-in screen. It links to the full list in the app (Settings, Simulated on web; About, Simulated on Android).
2. **Fake outside systems:** a "Simulated" tag on the control that fakes the system: the sign-in code, "Answer for owners", the Tally export, the shop's "Demo tools" and "Simulate payment", and the WhatsApp channel (once per table or feed, not per row).
3. **Numbers:** a source or a "Synthetic" or "Indicative" label wherever a figure could be read as a real-world claim: evals, what-if, the "Approved to move" total and draft documents made from demo answers, and the shop's weekly report.

Per-row, per-entry, per-stamp, per-stop and per-page chips are removed. The README "Simulated integrations" table remains the complete list. "Never invent numbers" is unchanged. The data behind each label is unchanged: moves, drafts and trace lines still carry their `simulated` flag, and a demo answer is still recorded as the admin's, never as an owner's.

**Consequences.** AGENTS.md section 5 and the README change to match. The demo distributor is named "Nandi Distributors"; the seed's safety guard reads `Distributor.is_synthetic`, not the name. No feature, control or data is removed.

## ADR-043: Every UPI payment ends on a bill, and a customer's words stay with that customer (task 36)
**Status.** Decided by the task 36 runner on 14 Dec 2026 under autopilot (ADR-022), from Daivik's live test on 13 Dec. **Amends** ADR-016's counter matching rules (`backend/app/capture_flow.py`).

**Context.** On the live server, at Sri Sai Super Mart, three Auto mode payments went wrong:
- a Rs 50 payment whose words came 2 s later and didn't add up kept no bill;
- a Rs 50 payment whose words came 46 s later, past the 30 s window, got nothing, and the owner saw nothing;
- the next payment, Rs 30, took those leftover words and was flagged with the wrong customer's items.

**Decision.**
1. A payment waits **90 s** for late words, not 30 s. 90 s covers the 46 s seen live, and equals the 90 s idle split, so late words stay in one counter session. A match after 30 s is a confirm question, never a silent save, because by then the words may be the next customer's.
2. A payment's words are those heard after the previous payment and before the next one, within the 120 s / 90 s windows.
3. A flagged Auto bill holds the heard lines it was checked against: the owner fixes it in Bills. Late words that don't add up flag a waiting payment at once. A payment still waiting when the next one arrives gets an empty flagged bill. No new status or migration: `flagged` with `mismatch` or `empty`.
4. Only an exact match by the very next payment takes a flagged bill's lines back (B spoke inside A's window, then paid), and the owner confirms it.
5. Manual mode with `payment_id` takes over an untouched flagged Auto bill: same bill row, no 409.
6. A flagged bill emits `sale.updated`. `sale.saved` is sent when a bill is first settled.

**Consequences.**
- The Android counter still uses 30 s (`CounterRules.WORDS_AFTER_PAYMENT_MS` and the "next 30 seconds" strings). It should follow 90 s (task 35's area).
- A payment that hears nothing and is the last of the day stays `waiting` until the next payment arrives. The phone already shows it as "nothing heard, use Manual".

## ADR-044: The counter parser waits for the bigger NIM model; accuracy over speed (task 36)
**Status.** Decided on 14 Dec 2026: the model from the coordinator's measured comparison, the 4 s timeout by Daivik ("accuracy over speed; fine waiting 3 to 4 s, no wrong bills or quantities"). **Amends** the p14 model choice and ADR-043 (a payment's first check).

**Context.** The old default, `nvidia/nemotron-3.5-bolt-e4b`, answers HTTP 400 "DEGRADED function cannot be invoked" since the evening of 13 Dec, so the live server parsed with rules only. The larger `nvidia/nemotron-3.5-super-vl-120b-a12b` is a reasoning model: without `enable_thinking: false` it spends its token budget thinking and returns no content.

**Decision.**
1. Default `STOCKBRIDGE_MODEL` is `nvidia/nemotron-3.5-super-vl-120b-a12b`. Every NIM call sends `chat_template_kwargs: {enable_thinking: false}` (`LLM_THINKING_OFF`, on by default); a model that answers 400 naming that field is asked once more without it, inside the same deadline.
2. `LLM_TIMEOUT_S` is 4.0 s (was 2.0). Late or failed: the rule parser's lines, as before.
3. A UPI payment that arrives while words heard before it are still being parsed waits for their lines (at most the timeout plus 2 s, never over 15 s), so it is checked against what the model read. Words that began after the payment arrived are not waited for and are not in its first check. Kept in memory: the API runs one worker (`backend/Dockerfile`).
4. Rules stay first. The model may give a count only if that count was said (whole number spans, not "Rs 10", "one second" or "de do"), never a count the rules gave another item, and may correct a count the rules tied after the item ("Maggi three, sorry four"). A line only the model found needs a word that could name something ("one packets" is dropped).

**Evidence** (synthetic, 300 seeded conversations, `backend/evals/results/REPORT.md`, measured 14 Dec at the 4 s deadline): UPI bills saved correct 216 of 224 (rules alone 206), wrong without warning 0 (rules 0), flagged for the owner 8 (rules 18); without the checksum 46 would be wrong; English only 224 of 232 correct, 0 wrong without warning, 8 flagged. Model latency p50 1.1 s, p95 1.9 s from Daivik's Mac; none over 4 s.

**Consequences.**
- A sale can take up to about 6 s to bill when the model is slow; the phone's "Waiting" state already covers that.
- If the API ever runs more than one worker, the wait in point 3 must move to the database (a row per parse in flight).

## ADR p69: Two customers, same-price items: baskets, never a pick (19 Dec 2026)

**Context.** Two customers ask for same-price items (say five ₹10 items), then pay ₹30 and ₹20. Several sets of items add up to ₹30, so the first bill was flagged, and a flagged bill keeps every line it was checked against (task 36). The ₹20 payment then found nothing and was flagged too. The 18-item real-MRP catalogue and the pause/utterance grouping of #114 make such ties rarer, but ₹10 items repeat at real MRPs, so ties still happen.

**Decision.**
1. When more than one set of lines fits the payment equally well (any window of whole utterances or pause clusters, or any subset when there are none), the bill asks a `split` question: each way is a whole basket for the owner's one tap, words said first on the left. Never a silent pick. More than 4 ways stays flagged.
2. A window that leaves out more utterances is no longer a lower rank than one that leaves out fewer: "do lays" + Kurkure and Kurkure + Parle-G + Dairy Milk are both ₹30, and neither is more likely.
3. The next payment, if its own words don't fit, is tried against what each of the waiting baskets leaves. When the rest adds up exactly, it shows the same baskets in the same order (the rest of each), and one tap on either bill settles both. When only one way works for both amounts, each bill is a yes/no.
4. The answer is `item_id: basket:<n>`, so the API body and the app's existing basket picker (Chosen → SaleAnswer) carry it unchanged.

**Evidence.** `tests/test_two_customers.py`: on main the ₹30/₹20 case over five ₹10 items leaves both bills flagged; here one tap saves both. The published capture eval (224 UPI bills) is unchanged: 206 saved correct, 0 wrong without warning, 18 flagged.

**Consequences.** The app needs the new APK to draw `split` baskets; an older app shows such a bill as waiting with no question (fix in Bills on the new APK). A tap on one bill can save the paired bill without its own tap: its items are exactly what is left and add up to its payment.

## ADR p73: Pack thumbnails for the 13 live catalogue extras (19 Dec 2026)

**Context.** PR `#132` (`p70-live-catalogue`) promotes 13 additional real-MRP items to active in the live demo catalogue (31 total). `packPhoto()` in `android/feature/counter/.../Chits.kt` only mapped the original 18 items, returning `null` for the new 13 across counter chits, manual entry, stock, offers, and reorder screens.

**Decision.** Add 13 transparent `192×192` RGBA WebP drawables matching the existing packshot format (`drawable-nodpi/pack_*.webp`, 5–10 KB each), wire all 13 in `packPhoto()`, and guard coverage with `PackPhotoTest`. Ten packshots are clean studio-style renders isolated from white backgrounds; three (`parachute_100`, `vim_bar_10`, `harpic_500`) are resized transparent cutouts from public retailer product listings (BigBasket, single-pack crop for Vim bar).

**Consequences.** Zero backend or API contract changes, and safe to merge before or after `#132`. Requires a Shop APK rebuild from approved `main` to display on device.

## ADR p75: Manual stock intake requires an owner-confirmed receipt

**Status.** Proposed. The feature is off by default (`MANUAL_STOCK_INTAKE_ENABLED=false`).

**Context.** A stock count sets the number already on the shelf. Receiving goods adds packs. The printed MRP identifies the pack used by Counter, and the shop’s purchase cost can differ from the distributor’s landed cost.

**Decision.** Stock → Add stock opens a draft for one existing catalogue pack and one manufacturer batch. The draft has received quantity, printed MRP, purchase cost per pack, batch code and expiry. The owner can edit the review before submitting. The server requires an active pack with the same printed MRP, rejects expired stock or conflicting batch dates, and uses the existing route write transaction to add units, record the receipt and publish a stock update. The receipt’s purchase cost stays out of catalogue reads, stock events and the route twin. The confirmation key is kept with the receipt so a retry can recover it after API idempotency records expire.

**Consequences.** Owners can add a new batch or top up an existing one. New catalogue packs remain a distributor task. An older server returns 404 on the capability check, which hides the Stock action. To enable the feature, the approved release needs the database migration, API and Shop APK. The manual form and its confirmation are online.

## ADR p76: Excel uploads are drafts until the owner confirms the workbook

**Status.** Proposed on top of ADR p75. Uses the same default-off stock intake flag.

**Decision.** Read the first sheet from the `docs/field/stock-intake-template.xlsx` format. Use one row per pack and batch, with MRP and purchase cost in rupees. Accept up to 100 rows under 512 KB. Leave formula and error cells blank for the owner to fill. The Shop app uses the manual intake fields to edit each draft row. Confirm the reviewed set in one route transaction with one stable confirmation key. Any rejected row rolls back the entire confirmation.

**Consequences.** No migration. Stock only changes after confirmation. Rows that cannot be matched to a catalogue pack stay editable and need the owner's input.

## ADR p78: In-app voice note stock intake stays separate from Counter and defaults off

**Status.** Proposed. Behind `VOICE_STOCK_INTAKE_ENABLED=false` (in addition to `MANUAL_STOCK_INTAKE_ENABLED=false`).

**Context.** Owners receiving goods often speak Hindi, English, or mixed notes with cases, batch codes, printed MRP, purchase cost, and expiry. Feeding those phrases into the Counter/UPI capture pipeline would risk mixing inventory intake with live customer bills.

**Decision.** Add a separate deterministic parser (`backend/capture/stock_voice.py`) and endpoints (`GET /v1/shops/{shop_id}/stock-intake/voice`, `POST /v1/shops/{shop_id}/stock-intake/voice/parse`) requiring owner scope and live `microphone` consent. Parsing writes no stock, stores no audio, and logs no transcripts. Ambiguous packs return candidate lists, case quantities stay blocked until `units_per_case` is provided, and partial expiry hints (month/year only) stay blocked instead of inferring a day or shelf life. Android reuses the one-shot on-device `HoldToTalkEngine` inside Stock → + Add stock, triggered only on explicit owner tap, and confirms each edited draft row atomically via `#137`'s idempotent `POST /stock-intake`.

**Consequences.** Zero risk to the live Counter/UPI flow or Sunday demo when flags stay off. Manual stock intake remains usable if recognition or parsing fails. Pilot testing on device with live mic capture and Hindi/English phrasing is required before enabling.

## ADR p79: Purchase bill photo intake keeps ordered qty, discounts, and duplicate checks explicit

**Status.** Proposed. Behind `BILL_PHOTO_STOCK_INTAKE_ENABLED=false` (in addition to `MANUAL_STOCK_INTAKE_ENABLED=false`).

**Context.** Distributor invoices often mix ordered quantities, gross purchase rates, percentage or rupee discounts, printed MRP, and missing batch/expiry columns. Re-uploading the same invoice risks double-counting stock, and storing raw bill images or supplier identifiers adds unnecessary privacy risk.

**Decision.** Add separate `backend/capture/bill_photo.py` and `backend/app/api/stock_intake_bill_photo.py` endpoints. Uploaded PNG/JPEG/WebP images (<= 5 MiB, magic-byte verified) are decoded strictly in memory and dropped immediately. Optional vision extraction falls back cleanly to `ocr_status="unavailable"` when no key is configured or extraction fails. Invoice quantity is stored as `ordered_qty` and leaves `received_qty` blank and blocked until the owner confirms what arrived. Discounts stay distinct from printed MRP and gross cost, with private `net_cost_paise` sent on confirmation. Duplicate detection stores only a salted per-shop SHA-256 invoice reference hash in `audit_event` (`stock.invoice_confirmed`) and blocks confirmation until the owner explicitly reviews the duplicate.

**Consequences.** Zero schema migrations and zero risk to Sunday's demo while flags remain off. Manual stock intake continues to work if bill photo extraction is unavailable or fails. Live camera capture and vision accuracy require pilot testing on real (consented, redacted) invoices before enabling.

## ADR p80: WhatsApp voice and media start with Android Share/Open-in; #129 stays outbound-only

**Status.** Proposed. Zero backend/contract changes and zero effect on the live demo or `#129`.

**Context.** Owners frequently receive distributor bills or voice notes on WhatsApp. Inspection of PR `#129` (`p67-whatsapp-bridge`, `whatsapp-bridge/index.mjs` lines 75–76) confirms it implements only outbound `GET /status` and `POST /send`, with no `messages.upsert` or inbound webhook handler. It uses an unofficial library and is reserved for spare-SIM testing, off on the live demo.

**Decision.** Implement WhatsApp voice and media intake first via Android's native `ACTION_SEND` Share/Open-in flow for `image/*` and `audio/*` (including WhatsApp `audio/ogg; codecs=opus` voice notes). Attachments are read with bounded in-memory buffers (`<= 5 MiB` image, `<= 10 MiB` audio), validated by MIME type, deduplicated per session via SHA-256 hash to warn on repeated shares, and never persisted to disk or logged. Routing is restricted to signed-in `shop_owner` accounts after onboarding and lands on Stock → + Add stock, where the owner confirms through the same in-app draft flow.

**Consequences.** Safe for the existing release with zero new background listeners, zero sender-ID storage, and zero dependency on `#129`. Any future inbound WhatsApp automation requires separate approval from Daivik, spare-SIM isolation, verified sender-to-shop binding, server-side message-ID dedupe, and explicit in-app confirmation before writing stock.

## ADR p81: Opt-in WhatsApp login OTP routes to `WHATSAPP_DEMO_TO` with `DEMO_OTP` fallback (19 Dec 2026)

**Status.** Proposed. Behind `WHATSAPP_OTP_ENABLED=false` (default off).

**Context.** Seeded demo accounts use synthetic phone numbers rather than real WhatsApp numbers, and both Android apps and the dashboard share `/v1/auth/otp/request` and `/v1/auth/otp/verify`.

**Decision.** When `DEMO_MODE=true`, `WHATSAPP_OTP_ENABLED=true`, `WHATSAPP_DEMO_TO` is set, and the WhatsApp bridge is live, `/v1/auth/otp/request` generates a random 6-digit single-use OTP (5-min TTL), stores only its HMAC-SHA256 digest in memory (keyed by `JWT_SECRET`, pruned on read/write, never logged), sends it to `WHATSAPP_DEMO_TO` via `BridgeWhatsAppSender`, and returns `simulated=false, label="WhatsApp OTP"`. `/v1/auth/otp/verify` consumes a matching WhatsApp OTP once, while keeping `DEMO_OTP` accepted in demo mode as a fallback.

**Consequences.** Zero API contract changes, zero migrations, and zero APK rebuilds. Login can never lock out the jury demo if the local bridge or tunnel drops. Unregistered phones receive the exact same response shape as registered phones.

## ADR p82: Inbound WhatsApp bill photos create draft replies only (19 Dec 2026)

**Status.** Proposed. Behind `WHATSAPP_INBOUND_ENABLED=false` (backend) and `INBOUND_ENABLED=false` (bridge).

**Context.** Shopkeepers often receive distributor purchase bills on WhatsApp and want to forward them straight to the Stockbridge WhatsApp number without leaving WhatsApp. Silently writing stock from an unreviewed photo risks wrong quantities, inferred expiry dates, duplicate invoices, and leaked purchase costs.

**Decision.** Add an opt-in inbound image listener to `whatsapp-bridge/` (restricted to `ALLOW_TO` senders, ignoring groups/broadcasts/`fromMe`/stale messages, supporting `@lid` via `remoteJidAlt`, bounded `message.key.id` dedupe, in-memory media download `<= 5 MiB`). It posts to `POST /v1/inbound/whatsapp/bill`, authenticated strictly by `WHATSAPP_BRIDGE_TOKEN` (constant-time compare). The backend reuses `capture/bill_photo.py` (`extract_invoice_with_vision` in memory) and checks the salted per-shop duplicate-invoice hash, returning a concise WhatsApp summary labelled `DRAFT ONLY, no stock added yet` with explicit missing/partial expiry warnings. Owners still review and confirm in Stockbridge (`Stock -> + Add stock`).

**Consequences.** Zero schema migrations and zero risk to live stock or Sunday's demo while flags remain off. No images, phone numbers, or raw bill text are stored or logged. Production use still requires the official WhatsApp Business Cloud API webhook instead of the unofficial demo bridge.

## ADR p83: In-memory OCR fallback for bill photos when direct vision fails (19 Dec 2026)

**Status.** Accepted for demo stability (no API contract or schema changes).

**Context.** Live testing on 19 Dec showed the configured LLM endpoint accepts plain text (`HTTP 200`) but returns `HTTP 503` on image inputs due to upstream content-safety screening being temporarily unavailable.

**Decision.** Install `tesseract-ocr` in the API container and run `ocr_image_bytes()` strictly in memory (grayscale + upscale via Pillow, piped over `stdin`/`stdout` with zero temp files) whenever direct vision extraction returns `None` or zero rows. Extracted OCR text is parsed by the working plain-text LLM (`llm.chat_json`) and falls back further to deterministic `parse_invoice_text()` rules.

**Consequences.** Bill-photo drafts work reliably even during upstream vision outages, with no extra API keys or persistent files. Missing or ambiguous batch/expiry fields remain blocked for explicit owner confirmation.

## ADR p84: Optional bill-photo vision with catalogue matching after transcription (20 Dec 2026)

**Status.** Proposed. Enable only by setting both `BILL_PHOTO_GROQ_API_KEY` and `BILL_PHOTO_GROQ_MODEL` in the API process environment. Store the key in the deployment secret configuration.

**Context.** Catalogue prices in the extraction prompt can be repeated as invoice prices. A handwritten bill also exposed swapped quantities and prices, and a synthetic printed test exposed an inferred day on a month-only expiry.

**Decision.** The optional [vision endpoint](https://console.groq.com/docs/vision) receives the bill image without the catalogue and transcribes item names and labeled fields. Existing deterministic invoice rules parse those fields. The local catalogue matches the product name and can use an explicitly printed MRP to distinguish pack options. An unlabeled rupee amount leaves MRP and cost blank. On vision failure or no rows, in-memory OCR still feeds text parsing and then the deterministic fallback.

**Consequences.** The default vision path, counter, speech, API contract, and stock confirmation behavior retain their existing configuration. Handwriting can still leave fields unreadable. Review and confirm quantities received before entering stock.

## ADR p85: Opt-in WhatsApp help and shop stock (20 Dec 2026)

**Status.** Proposed. The bridge uses `HELP_ENABLED` and the API uses `WHATSAPP_HELP_ENABLED`, both default off.

**Decision.** Accept allow-listed direct text messages through the existing authenticated bridge. General help uses the configured provider with a fixed help response if unavailable. Stock queries resolve the sender to an active shop-owner account and its current single shop scope, then read lots only for that shop and distributor. No demo-shop fallback is used. No stock changes are made.

**Consequences.** A WhatsApp number must match an active owner account with exactly one shop scope. Multi-shop owners need an explicit selection flow before they can use stock lookup. Live use requires configuring the bridge and API settings and checking the linked device.

## ADR p90: Opt-in autonomous WhatsApp stock writes and history log (20 Dec 2026)

**Status.** Proposed. Gated behind `WHATSAPP_WRITE_ENABLED=false` (API) and `WRITE_ENABLED=false` (bridge), both default off.

**Context.** The WhatsApp channel could draft bill photos and answer help/stock lookups, but shop owners still had to open the app to confirm additions and lacked a unified log of WhatsApp actions.

**Decision.** Add a tenant-scoped, RLS-protected `whatsapp_activity` table (migration `0016`) keyed uniquely by `(shop_id, message_id)` and `(shop_id, short_code)`. `POST /v1/inbound/whatsapp/action` supports `ADD` (reusing `parse_stock_voice`, zero stock written), `EDIT`, `CONFIRM`/`YES` (reusing `receive_row` atomically after requiring all fields including explicit expiry), `CANCEL`/`NO`, and `HISTORY` strictly for verified single-shop `shop_owner` accounts with no demo fallback. `GET /v1/shops/{shop_id}/whatsapp-history` exposes the shop-scoped timeline (keeping purchase costs private to the owner). Tighten `whatsapp_help.py` stock-lookup matching so how-to questions stay on the help assistant.

**Consequences.** Sunday's frozen demo stays unaffected while flags remain off. Enabling writes in production requires applying migration `0016`, binding real owner phones to single-shop `app_user` accounts, and toggling both flags. The Shop app history screen can consume the new endpoints in a follow-up PR.

## ADR p101: Unambiguous stock-intake prices (20 Dec 2026)

**Status.** Proposed.

**Context.** A malformed thousands group such as `1,00` could become ₹1.00 on a stock receipt.

**Decision.** Stock-intake price fields accept a period before paise and commas in valid Indian or international thousands groups. Invalid grouping leaves the draft open for correction. A confirmed route change or rolled-back write leaves the draft editable. An uncertain write keeps its original retry key.

## ADR p105: Generic spoken chips aliases in the Counter (20 Dec 2026)

**Decision.** Build the aliases from active catalogue packs that name chips or are Lay’s. Match them locally and preserve pack candidates for the checksum and owner picker. A brand followed or preceded by the generic term retains the branded candidates. Keep the spoken count and use any explicitly stated price to narrow the candidates.

## ADR p106: Generic Hindi names retain the full pack family (20 Dec 2026)

**Decision.** For the generic Hindi Maggi and Parle-G phrases, combine the active catalogue’s Hindi and Romanized pack matches. Match longer aliases first and keep the existing price filters. This works for stored catalogue rows without requiring a seed reset.

## ADR p118: WhatsApp draft confirmation and bridge failures (20 Dec 2026)

**Decision.** Keep stock writes behind owner commands and serialize actions per shop after releasing the database connection. Reject mismatched or expired stock through the existing receipt validation. Record the first confirmed row's invoice hash so a resubmitted invoice can be reviewed in the app without creating another WhatsApp draft. Keep the image OCR and help calls outside database transactions. The bridge gives a short recovery reply on downstream errors and only accepts direct messages from allow-listed senders.
