# Backend

FastAPI + SQLModel on Postgres (Supabase in Mumbai), Alembic migrations, OR-Tools planner, the route twin and the
agent. Python 3.12 with [uv](https://docs.astral.sh/uv/). Run everything from this folder.

## Set up

```bash
cp .env.example .env      # then fill in DATABASE_URL and JWT_SECRET (the comments say which Supabase string)
uv sync
uv run alembic upgrade head
uv run python -m app.seed.load            # the Patiala demo route (synthetic); add --today 2026-12-12 to pin the day
DEMO_MODE=true uv run uvicorn app.main:app --reload --port 8000
```

Docs: http://localhost:8000/docs. Sign in with a seeded phone (for example `+919000000001`, the distributor admin)
and the **simulated** OTP `123456` (demo mode only).

| Seeded user | Phone | Role |
|---|---|---|
| Rakesh Gupta | +919000000001 | distributor_admin |
| Neha Malhotra | +919000000002 | accountant |
| Gurpreet Singh | +919000000003 | delivery_partner (Patiala Route 4) |
| Amandeep Kaur | +919000000004 | helper, JanAI Café (Dhillon, Goyal) |
| Owners of the 10 shops | +919000000101 … 110 | shop_owner (Sharma 101, Bansal 102, School Road 103, … Goyal 110) |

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

Without `TEST_DATABASE_URL` the 17 pure-core tests run and the 63 database tests are skipped. CI runs all 80 on a
`postgres:17` service container (Supabase runs 17). Suites:

| File | What it proves |
|---|---|
| `test_migrations.py` | upgrade → `alembic check` → downgrade → upgrade; RLS on every table; composite keys block cross-tenant rows |
| `test_auth.py` | simulated OTP, bad and expired tokens; role, status and scope come from the database, not the token |
| `test_privacy.py` | Bansal can't read Sharma's sales, stock or consents by any route (ids, guesses, cursors, writes); per-role field checks |
| `test_tenancy.py` | a second distributor with the same slugs sees nothing of the first; the tenant guard filters an unfiltered query |
| `test_api.py` | every endpoint, the import, idempotent retries, stock counts applied or flagged, outbox events, demo reset |
| `test_seed_twin.py` | the seed, and the twin loaded from the database tells the prototype's story (₹5,018 at risk) |

## How the pieces fit

- **Tenancy.** Every tenant table has `distributor_id`, and child rows use composite foreign keys, so a row can't
  point at another distributor's row. Each request's session is bound to the caller's distributor, and
  `app/db.py` adds the filter to every ORM query. Scope (which shops or routes) comes from `user_scope` on every
  request. Anything outside it is 404.
- **Supabase lock-down.** The migration turns on row-level security with no policies on every table and revokes
  `anon`/`authenticated`, so Supabase's Data API exposes nothing. The API connects as the table owner.
- **Writes that touch stock** go through `app/writes.py:route_write`: per-route lock, `SELECT … FOR UPDATE` on the
  route, the change, outbox `event` rows with the next `route.event_seq`, the idempotent response, one commit.
  Prompt 13 plugs the WebSocket hub into `app.state.publish`.
- **New tables** in later migrations must also `ENABLE ROW LEVEL SECURITY` and revoke `anon`/`authenticated`, as
  `0001` does; `test_rls_on_every_table` catches a table that doesn't.
- **The twin** stays pure (`twin/twin.py`); `twin/store.py` loads it from the database and writes stock back.

## Simulated Tally/Busy import

`POST /v1/shops/{shop_id}/imports/tally` with a CSV file (`multipart/form-data`, field `file`, UTF-8, at most 500 rows
and 256 KB). Responses say `"simulated": true, "label": "Simulated import"`.

```csv
item_id,batch_code,expiry_on,mfg_on,qty
horlicks_500,B2307,2027-01-22,,3
amul_butter_100,AB1201,2027-05-01,2026-11-01,6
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
