# PERF: backend timings (task 32, 11 Dec 2026)

**These are local numbers on synthetic data, not production numbers.** The API, the database and the client ran on one
laptop, so there is no network in them. Nothing here was measured on Azure, Supabase or a phone.

| Target | Local result |
|---|---|
| App and dashboard endpoints: p95 under 300 ms | Met: the slowest p95 is 180.0 ms (`POST /demo/reset`); the slowest one a phone calls is 72.5 ms |
| Plan solve under 2 s | Met: 40 solves, the slowest 46 ms, p95 4 ms |
| Run agent to "owners asked" (detect, refuse, plan, write, notify) | slowest 126 ms over 20 cycles |

## Method
- `backend/evals/perf_local.py`, run twice; each cell below is the **worse** of the two runs.
- MacBook (Apple M2, 8 GB), macOS, Python 3.12.15, Postgres 16.2 on the same machine, one API worker as in production.
  The laptop was in normal use (load average 3 to 4), so some single slow calls are other programs.
- The demo seed: 10 shops on the route, 24 lots, 171 bills. A real route has more bills, so list endpoints will be slower.
- One client, one request at a time, 3 warm-up calls, then n timed calls. This is not a load test.
- No keys set: no language model, speech or push call is in these numbers. The model has its own 2 s limit, then the rules.
- Statements are counted by a hook that exists only in the script. The pool's ping, BEGIN and COMMIT are not counted.
- Solve time is the planner's own `solve_ms` from the trace (OR-Tools CP-SAT), in ten full demo cycles per run, answered as
  in DEMO_SCRIPT, so each has a re-plan. The slowest solve is the first one after the process starts.

## Every endpoint the apps and the dashboard call
Times in ms. "SQL" is the median number of statements per request.

