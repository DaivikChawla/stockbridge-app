# Backend

FastAPI + SQLModel on Postgres (Supabase in Mumbai), Alembic migrations, OR-Tools planner, the route twin and the
agent. Python 3.12 with [uv](https://docs.astral.sh/uv/). Run everything from this folder.

## Set up

```bash
cp .env.example .env      # then fill in DATABASE_URL and JWT_SECRET (the comments say which Supabase string)
uv sync
uv run alembic upgrade head
uv run python -m app.seed.load            # the Bengaluru demo route (synthetic); add --today 2026-12-12 to pin the day
DEMO_MODE=true uv run uvicorn app.main:app --reload --port 8000
```

Docs: http://localhost:8000/docs. Sign in with a seeded phone (for example `+919000000001`, the distributor admin)
and the **simulated** OTP `123456` (demo mode only).

| Seeded user | Phone | Role |
|---|---|---|
| Nanda Kumar | +919000000001 | distributor_admin |
| Priya Nair | +919000000002 | accountant |
| Imran Pasha | +919000000003 | delivery_partner (Route 4, Jayanagar to JP Nagar) |
| Shalini M | +919000000004 | helper, JanAI Café (Balaji, Brindavan) |
| Owners of the 10 shops | +919000000101 … 110 | shop_owner (Sri Sai 101, Manjunatha 102, New Hira 103, … Brindavan 110) |

All of it is synthetic. The numbers are not real people's.

## Local Postgres (for development and the database tests)

Pick one. The tests never use Supabase, and refuse to run if `TEST_DATABASE_URL` points at it: they truncate every table.

- **Homebrew** (macOS, no Docker):
  ```bash
  brew install postgresql@16 && brew services start postgresql@16
  /opt/homebrew/opt/postgresql@16/bin/createdb stockbridge_test
  export TEST_DATABASE_URL=postgresql://localhost/stockbridge_test
  ```
- **Docker**:
  ```bash
  docker run -d --name sb-pg -e POSTGRES_PASSWORD=pg -p 5432:5432 postgres:16
  docker exec sb-pg createdb -U postgres stockbridge_test
  export TEST_DATABASE_URL=postgresql://postgres:pg@localhost:5432/stockbridge_test
  ```
- **Supabase CLI** (runs a full local Supabase in Docker):
  ```bash
  supabase init && supabase start          # prints the local DB URL, usually port 54322
  export TEST_DATABASE_URL=postgresql://postgres:postgres@127.0.0.1:54322/postgres
  ```

To develop against a local database instead of Supabase, put the same kind of URL in `DATABASE_URL`.

## Tests and gates

```bash
uv run ruff check . && uv run pytest -q
```

Without `TEST_DATABASE_URL` the 30 pure tests run and the 86 database tests are skipped. CI runs all 116 on a
`postgres:17` service container (Supabase runs 17). Suites:

| File | What it proves |
|---|---|
| `test_migrations.py` | upgrade → `alembic check` → downgrade → upgrade; RLS on every table; composite keys block cross-tenant rows |
| `test_auth.py` | simulated OTP, bad and expired tokens; role, status and scope come from the database, not the token |
| `test_privacy.py` | Manjunatha can't read Sri Sai's sales, stock or consents by any route (ids, guesses, cursors, writes); per-role field checks |
| `test_tenancy.py` | a second distributor with the same slugs sees nothing of the first; the tenant guard filters an unfiltered query |
| `test_api.py` | every endpoint, the import, idempotent retries, stock counts applied or flagged, outbox events, demo reset |
| `test_seed_twin.py` | the seed, and the twin loaded from the database tells the prototype's story (₹5,018 at risk) |
| `test_realtime.py` | a real server: who may open which stream; Manjunatha never gets Sri Sai's events, live or replayed; resume without gaps; `resync`; seq order under concurrent writes; eviction on scope change; SSE |
| `test_projection.py` | each audience's slice of every event type; drivers get allow-listed fields only; unknown types send nothing |
| `test_push.py` | device registration; a push reaches only the addressed shop's phones; data-only, ids and a deep link |
| `test_idempotency.py` | every write takes `Idempotency-Key`; retries and concurrent duplicates happen once; purge |

## How the pieces fit

- **Tenancy.** Every tenant table has `distributor_id`, and child rows use composite foreign keys, so a row can't
  point at another distributor's row. Each request's session is bound to the caller's distributor, and
  `app/db.py` adds the filter to every ORM query. Scope (which shops or routes) comes from `user_scope` on every
  request. Anything outside it is 404.
- **Supabase lock-down.** The migration turns on row-level security with no policies on every table and revokes
  `anon`/`authenticated`, so Supabase's Data API exposes nothing. The API connects as the table owner.
- **Writes that touch stock** go through `app/writes.py:route_write`: per-route lock, `SELECT … FOR UPDATE` on the
  route, the change, outbox `event` rows with the next `route.event_seq`, the idempotent response, one commit.
  After the commit, still under the lock, `app.state.publish` hands the events to the broker (live streams).
- **New tables** in later migrations must also `ENABLE ROW LEVEL SECURITY` and revoke `anon`/`authenticated`, as
  `0001` does; `test_rls_on_every_table` catches a table that doesn't.
- **The twin** stays pure (`twin/twin.py`); `twin/store.py` loads it from the database and writes stock back.

## Live updates (prompt 13)

Protocol and rules: `docs/ARCHITECTURE.md` §5 and ADR-015. Code: `app/realtime/`.

- **WebSocket** `/v1/ws/route/{route_id}` (dashboard; delivery app for the assigned driver) and
  `/v1/ws/shop/{shop_id}` (shop app). First message
  `{"type":"auth","token":"<jwt>","last_seq":<n or null>,"route_id":<the route_id from the last ready/ping>}`.
  You get the missed events, then `ready` (or `resync`: refetch), then live events and a `ping` every 15 s.
- **SSE** `/v1/routes/{route_id}/events/stream` (and `/v1/shops/{shop_id}/events/stream`) with the token in the
  `Authorization` header; resume with `Last-Event-ID`. **JSON** `/v1/routes/{route_id}/events?after_seq=`.
- **Watch events live** (demo and debugging), with the API running in demo mode:

  ```bash
  ../scripts/tail-events.sh --route 4a8f2310-56d1-525c-8600-0ec388a0bad6            # as the demo admin
  ../scripts/tail-events.sh --shop <shop_id> --phone <owner phone> --after 0     # a shop, from the start
  ```

- **Idempotency.** Every write takes `Idempotency-Key` (UUID). Same key and body → the first response again
  (`Idempotent-Replayed: true`); other body → 422; still running → 409. Kept 7 days; events 30 days.
- **FCM push** (`request.created`, `route.updated`, `sale.needs_answer`), data-only: ids and a deep link, never
  prices or sales. Off until a Firebase project exists. To turn it on:
  1. Firebase console → Project settings → Service accounts → Generate new private key. Save the JSON **outside the
     repo** (e.g. `~/.config/stockbridge/firebase-adminsdk.json`).
  2. `FCM_CREDENTIALS_FILE=<that path>` in `backend/.env`, restart the API.
  3. The apps register with `POST /v1/devices {"token", "app": "shop"|"delivery"}` after sign-in and
     `DELETE /v1/devices/{id}` on sign-out.

  Without it the log says `push skipped (FCM not configured)` and nothing else changes.

## Counter capture (prompt 14)

- **Auto mode, device text (free, the default):** the phone posts each on-device `SpeechRecognizer` final to `POST /v1/counter/{shop_id}/heard {text, utterance_id}`.
- **Auto mode, Sarvam:** the phone streams 16 kHz 16-bit mono PCM to `WS /v1/ws/speech/{shop_id}` (first message `{"type":"auth","token","locale"}`). The server streams to Sarvam `saaras:v4` (codemix, ≤ 50 catalogue keyterms) and sends back `transcript.partial`, `transcript.final`, `items.parsed`, or `fallback` (use device text). Needs `SARVAM_API_KEY`. **Audio is never stored**: frames are forwarded in memory and dropped; transcripts are not logged; lines keep only the matched words. With `SARVAM_DIARIZATION=true`, Sarvam labels each word's speaker, and a final with two voices becomes one utterance per voice, so two customers who speak without a pause stay apart in the payment checksum (the shop owner's voice is a voice too). Without labels nothing changes.
- **The bill:** the UPI listener posts `POST /v1/payments/notification {shop_id, amount_paise, upi_app, posted_at, notification_hash}`. The amount is the checksum over the lines heard in the last 120 s: `saved`, `needs_answer` (answer at `POST /v1/sales/{id}/answer`), `flagged`, or `waiting` (nothing heard; show Manual mode). Rules: `app/capture_flow.py`, ADR-016.
- **Manual mode:** `POST /v1/sales {shop_id, items | text, paid_paise, payment_source}`; cash needs `owner_confirmed`.
- **Parsing:** NIM with constrained JSON when `NVIDIA_API_KEY` is set (2 s timeout), else the rule parser. Every fallback writes an `agent.step` event.
- **Latency:** every response has `timings_ms`, and the log has one `capture.latency` line per stage set (no words or amounts). Live check: `docs/reviews/2026-11-27-p14-live-check.md`.
- **UPI parser** (server copy, for tests): `capture/upi.py`; fixtures in `tests/test_capture_parse.py` are synthetic until real samples are collected.

