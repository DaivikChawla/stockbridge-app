<img src="design/brand/logo/wordmark.svg" alt="Stockbridge" width="340">

**An AI agent that tracks kirana stock just by listening at the counter, and moves stock that would expire unsold to a nearby shop that can sell it in time.**

Tech4Bharat GAVS Hackathon 2026 · problem statement 5.1 (Agentic AI) · Team Terra, Thapar Institute, Patiala

---

## For judges: the short version

A kirana's phone hears the order at the counter, and the UPI payment checks it: the items must add up to the amount paid, or the owner answers one tap. That gives the distributor something no one has today: what each shop sells, next to every batch and its expiry. An agent reads this live stock view of the route, refuses to move stock that would expire on the next shelf (it drafts a brand claim instead), plans the rest with an optimiser, asks both owners on their phones, remembers every "no", re-plans, drafts the credit note and invoice for the accountant, and puts the move on the van that already visits. **A person approves every step that touches money.**

| | Link |
|---|---|
| Demo video (3 min) | [Watch on YouTube](https://youtu.be/YfO_T80Ujsg) |
| Distributor dashboard (live) | https://stockbridge-three.vercel.app: sign in as Nanda Kumar, 9000000001, code 123456 (a Simulated OTP, printed on the sign-in page) |
| API (live) | https://stockbridge-api-ur2b.azurewebsites.net ([health check](https://stockbridge-api-ur2b.azurewebsites.net/v1/readyz)): FastAPI on Azure App Service, Postgres on Supabase (Mumbai); the dashboard is on Vercel ([`docs/DEPLOY.md`](docs/DEPLOY.md)) |
| Shop app (Android APK) | [Download `app-shop-demo.apk`](https://drive.google.com/file/d/175mPtNpkd84dcJrngC8xJQbm3lJ-o-tB/view?usp=sharing) (Android 10+, pointed at the live Azure API) |
| Delivery app (Android APK) | [Download `app-delivery-demo.apk`](https://drive.google.com/file/d/15fKk7BplnX4hc1JH1WAXNfQnes_l8es7/view?usp=sharing) (Android 10+, pointed at the live Azure API) |
| Deck (PDF, 14 slides) | [`docs/submission/stockbridge-deck.pdf`](docs/submission/stockbridge-deck.pdf) |
| Code | https://github.com/DaivikChawla/stockbridge-app |

### Try the live dashboard in 90 seconds
1. Open https://stockbridge-three.vercel.app and sign in with the demo account shown on the login page. You land on the **Route book**.
2. Press **Run agent**. In a few seconds it lists the stock that won't sell in time, refuses the batch that would expire on the next shelf too, and asks the owners about the rest.
3. Press **Answer for owners** (tagged Simulated: in the demo you answer for the shop owners), then **One shop says No (shows re-plan)**. The agent plans again around that "no" and doesn't ask the other owners twice.
4. Answer the rest, then open **See the van route** and **See the drafts** (the credit note and invoice for the accountant).
5. Under **More**: **Agent log** shows every step the agent took and why; **Results** shows the measured test results.

**Where to look first:** the [agent cycle](#what-the-agent-does), the [results](#results) (every number says where it came from), the [guardrails](#guardrails) and the [simulated integrations](#simulated-integrations). All data is synthetic; nothing here is from a real shop.

---

## The problem

**What changed.** Kiranas now take many payments digitally (UPI and Aadhaar banking are 61% of transactions in PayNearby's
retailer network, 2026; cash is still 37%), and every shop on a distributor's
route is visited by the same salesman every week. The sale data and the delivery van are already there.

**What's broken.** Stock still gets stranded. One shop sits on 9 jars of Horlicks it will never sell,
while a shop 1 km away on the same route runs out. Nobody sees both shelves at once, so the jars expire
and get written off. Shop owners don't keep sale-by-sale records, so the distributor can't see this coming either.

**What we want.** A system that:
1. records what each shop sells, with no typing;
2. spots, weeks ahead, which batches won't sell before they expire;
3. works out which nearby shop can sell them in time;
4. asks both owners in one tap;
5. does the paperwork and puts the move on the next delivery run;
6. learns from every "no".

## What the agent does

```mermaid
flowchart LR
  A[Shop app<br/>counter speech + UPI amount] -->|sale events| T[(Live stock view of the route<br/>stock by batch and expiry,<br/>selling rate per shop)]
  B[Distributor books<br/>batches and expiry] --> T
  T --> D{Agent: detect}
  D -->|will expire on the next shelf too| R[Refuse to move<br/>draft brand claim]
  D -->|still sellable| P[Plan<br/>OR-Tools CP-SAT]
  P --> Q[Ask owners in the app<br/>Approve / Only N / Decline]
  Q -->|declines and caps remembered| P
  Q -->|both agree| C[Commit<br/>credit note + invoice<br/>or clearance bill]
  C --> V[Delivery route<br/>pick-ups then drops]
```

**1. Capture (shop app).**
- A basic Android phone at the counter (Android 10 or newer) hears the order ("bhaiya teen Parle-G ek Surf dena") once the owner turns listening on, with consent; or the owner says or taps the items. It listens with the phone's own free speech recogniser by default; Sarvam streaming speech to text (`Saaras v4`, Hindi-English codemix, given the shop's product names) is an option in Settings that switches live, and falls back to the phone's recogniser on its own if Sarvam can't be reached. The live bill card shows each heard item's price, running total, and quick `+`/`-`/`Remove` controls; a swipeable payment deck keeps recent bills reachable when multiple payments arrive back to back. The UPI amount arrives at the same moment.
- An LLM on NVIDIA NIM (the model set by `STOCKBRIDGE_MODEL`) turns the speech into catalogue items. If no key is set, or the call fails, a rule parser takes over.
- **The amount is a checksum.** The agent lists every pack-size combination that fits what it heard:
  - exactly one adds up to the amount paid: the bill is saved;
  - several fit: the owner gets one question with one-tap answers;
  - none fit: the bill is flagged.

  A bill saves itself only when exactly one basket fits; on 224 synthetic UPI bills, none was saved wrong without warning (see [Results](#results)).

**2. The live stock view of the route.** A live model of one distributor route (in the code, the route twin):
- every shop's stock by batch and expiry (first-expiry-first-out);
- each shop's selling rate over the last 14 full days. A captured sale updates the bill and the batch counts at once; it
  counts in the rate from the next day.

From these it computes, for each batch, how many units will still be on the shelf on expiry day. It also runs "what if demand drops 30%" scenarios.

**3. Detect and refuse.** Each at-risk batch gets one of four treatments:

| Days to expiry | What the agent does |
|---|---|
| 30 to 90 | Distributor takes it back (credit note) and re-invoices it to a shop that sells it |
| Under 30 (past the return window) | Shop-to-shop clearance at a discount |
| Too few to sell on the next shelf | Refuses to move it and drafts a brand claim |
| More than 90 | Ignored for now: selling rates will change before then |

**4. Plan.**
- A small integer program (Google OR-Tools CP-SAT) chooses who gets how many units. It aims to save the most value, prefer shops that sell faster, and keep van stops few.
- Limits:
  - a shop is never sent more than it can sell before expiry;
  - a shop is never sent more than its weekly extra-stock budget;
  - a shop is never re-offered an item it already said no to.
- If OR-Tools is unavailable, a greedy planner is used instead.

**5. Ask, remember, re-plan.**
- Both owners get a plain message in the app: Approve, Only N, or Decline.
- Receivers see only their own sales, never the giving shop's.
- A "no" is remembered. An "only 3" caps that shop.
- When everyone has answered, the agent re-plans around the gaps without asking the giving shop again.

**6. Commit.**
- Draft documents for the accountant: a credit note and invoice, or a clearance bill.
- The delivery app gets the route: pick-ups first, then drops, nearest stop next.

Every step goes into a trace you can read in the dashboard (the Agent log).

## Architecture

```mermaid
flowchart LR
  SHOP["Shop app (Android)<br/>counter, offers, stock, khata, consent<br/>free phone speech recogniser + Sarvam option<br/>Room cache + outbox"] -- "REST + Idempotency-Key" --> API
  DEL["Delivery app (Android)<br/>route, counts, owner tap<br/>Room cache + outbox"] -- "REST + Idempotency-Key" --> API
  WEB["Distributor dashboard<br/>Next.js"] -- "REST" --> API
  API["FastAPI, one process<br/>REST /v1 · WebSocket hub with SSE fallback<br/>speech proxy (audio in memory only)<br/>agent worker · twin · CP-SAT planner · checksum"]
  API <--> PG[("Postgres<br/>domain tables + event outbox")]
  API -. "events" .-> SHOP
  API -. "events" .-> DEL
  API -. "events" .-> WEB
  API -. "option" .-> SARVAM["Sarvam speech to text<br/>(option, via the server)"]
  API <--> NIM["LLM on NVIDIA NIM<br/>(rule parser fallback)"]
  API -.-> FCM["Firebase push"]
```

- **One contract.** `backend/openapi.json` is generated from the server; the web's TypeScript client and the Android Kotlin models are generated from it.
- **Online-first.** The server is the source of truth and every screen is live. A sale, approval or delivery confirmation made with no network waits in the phone's outbox and is sent on reconnect.
- **The route is the unit** of locking, planning and live events, so each plan stays the size of one route. More in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) (sections 12 and 13: cost per shop and what changes at 1,000 routes).

## Results

From [`backend/evals/results/REPORT.md`](backend/evals/results/REPORT.md), made by one command
(`uv run python -m evals.report` in `backend/`; how-to in [`backend/evals/README.md`](backend/evals/README.md)).
Every number says where it came from. **None of it is from real shops.**

### Parsers on the 30 clip-script lines (team-written text, a perfect transcript, no speech)

The script is 12 Hindi, 8 English and 10 Hindi-English lines.

| | Rule parser | The app: rules + LLM |
|---|---|---|
| Bills saved correct | 23 / 30 | 24 / 30 (one after an owner tap) |
| Bills saved **wrong without warning** | **0 / 30** | **0 / 30** |
| Flagged for the owner | 7 / 30 | 6 / 30 |

The catalogue was not tuned to these lines. The checksum flagged every bill it could not add up, so none was saved
wrong. Measured on 13 Dec with the app's timeout then (2 s): the model answered 16 of the 30 lines in time; on the
others the rule parser worked alone, as in the app.

### Sale capture: 300 synthetic counter conversations (synthetic simulation)

Romanised Hindi and English with filler words and chatter; 8% of item words have a letter dropped. 224 are paid by
UPI, 76 in cash. The sentences use the parsers' own names, so this measures parsing and the checksum, not
recognition. Measured on 14 Dec with the app's model on NVIDIA NIM and
its 4 s timeout, replaying the model's cached answers; on their first, uncached call the model answered in 1.1 s (p50)
and 1.9 s (p95) from this network, none over the timeout. Full table in `backend/evals/results/REPORT.md`.

| | Rule parser + checksum | The app: rules + LLM + checksum |
|---|---|---|
| UPI bills saved automatically, correct | 206 / 224 | **216 / 224** |
| UPI bills flagged for the owner | 18 / 224 | 8 / 224 |
| UPI bills saved **wrong without warning** | **0 / 224** | **0 / 224** |
| Same UPI bills **without** the checksum (first guess): wrong | 50 / 224 | 46 / 224 |
| Item F1 | 0.949 | 0.982 |
| Cash sales confirmed by the owner: correct / wrong / nothing heard | 64 / 10 / 2 | 74 / 1 / 1 |

English only (`--lang en`, 300 conversations, 232 by UPI, synthetic): the app saved 224 of 232 correct (one after an
owner tap), none wrong without warning, and flagged 8 for the owner; the rule parser alone saved 210, flagged 21, and got 1 wrong after an
owner tap. On its first, uncached call the model answered in 1.2 s (p50) and 2.1 s (p95); none took longer than the 4 s
timeout.

### Distributor backtest: 200 shops on 6 routes, 365 days, 6 seeds (synthetic simulation)

The same agent, planner and rules, run for a year over a simulated distributor whose inputs were set, on the no-agent
run alone and before the agent ran, so that expired stock is about 1.5-3% of sales, as in vendor estimates (ShelfLifePro, SpireStock;
`docs/research/MARKET.md` section 2). Each route is its own live stock view and agent, as in the product.

| Per distributor per year, mean of 6 seeds | No agent | Stockbridge |
|---|---|---|
| Stock expired on shelves, leaving out the starting stock we generated (₹ at cost) | ₹24.9 lakh | **₹0.94 lakh, −96%** |
| Stock expired on shelves, counting the starting stock we generated too | ₹32.5 lakh | ₹2.0 lakh, −94% |
| Net saved, shops and distributor together, after clearance discounts and before handling costs, leaving out the opening stock | | ₹22.2 lakh, 6.2x the ₹3.6 lakh yearly fee |
| Stock-outs (shop-item-days with unmet demand) | 20,940 | 17,349 (−17%) |

Synthetic simulation; how moves, owners and costs are modelled is in `backend/evals/results/REPORT.md`. It runs on its
own (about 65 minutes on a laptop with 8 jobs): `uv run python -m evals.backtest --world calibrated --shops 200 --days 365 --seeds 6 --jobs 8`.

### Agent backtest: 40-shop route, 90 days, 5 seeds (synthetic simulation)

The agent runs one cycle per weekly route day with the CP-SAT planner. The backtest re-implements the database
agent's memory and expiry rules (14-day memory of a no or an "only some", unanswered requests expire as a no) around
the in-memory agent; the database service itself is tested on Postgres. Baseline and agent see the same demand and
restocks.

| Mean over 5 seeds (range) | No agent | Stockbridge |
|---|---|---|
| Stock expired on shelves (₹ at cost) | 3,247 (2,168 to 5,246) | **116** (24 to 240), −96% |
| Stock-outs (shop-item-days with unmet demand) | 129 | 119 (−8%) |
| Sales lost to stock-outs (₹ at retail) | 13,374 | 12,761 (−5%) |
| Units moved between shops | 0 | 503 |
| Owner requests | 0 | 249 (0.48 per shop per calendar week; 12 expired unanswered) |
| Brand claims drafted (too late to move) | 0 | 3 |

Simulated owners: holders agree 90%, say no 5%, don't answer 5%; receivers accept 70%, take half 15%, say no 10%,
don't answer 5%. Demand shifts suddenly on day 30. These are simulation results, not field results.

### Tests

`pytest` passed 607 tests on 16 Dec using disposable Postgres. The database tests (migrations, auth, privacy, tenancy, every API endpoint, the seed, live
streams, push, idempotency, the demo story beat by beat) need a
disposable Postgres in `TEST_DATABASE_URL` and are skipped without one (see [`backend/README.md`](backend/README.md)).
Seven failure drills (`scripts/run-drills.sh`, [`docs/FAILURE_DRILLS.md`](docs/FAILURE_DRILLS.md); 8 Dec) and 26 Playwright specs on the production web build (11 Dec) also pass.
Local timings: [`docs/PERF.md`](docs/PERF.md) (the optimiser alone, 40 timed runs: p95 4 ms, slowest 46 ms, on a laptop with the synthetic seed; the dashboard's Agent log shows each other run's own optimiser time, such as the 99 ms in the deck's screenshots).
The pure-core tests cover:
- the checksum's match, ask, mismatch and cash cases;
- multi-word items;
- budget and capacity limits;
- refusing short-dated stock;
- the privacy rule;
- decline memory and re-planning;
- never asking a giver twice;
- documents and route;
- conservation of stock.

The privacy suite signs in as Manjunatha Provisions and tries to read Sri Sai Super Mart's sales and stock every way it can
(direct ids, guessed ids, paging cursors, writes); every attempt must return 404.

## Guardrails

- **No bill is saved unless it adds up.** The items must equal the amount paid; if two baskets fit, the owner taps once.
- **LLM output is checked against the catalogue.** Unknown items and quantities outside 1–50 are dropped. If the LLM is down, the rule parser takes over.
- **Short-dated stock is refused, not passed on.** The agent drafts a brand claim instead.
- **Hard limits in the solver.** Each receiver's weekly budget and selling speed.
- **Owners decide.** Nothing moves without both owners saying yes. A "no" is remembered.
- **Privacy.** A receiving shop never sees another shop's sales.
- **Documents are drafts.** An accountant posts them. The agent never touches money.
- **Consent first.** The shop app asks before it listens or reads payment notifications. Audio is processed in memory and never stored. Auto mode starts only on the owner's own Start tap.
- **Simulations are labelled.** Each mocked input is tagged "Simulated" on the control that fakes it, demo data is labelled once per screen, and every one is listed below.

## Run it

Needs [uv](https://docs.astral.sh/uv/) (it installs Python 3.12), Postgres 16, Node with pnpm, and Android Studio for the apps.

**1. Server** (details in [`backend/README.md`](backend/README.md)):

```bash
git clone <this repository> stockbridge-app && cd stockbridge-app
cp backend/.env.example backend/.env     # DATABASE_URL, JWT_SECRET; NVIDIA_API_KEY and SARVAM_API_KEY are optional
cd backend && uv sync
uv run alembic upgrade head
DEMO_MODE=true uv run python -m app.seed.load        # the synthetic Bengaluru route
DEMO_MODE=true uv run uvicorn app.main:app --port 8000   # API docs at http://localhost:8000/docs
```

Without the keys everything still runs: the rule parser replaces the LLM, and the shop app can use the phone's own speech recogniser instead of Sarvam.
`scripts/demo-reset.sh` puts the demo back to its starting state (demo databases only).

**2. Dashboard** (details in [`web/README.md`](web/README.md)):

```bash
cd web && cp .env.example .env.local && pnpm install && pnpm dev   # http://localhost:3000
```

Sign in as **Nanda Kumar (admin), 9000000001**, with the Simulated OTP `123456`. Press **Run agent** on the Route book, answer the owners with **Answer for owners** (Simulated), and follow it in the Agent log, Documents and Delivery.

**3. Android apps:** open `android/` in Android Studio, or `cd android && ./gradlew :app-shop:assembleDebug :app-delivery:assembleDebug`. With no server address given, the apps start in Local mode (the emulator's host machine); a build for a deployed server is in [`docs/DEPLOY.md`](docs/DEPLOY.md) section 4. The full three-minute walk-through, phone by phone, is [`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md).

**Re-run the evals and tests** (from `backend/`):

```bash
uv run python -m evals.report        # every eval; writes evals/results/REPORT.md and evals.json
uv run ruff check . && uv run pytest -q
```

**Quick look without a database:** `scripts/dev-backend.sh`, then http://localhost:8000 opens the first prototype's in-memory demo page (shop, dashboard and what-if on one page).

## Design

The look is **design v2**, the paper world of the kirana trade (ADR-021):
- the shop's ledger, the chit passed between shops, the rubber stamp, the carbon copy, and the carton with its shipping label;
- printed facts in ink (Anek Latin), the agent's judgement in red hand (Kalam);
- the logo is the st-bridge wordmark: one pen stroke runs from the s over into the t.

| Shop counter | Delivery | Dashboard |
|---|---|---|
| <img src="design/v2/final/boards/shop-counter.png" width="220" alt="Shop counter: two basket chits for one UPI payment"> | <img src="design/v2/final/boards/delivery.png" width="220" alt="Delivery: the shipping label with the next drop"> | <img src="design/v2/final/boards/dashboard.png" width="420" alt="Dashboard: the route book and the carton unfold"> |

Open `design/v2/final/canvas-export.html` in a browser to click through the moments: the PAID stamp, the carton unfold, strike and rewrite. More in [`design/v2/README.md`](design/v2/README.md).

## Repository layout

| Path | What it is |
|---|---|
| `backend/` | Python 3.12 uv project: FastAPI app, agent, planner, twin, capture, speech, evals, tests |
| `web/` | Next.js distributor dashboard (pnpm). `scripts/dev-web.sh` runs it on port 3000 |
| `android/` | One Gradle project: `app-shop`, `app-delivery`, `core/*`, `feature/*`. Built by CI |
| `design/` | Design v2 (the look to build), the st-bridge logo, design tokens, screen inventory |
| `video/` | Remotion demo and pitch videos (prompt 33) |
| `docs/` | PRD, architecture, data model, decisions, research, reviews |
| `playbook/` | Team workflow and the numbered build prompts |
| `scripts/` | Dev helpers and second-opinion review scripts |

CI (`.github/workflows/`) runs per folder: backend (ruff, migrations and pytest on a Postgres service container, eval smoke run, and a check that `openapi.json` and the generated clients are current), web (lint, typecheck, vitest, build) and android (lint, unit tests, assembleDebug).

## Code map

| Path | What it is |
|---|---|
| `backend/capture/capture.py` | Speech text → catalogue items (NIM LLM + rule parser) |
| `backend/capture/checksum.py` | The amount checksum, with one-tap questions |
| `backend/twin/twin.py` | Route twin: batches, FEFO, selling rates, at-risk, what-if |
| `backend/planner/planner.py` | OR-Tools CP-SAT plan, greedy fallback |
| `backend/agent/agent.py` | The agent loop: detect, refuse, plan, ask, remember, re-plan, commit, route |
| `backend/speech/llm.py` | NVIDIA NIM client (OpenAI-compatible) |
| `backend/app/main.py`, `backend/app/api/` | FastAPI app and the `/v1` REST endpoints |
| `backend/app/models/`, `backend/migrations/` | SQLModel tables for every entity in `docs/DATA_MODEL.md`, Alembic migrations |
| `backend/app/authz.py`, `backend/app/db.py` | Sign-in, role and scope checks; the tenant guard on every query |
| `backend/app/writes.py` | The single write path: per-route lock, outbox events, idempotent retries |
| `backend/twin/store.py` | Loads the twin from the database and writes stock back |
| `backend/app/seed/load.py` | The synthetic Bengaluru demo route, Jayanagar to JP Nagar, with 11 shops and 31 active catalogue items (18 fixed + 13 at checked real MRPs) |
| `backend/openapi.json` | The API contract, generated (`scripts/gen-api-clients.sh`) |
| `backend/app/seed/catalogue.py`, `demo_data.py` | The evals' fixed catalogue and the prototype's 8-shop route (synthetic) |
| `backend/app/legacy.py`, `backend/app/static/index.html` | The prototype's in-memory three-screen demo page |
| `backend/evals/` | Capture eval and 90-day backtest |
| `backend/tests/` | pytest suite |

## Data

All data in this repo is **synthetic**, generated for the demo and tests:
- shop names, the route, stock, batches and selling rates;
- the counter conversations.

Product names and pack prices are common Indian MRPs, used only as realistic labels; MRPs are indicative. No real shop's data is used.
In the database the demo distributor is marked synthetic (`synthetic: true` on `/v1/me`), and the apps show a "Synthetic data" tag.

## Simulated integrations

Everything below is mocked for the prototype. Each one carries a **"Simulated"** tag on the control that fakes it (once per table or feed, not on every row), and every dashboard page says "Demo data" in its header.

| What | Where it shows | What is really happening |
|---|---|---|
| Sign-in code ("Simulated OTP") | Shop app, delivery app, dashboard sign-in | No SMS is sent; demo mode accepts a fixed code |
| Tally/Busy file import ("Simulated import") | Shop setup, dashboard | A sample file is read, not the distributor's books |
| Bill-photo reading in JanAI Café setup | Shop app, assisted setup | A sample bill is read instead of the photo; its lines go through the Simulated import. (Adding stock from a bill photo on the Stock tab reads the real photo.) |
| Seeded sales (`simulated_upi`) | Every surface | The demo route's past sales are generated, not real payments |
| Demo reset | Dashboard and shop app settings | `scripts/demo-reset.sh` / `POST /v1/demo/reset`, demo mode only |
| WhatsApp fallback to owners | Audit log ("Simulated WhatsApp") | No message leaves the server, unless the WhatsApp bridge (`whatsapp-bridge/`, a linked team number) is configured with `WHATSAPP_BRIDGE_URL` and `WHATSAPP_BRIDGE_TOKEN` |
| Tally export of document drafts ("Simulated Tally export") | Dashboard Documents | A CSV in the format of [`docs/TALLY_EXPORT.md`](docs/TALLY_EXPORT.md); a draft resting on a Simulated answer says so on the dashboard, its PDF and the CSV |
| "Answer for owners" sheet | Dashboard (demo mode) | The demo admin answers for owners who have no phone in the demo; tagged Simulated on the route book, approvals, Agent log and commit lines, and never taught to the agent as an owner's habit |
| Counter demo tools ("Simulate payment", "Send as a Simulated bill") | Shop app, Auto counter (demo mode) | A payment no UPI app sent, and a server-owned demo line in place of the mic |
| Khata reminder ("Reminder sent (Simulated)") | Shop app | WhatsApp is not connected |
| Test notifications sent with adb | Debug builds only | Read as Simulated payments |

GST fields on the document drafts are indicative until the team's CA checks them.

## AI tools used

**Inside the product (runtime)**
- **An LLM on NVIDIA NIM** (free developer API): turns counter speech into catalogue items and words the owners' messages. The model is set with `STOCKBRIDGE_MODEL` in `.env` (default in `backend/.env.example`); the eval results above were measured with that default. Its output is checked against the catalogue, and a rule parser takes over when it is slow (4 s) or down.
- **Sarvam Saaras v4** (speech to text): the server's streaming speech endpoint (`/v1/ws/speech/{shop_id}`), in code-mix mode with up to 50 of the shop's catalogue names as keyterms. Audio is processed in memory and never stored.
- **Android's on-device speech recogniser**: a free fallback. The shop app can also select it in Settings.
- **Android's built-in text to speech**: reads offers, one-tap questions and reports aloud on the phone, in English or Hindi. The server can also voice a request with **Sarvam Bulbul** (`GET /v1/requests/{id}/audio`).
- **Lyzr agent** (optional, switched on by `LYZR_API_KEY` and `LYZR_AGENT_ID`): wired to answer an owner's questions about one request. Without it the NIM model answers with the same prompt and checks, and without that a template does. The trace says which.
- **Google OR-Tools CP-SAT**: the optimisation solver for the stock-movement plan (not generative AI).

**To build it (development)**
- **Claude Code** (Anthropic): wrote much of the code, tests and docs under the team's direction, following [`AGENTS.md`](AGENTS.md) and the prompts in [`playbook/`](playbook/README.md).
- **Codex** (OpenAI) and **Gemini** through the Antigravity CLI (Google): independent reviews of plans and pull requests (`scripts/ask-codex.sh`, `scripts/ask-gemini.sh`); the decisions are in [`docs/reviews/`](docs/reviews/).
- **Claude Design**: the design v2 boards and the logo rounds.

The team chose what to build, reviewed and ran everything, and owns every decision ([`docs/DECISIONS.md`](docs/DECISIONS.md)).

## Team workflow

The prototype-round build plan, agent rules and prompts live in [`playbook/`](playbook/README.md), [`AGENTS.md`](AGENTS.md) and [`PROGRESS.md`](PROGRESS.md).

## Team Terra

Three first-year CSE students, Thapar Institute of Engineering and Technology, Patiala.

- Daivik Chawla
- Amogh Anand
- Parv Dua