| Endpoint | As | n | p50 | p95 | max | SQL |
|---|---|---|---|---|---|---|
| `POST /demo/reset` | admin | 10 | 112.7 | 180.0 | 180.0 | 55 |
| `POST /stops/{id}/owner-answer` | owner | 7 | 18.5 | 72.5 | 72.5 | 30 (max 36) |
| `POST /stops/{id}/count` | driver | 7 | 12.8 | 66.5 | 66.5 | 21 |
| `POST /demo/requests/{id}/answer` | admin | 110 | 18.9 | 49.0 | 80.5 | 25 (max 70) |
| `GET /routes/{id}/twin` | admin | 100 | 14.9 | 16.2 | 65.2 | 11 |
| `POST /payments/notification (saves the bill)` | owner | 100 | 12.0 | 14.6 | 70.8 | 28 |
| `POST /routes/{id}/what-if` | admin | 30 | 12.9 | 13.8 | 58.7 | 15 |
| `POST /counter/{id}/heard (rule parser)` | owner | 100 | 10.5 | 13.1 | 63.5 | 19 |
| `POST /shops/{id}/reorder-suggestions` | owner | 30 | 8.5 | 11.6 | 68.4 | 14 |
| `POST /sales` | owner | 100 | 8.6 | 10.9 | 77.6 | 18 |
| `POST /routes/{id}/agent-cycles` | admin | 10 | 6.6 | 9.3 | 9.3 | 12 |
| `GET /shops/{id}/weekly-report` | owner | 100 | 7.5 | 8.8 | 12.4 | 13 |
| `GET /documents/{id}/pdf` | admin | 100 | 7.3 | 8.1 | 9.2 | 7 |
| `GET /shops/{id}/stock` | owner | 100 | 7.2 | 7.9 | 8.2 | 11 |
| `GET /sales` | owner | 100 | 6.2 | 7.3 | 53.7 | 8 |
| `GET /agent-cycles/{id}` | admin | 100 | 6.5 | 7.1 | 8.0 | 11 |
| `GET /routes/{id}/delivery-plan` | driver | 100 | 6.0 | 6.3 | 6.8 | 11 |
| `GET /routes/{id}/plan` | admin | 100 | 5.5 | 5.8 | 6.4 | 11 |
| `GET /shops/{id}/requests?status=all` | owner | 100 | 4.8 | 5.2 | 5.9 | 9 |
| `GET /shops/{id}/top-items` | owner | 100 | 4.2 | 5.0 | 55.9 | 5 |
| `GET /requests/{id}` | owner | 100 | 4.3 | 4.5 | 5.1 | 9 |
| `GET /shops/{id}/deliveries` | owner | 100 | 3.3 | 4.5 | 5.4 | 5 |
| `GET /sales/{id}` | owner | 100 | 4.2 | 4.4 | 4.6 | 9 |
| `GET /shops/{id}/events` | owner | 100 | 3.2 | 4.3 | 6.1 | 5 |
| `GET /routes/{id}/moves` | admin | 100 | 3.4 | 3.6 | 3.8 | 6 |
| `GET /shops/{id}/lots` | owner | 100 | 3.4 | 3.5 | 3.8 | 5 |
| `GET /requests/{id}/message` | owner | 100 | 3.2 | 3.5 | 3.6 | 6 |
| `GET /shops/{id}/khata` | owner | 100 | 2.4 | 3.2 | 10.2 | 4 |
| `GET /documents?limit=500` | admin | 100 | 2.8 | 3.0 | 3.1 | 4 |
| `GET /me` | admin | 100 | 2.7 | 3.0 | 3.7 | 5 |
| `GET /counter/{id}` | owner | 100 | 2.8 | 2.9 | 3.0 | 5 |
| `GET /routes/{id}` | admin | 100 | 1.8 | 2.9 | 5.2 | 3 |
| `GET /catalogue` | admin | 100 | 2.6 | 2.8 | 3.5 | 3 |
| `GET /routes/{id}/recoveries` | admin | 100 | 2.5 | 2.8 | 3.0 | 4 |
| `GET /routes/{id}/agent-cycles` | admin | 100 | 2.6 | 2.7 | 2.9 | 4 |
| `GET /documents/{id}` | admin | 100 | 2.5 | 2.7 | 48.9 | 4 |
| `GET /shops/{id}/reorder-suggestions` | owner | 100 | 2.3 | 2.7 | 3.1 | 4 |
| `GET /users` | admin | 100 | 2.5 | 2.6 | 5.4 | 4 |
| `GET /routes/{id}/reorders` | admin | 100 | 2.4 | 2.5 | 2.9 | 4 |
| `GET /shops/{id}/memory` | owner | 100 | 2.4 | 2.5 | 2.8 | 4 |
| `GET /shops/{id}/consents` | owner | 100 | 2.3 | 2.5 | 2.7 | 4 |
| `GET /shops/{id}/consent-status` | admin | 100 | 2.3 | 2.5 | 2.7 | 4 |
| `GET /shops?route_id` | admin | 100 | 2.2 | 2.4 | 3.9 | 3 |
| `GET /audit-events?limit=500` | admin | 100 | 2.1 | 2.2 | 2.6 | 3 |
| `GET /distributor` | admin | 100 | 1.9 | 2.1 | 4.2 | 3 |
| `GET /shops/{id}` | owner | 100 | 1.9 | 2.1 | 2.3 | 3 |
| `GET /counter/demo-lines` | owner | 100 | 1.5 | 1.7 | 3.1 | 2 |
| `GET /evals` | admin | 100 | 1.5 | 1.6 | 1.7 | 2 |

With n = 7 or 10 the p95 is simply the slowest call.

## What to expect once deployed
Every statement is one round trip to the database, plus about three for the ping, BEGIN and COMMIT. So the number that
matters after the deploy is the SQL column times the delay between the API and Supabase. `owner-answer` (30), the payment
(28) and a Simulated answer (25) are the ones to watch. **Measure again after the deploy**; this page makes no claim about it.

## Changed in this task
- `GET /v1/users` read the scopes once per person (18 statements); now once for everyone (4).
- `POST /counter/{id}/heard` showed 69 statements in an early run. That was the script piling up unmatched payments inside
  the 30 s window; with a reset before each round it is 19.

## Run it again
The command is at the top of `backend/evals/perf_local.py`. It resets the demo, so it refuses any database that is not on
this machine.