## The agent (prompt 15)

- **Run it:** `POST /v1/routes/{route_id}/agent-cycles` (admin) queues a cycle; the worker in the API process claims it within 2 s. Progress arrives as `agent.step` events on the route stream; `GET /v1/agent-cycles/{id}` has the rounds, moves, requests and the trace. For a demo, `POST /v1/routes/{route_id}/agent/tick` runs the worker at once (with `{"now": …}` in demo mode to jump the clock for reminders and expiry).
- **Owners:** `GET /v1/shops/{shop_id}/requests` is the inbox; `POST /v1/requests/{id}/answer {accepted_qty}` (0 = no, all = yes, between = "only N"). Only the shop's owner answers.
- **Memory:** `GET /v1/shops/{shop_id}/memory`, `DELETE /v1/shop-memory/{id}` (the owner or the admin).
- **Recovery:** reminders after 4 h, a WhatsApp fallback after 8 h (**Simulated**: nothing leaves the server), expiry at the start of the van day; `POST /v1/stops/{stop_id}/fail {reason}` from the delivery app.
- **Route plan:** `GET /v1/routes/{route_id}/plan`. **Audit log:** `GET /v1/audit-events`.
- **Documents:** `GET /v1/documents`, `GET /v1/documents/{id}/pdf` (draft PDF with GST fields), `POST /v1/documents/{id}/approve-export` (accountant only; **Simulated** Tally export). GST values are indicative: `docs_gen/gst.py`.
- **Reorder:** `POST /v1/shops/{shop_id}/reorder-suggestions`, `POST /v1/reorder-suggestions/{id}/send {lines}`; the office reads `GET /v1/routes/{route_id}/reorders`.
- **Khata:** `GET/POST /v1/shops/{shop_id}/khata`, `POST /v1/shops/{shop_id}/khata/heard {text}` ("Sharma ji 120 udhaar"). Never visible to the distributor.
- Rules: `app/agent/service.py` (rows), `agent/rules.py`, `agent/reorder.py`, `agent/khata.py` (pure). ADR-017.

## Owner messages and voice (prompt 16)

- **Text:** `GET /v1/requests/{id}/message?locale=hi` and `GET /v1/sales/{id}/message` render `messaging/templates.json` for the current state (default: the caller's language). Hindi needs native review; all wording needs brand review.
- **Questions:** `POST /v1/requests/{id}/ask {question, locale?, history?}` → `{answer, answered_by}`. Lyzr if `LYZR_API_KEY` and `LYZR_AGENT_ID` are set (create an agent in Lyzr Agent Studio; our prompt and guardrails travel in each message, so its own instructions can stay short), else the NIM model, else a template. 10 questions a minute per user.
- **Listen:** `GET /v1/requests/{id}/audio`, `GET /v1/sales/{id}/audio` return WAV from Sarvam Bulbul, cached in `TTS_CACHE_DIR` (default `backend/.cache/tts`, git-ignored). 503 `tts_unavailable` without `SARVAM_API_KEY`. Six live calls a minute per user; cache hits are free.
- **WhatsApp:** simulated (`messaging/whatsapp.py`); the would-be text is in `GET /v1/audit-events?action=message.whatsapp_simulated`.

## Simulated Tally/Busy import

`POST /v1/shops/{shop_id}/imports/tally` with a CSV file (`multipart/form-data`, field `file`, UTF-8, at most 500 rows
and 256 KB). Responses say `"simulated": true, "label": "Simulated import"`.

```csv
item_id,batch_code,expiry_on,mfg_on,qty
horlicks_500,B2307,2027-01-22,,3
kissan_jam_200,KJ1201,2027-05-01,2026-11-01,6
```

- `item_id` must be in the distributor's catalogue; dates are `YYYY-MM-DD`; `mfg_on` may be empty; `qty` is 1 to 100000.
- A known batch keeps its dates. A row that gives it other dates is an error, so one shop's file can't change
  another shop's expiry.
- All or nothing: any error returns 422 with every row error, and nothing is written.
- Re-importing a batch the shop already holds tops up that lot.
- Who can: the distributor admin, or a JanAI Café helper assigned to the shop. Send an `Idempotency-Key` to make
  retries safe.

## Contract

`openapi.json` is generated from the app. After any API change:

```bash
../scripts/gen-api-clients.sh    # openapi.json, web/src/lib/api/schema.d.ts, android/core/model/.../ApiModels.kt
```

CI fails if any of the three is stale. `openapi.draft.yaml` keeps the design of endpoints later prompts build
(sales writes, agent, deliveries, documents); it is deleted when the generated contract covers them.
