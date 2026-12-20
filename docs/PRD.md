# PRD: Stockbridge prototype round

**Status:** v1, 26 Nov 2026 (prompt 01). **Owner:** Daivik (lead) · written by Parv's session.
**Scope date:** what we ship by **Mon 14 Dec** (demo freeze Sat 12 Dec). Finale 27 Dec, live on a Samsung Galaxy S24.
**This file is the single source of truth** for scope. A change to MUST needs Daivik's yes and a line in the change log at the bottom.

**Inputs:** `AGENTS.md` §1 and §5 (the official booklet text, `docs/round2_requirements.md`, is not in the repo yet; see §7 open questions), `playbook/CRITERIA.md`, `playbook/MASTER_WORKFLOW.md`, `docs/research/MARKET.md`, the current agent in `stockbridge/` and its evals.
**Reviews:** `docs/reviews/2026-11-26-p01-plan-decision.md`.

**What already works** (Python at the repo root, synthetic data): speech text to catalogue items (rule parser + LLM on NVIDIA NIM), the amount checksum with one-tap questions, the route twin (batches, FEFO, selling rates, at-risk, what-if), the CP-SAT planner with a greedy fallback, the full agent loop with a trace, an 8-shop demo seed (moved from Patiala to Bengaluru on 5 Dec, task c2), a 300-conversation capture eval, a 90-day backtest and 15 tests. Nothing Android or web exists yet.

---

## 0. Release gate: the vertical slice

Before **any** SHOULD item is started on **any** surface, this one chain must work end to end on real devices, 5 rehearsals in a row with no crash:

1. A customer speaks at the Sri Sai counter (S24, Auto mode).
2. A UPI payment notification arrives; the checksum saves the bill, or asks one tap.
3. The dashboard shows Sri Sai's selling rate change.
4. The agent detects at-risk lots and **refuses** Bread (2 days left), drafting a brand claim.
5. The plan asks Sri Sai (give) and Manjunatha and New Hira (take) on two phones.
6. Manjunatha answers **Only 3**. The agent re-plans in under a second and asks New Hira for 3 more. Sri Sai is **not** asked again.
7. Approvals commit a draft credit note and a fresh invoice.
8. The route reaches the delivery app; the driver confirms a drop with count + owner tap.
9. The dashboard twin and trace update.

**Target:** slice green on **Wed 9 Dec**. 10–12 Dec is polish, failure drills and the SHOULD items in priority order.
This is the "never cut" list from `MASTER_WORKFLOW.md` §7 made concrete.

---

## 1. Problem and users

### The problem
India has about **1.3–1.4 crore kirana stores** (VERIFIED, MARKET.md #1) served by **4.5 lakh+ FMCG distributors** (VERIFIED, #2) on margins of 3.5–5% (VERIFIED, #3). Stock gets stranded: one shop sits on jars it will never sell while a shop 1 km away on the same route runs out. Nobody sees both shelves at once, so batches expire and get written off. The distributors' own federation has complained publicly about uncollected expired stock (for example ~₹5 crore lying in Kerala, VERIFIED, #4), and most brand contracts have no clause to compensate it (VERIFIED, #5). Write-offs are put at 0.5–3% of purchases, but that is an **industry estimate** from a vendor (#7).

The root cause is data. Shops don't record item-level sales because typing is slow, so the distributor can't see what each shop sells this week. Stockbridge captures sales by voice, checks them against the UPI amount, and runs an agent that moves stock between shops on the same route before it expires, with both owners approving.

### Users

| Persona | Goal | Context (phone, literacy, language) | Top 3 jobs |
|---|---|---|---|
| **Kirana owner** (e.g. Sri Sai Super Mart, JP Nagar, Bengaluru) | Sell more, write off less, without extra work at the counter | Mid-range Android, sometimes an old phone kept at the counter. Reads numbers well, reads text slowly. Speaks Kannada and English, often Hindi too, with English product names | 1. Get each sale recorded with no typing. 2. Know what will expire before it does. 3. Approve or decline an offer in one tap |
| **Counter helper** (son, nephew or hired boy) | Keep the queue moving | Uses the owner's counter phone. Fair literacy, young, comfortable with apps. Hindi/English | 1. Switch to Manual mode when it's noisy or busy. 2. Record cash sales. 3. Answer the one-tap question ("Surf ₹10 ya ₹20?") |
| **Distributor owner** (e.g. Nandi Distributors, Route 4: Jayanagar to JP Nagar) | Cut expiry losses and keep shops stocked on 25–40-shop routes | Laptop in the office plus phone. Literate. English and Hindi | 1. See at-risk lots across the route. 2. Approve the agent's plan and see owners' answers. 3. See rupees saved this week |
| **Distributor accountant** | Post correct documents | Desktop with Tally or Marg. Literate. English | 1. Get draft credit notes, invoices and clearance bills. 2. Export them to Tally (simulated in the prototype). 3. Check brand claims for expired stock |
| **Delivery partner** | Finish the route without wasted stops | Entry-level Android, mobile data. Low literacy. Hindi/English | 1. Follow today's stops in order. 2. Confirm each pick-up and drop with a count and the owner's tap. 3. See changes live when the plan changes |
| **JanAI Café helper** (assisted-digital operator) | Earn per shop onboarded and kept active | Own phone or the café's PC. Literate. Hindi/English | 1. Onboard a shop with the owner's consent. 2. Import its catalogue. 3. Do a weekly stock check |

---

## 2. Scope

**MUST** is demo-critical: it is the slice in §0 plus the minimum each criteria line needs. It is deliberately small so it can be excellent.
**SHOULD** is built after the slice is green, in priority order. **COULD** only if time remains. **OUT** is not built.

### Cut order
`MASTER_WORKFLOW.md` §7 order is kept; this PRD slots in its extra SHOULD items without changing §7's relative order. When something slips, cut from the top:

1. weekly report
2. khata
3. reorder UI *(added)*
4. Lyzr agent
5. Bulbul voice replies
6. clearance-specific UI *(added; the agent still plans clearance)*
7. what-if polish

Punjabi is no longer on the list: it was removed (ADR-020).

**Never cut** (§7): capture + checksum, agent plan/ask/re-plan, approvals on phones, delivery confirm, dashboard twin + trace, evals. All are MUST below.
*Follow-up for Daivik:* copy the two added items into §7.

### Shop app (Android)

| | Features |
|---|---|
| **MUST** | **Onboarding:** language pick (en/hi), consent screens for microphone, notification access and data use, each with a plain "why". An **"Assisted setup (JanAI Café)"** toggle records the helper's ID. **"Load catalogue"** imports a sample Tally file (tagged Simulated).<br>**Auto mode:** foreground mic service with a visible indicator; Sarvam streaming STT with catalogue keyterms; live item chips as the customer speaks.<br>**UPI close:** `NotificationListenerService` parsers for PhonePe, Google Pay, Paytm and BHIM read the amount; the bill closes on the checksum: **saved**, **one-tap question**, or **flagged**.<br>**Manual mode:** item tiles plus "say the items"; same checksum.<br>**Cash sale:** no amount to check, so the owner confirms the bill.<br>**Approvals inbox:** Approve / Only N / Decline, live over WebSocket while the app is open; the receiver sees only its own sales.<br>**Stock and expiry list:** per item and batch, days left.<br>**Helper stock check:** one screen: pick a batch, enter the counted units, flag the difference, update the twin.<br>**Outbox:** sales and approvals made offline are saved and sent on reconnect, with a visible "waiting to send" state.<br>**Demo drawer:** a **"Simulated payment"** button (tagged) and a shop picker for the second phone.<br>**Strings:** en + hi from resources. |
| **SHOULD** | FCM push for new offers; on-device `SpeechRecognizer` as a second STT path; reorder within weekly budget; clearance give/receive UI; Bulbul voice read-back of the bill |
| **COULD** | Khata (udhar); weekly report |
| **OUT** | Printing, GST billing, barcode or camera counting, multiple shops per owner, payments of any kind |

### Delivery app (Android)

| | Features |
|---|---|
| **MUST** | Today's route in order (pick-ups first, then drops, nearest next); stop detail with items and counts; **confirm** with a count plus the owner's tap on the shop app; **live re-order** over WebSocket when the plan changes, with the changed stop highlighted; outbox for confirmations; en + hi |
| **SHOULD** | MapLibre map of the route; FCM push for route changes |
| **COULD** | Live location shown on the dashboard |
| **OUT** | Proof-of-delivery photos, cash collection, turn-by-turn navigation |

### Distributor dashboard (web)

| | Features |
|---|---|
| **MUST** | **Route twin:** shops × lots by batch and expiry, selling rate per shop, updating live when a sale saves.<br>**At-risk lots** with their treatment (take back, clearance, refuse).<br>**Refusal card:** "Refused: 2 days left, would expire on the next shelf. Brand claim drafted." Visible without opening the trace.<br>**Planner:** run the agent, see moves, see owners' answers arrive live, see the re-plan.<br>**Agent trace:** every step in plain words, in order.<br>**Documents:** draft credit note, invoice, brand claim, each marked "Draft for the accountant".<br>**Eval page:** capture eval and backtest (labelled synthetic), real-clip speech eval in its own labelled section.<br>Deployed on Vercel. |
| **SHOULD** | Impact page (₹ of expiry avoided on the route this week, synthetic, labelled); what-if slider (demand −30%); clearance bill document; Tally export (simulated file); Hindi |
| **COULD** | What-if polish; multi-route view |
| **OUT** | User management beyond a demo login, subscriptions and billing, brand portal |

### Agent and backend

| | Features |
|---|---|
| **MUST** | Port the root Python to `backend/` (FastAPI, SQLModel on Postgres, Alembic), per AGENTS.md §4.<br>Sale ingest API that runs the checksum and updates the twin.<br>The full agent cycle: detect → refuse (brand claim) → plan (CP-SAT, greedy fallback) → ask both owners → remember declines and caps → re-plan without re-asking a giver who already agreed → commit documents → route to delivery.<br>WebSocket/SSE events to all three surfaces.<br>Speech: Sarvam with catalogue keyterms → LLM parse checked against the catalogue → rule parser fallback.<br>Trace store.<br>Evals v2, including the real-clip speech eval (§4, T2). |
| **SHOULD** | FCM push; reorder suggestions within budget; vernacular owner messages; Lyzr messaging agent (only if the organisers' credits arrive) |
| **COULD** | Bulbul TTS replies; brand claim as a PDF |
| **OUT** | Real Tally, WhatsApp or UPI-collect integrations; moving money; credit scoring |

---

## 3. User journeys

Shops, items and numbers come from the seed (`backend/app/seed/demo_data.py`) so the PRD matches the demo. Prices are the catalogue MRPs (`backend/app/seed/catalogue.py`).
Columns: **Actor · Screen · System event · If it fails**.

### a. Sale in Auto mode (MUST)

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Owner | Counter (Auto), mic indicator on | Foreground mic service streams audio to Sarvam with catalogue keyterms | STT error → banner "Switch to Manual", one tap |
| 2 | Customer | Counter: chips appear: Parle-G ×3, Surf Excel ×1 | Transcript "bhaiya teen parle g ek surf dena" → LLM parse → catalogue check | LLM down → rule parser, silently |
| 3 | Customer | (pays ₹50 by UPI on their own phone) | Shop's UPI app posts a notification; listener parses ₹50 | Notification not parsed → bill waits; owner can enter the amount or tap Cash |
| 4 | System | Bill card "Saved ₹50" with items | Checksum: exactly one combination fits (3 × Parle-G ₹10 + Surf ₹20) → `POST /sales` | No network → saved to outbox, "Waiting to send" |
| 5 | System | Dashboard: Sri Sai's selling rates tick | Twin records the sale; WebSocket event to dashboard | — |

Target: notification to saved bill under 3 s (§5). Audio is deleted after transcription.

### b. Sale in Manual mode (MUST)

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Helper | Counter: toggle to Manual | — | — |
| 2 | Helper | Item tiles: taps Maggi ×2, Lay's ×1 (or says "do maggi aur ek lays") | Local bill builds | — |
| 3 | Customer | (pays ₹38 by UPI) | Listener parses ₹38 | as (a) |
| 4 | System | "Saved ₹38" | Checksum: 2 × ₹14 + ₹10 = ₹38, saved | Mismatch → flagged bill, owner edits |

### c. Ambiguous bill answered in one tap (MUST)

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Customer | "ek surf ek good day de do" | Parse: Surf Excel ×1, Good Day ×1 (pack sizes unknown) | — |
| 2 | Customer | (pays ₹30 by UPI) | Checksum: two combinations fit (Surf ₹10 + Good Day ₹20, or Surf ₹20 + Good Day ₹10); it asks about the first line that differs | — |
| 3 | Owner | One question: "Surf ₹10 or ₹20?" with two large buttons | Question built from the differing line | Owner ignores it → bill stays unsaved in "Needs answer"; never saved on a guess |
| 4 | Owner | Taps "₹20" → "Saved ₹30" (Surf ₹20 + Good Day ₹10) | `apply_answer` resolves the line; the other line follows from the amount; sale saved | — |

### d. Cash sale (MUST)

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Customer | "tata namak ek packet" | Parse: Tata Salt 1 kg ×1 | — |
| 2 | Owner | Bill card with "Paid cash?" → taps **Cash ₹28** | No UPI notification within the window, so no checksum | — |
| 3 | Owner | Confirms items → "Saved, cash" | Sale saved with `source=cash, owner_confirmed=true` | Offline → outbox |

Cash sales are confirmed by a person because there is no amount to check them against. In the synthetic eval, 10 of 74 owner-confirmed cash bills were still wrong, so cash bills stay editable from the bill list.

### e. The agent cycle: detect, refuse, plan, ask, partial yes, decline, re-plan, commit (MUST)

Numbers from running the seed on 26 Nov.

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Distributor | Dashboard: **Run agent** | `detect`: 5 lots won't sell before expiry, ₹5,018 at risk | — |
| 2 | Agent | **Refusal card**: Bread 400 g at Sri Sai, 2 days left | `refuse`: would expire on the next shelf too; brand claim drafted | — |
| 3 | Agent | Planner shows moves | `plan` (CP-SAT, within each shop's weekly budget and selling speed): Horlicks 9 from Sri Sai → 6 Manjunatha + 3 New Hira; Bournvita 7 from Sri Lakshmi → Mahaveer; Dettol 19 from Basava → Ganesh; Good Day ₹20 13 from Sri Sai → Manjunatha (clearance) | CP-SAT unavailable → greedy planner, noted in trace |
| 4 | Agent | Shop app inboxes on both phones | `ask`: Sri Sai: "9 × Horlicks 500 g (batch B2307, expiry 17 Jan) won't sell here before expiry. Return them on Tuesday's visit? Credit note ₹2,160." Manjunatha: "6 × Horlicks 500 g, expiry 17 Jan. You sell about 3 a week. Add to Thursday's order at ₹240 each?" | Phone offline → answer goes to outbox |
| 5 | Sri Sai | Taps **Approve** | `approve` | — |
| 6 | Manjunatha | Taps **Only N**, enters 3 | `partial`: cap remembered; 3 committed | — |
| 7 | Mahaveer | Taps **Decline** on Bournvita | `decline`: remembered, not offered again this cycle | — |
| 8 | Agent | Planner: round 2 | `replan` in under a second: asks **New Hira** for 4 more Horlicks and **Raghavendra** for 4 Bournvita. `memory`: Sri Sai and Sri Lakshmi already agreed, **not asked again** | — |
| 9 | New Hira | Taps **Approve** | Commit | Declines → stock stays; flagged for next week |
| 10 | Agent | Documents tab | `commit`: draft credit note to Sri Sai + fresh invoice to each receiver | — |
| 11 | Agent | Delivery app | Route: pick-ups first (Sri Sai, Basava), then drops | — |

Every receiving shop approves its own stock; nothing moves on one owner's word. A receiver sees only its own selling rate, never the giver's sales.

### f. Clearance shop to shop (SHOULD for its UI; the agent already does it)

| # | Actor | Screen | System event |
|---|---|---|---|
| 1 | Agent | Sri Sai inbox | Good Day ₹20 (expiry in 25 days) is past the return window: "13 × Good Day ₹20 pack is past the return window. A nearby shop needs it. Sell at ₹10 each (₹130)?" |
| 2 | Manjunatha, Mahaveer | Inbox | "8 (5) × Good Day ₹20 pack at clearance price ₹10 (distributor ₹17). You sell about 12 (4) a week. Accept for Thursday?" |
| 3 | All | Approve | Clearance bill drafted; units added to the route |

### g. Delivery day with a live re-plan (MUST)

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Driver | Route list: 6 stops in order (pick-ups Sri Sai, Basava; drops Ganesh, New Hira, Manjunatha, Mahaveer) | `GET /route/today` after round 1 commits | Offline at start → cached route from Room |
| 2 | Agent | New Hira approves 4 more Horlicks (journey e, step 9) while the driver is on the way | Plan change → WebSocket `route.updated` | Driver offline → change arrives on reconnect |
| 3 | Driver | List updates in place: Sri Sai pick-up 5 → **9** Horlicks, New Hira drop 2 → **6**; changed stops highlighted | Delivery app animates the change | — |
| 4 | Driver | Stop 1 Sri Sai: enters count 9 → Sri Sai taps **Confirm** on the shop app | Confirmation event; twin moves units | Counts differ → flagged on the dashboard |
| 5 | Driver | Drop at Manjunatha: count 3 → Manjunatha confirms | Dashboard twin updates live | Owner not there → stop marked "retry", stock stays on the van |

### h. Onboarding a shop through a JanAI Café helper (MUST, minimal)

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Helper | Shop app first run: language → **Assisted setup (JanAI Café)** → helper ID | Helper ID stored for the onboarding payment | — |
| 2 | Owner | Consent screens: microphone, notification access, data use. Each says why, and that audio is not stored | Consent saved with timestamp | Owner refuses mic → Manual mode only; refuses notifications → amount typed or cash |
| 3 | Helper | **Load catalogue** (tagged Simulated Tally file) | Catalogue + opening stock created | — |
| 4 | Owner | First sale (journey a or b) | Shop marked onboarded | — |
| 5 | Helper (weekly) | **Stock check**: picks a batch, enters the count | Difference flagged; twin corrected | — |

### i. Network drop and recovery (MUST)

| # | Actor | Screen | System event | If it fails |
|---|---|---|---|---|
| 1 | Owner | Airplane mode on | App shows "Offline" | — |
| 2 | Owner | Manual sale, cash ₹28 | Saved to the Room outbox; bill shows "Waiting to send" | — |
| 3 | Owner | Airplane mode off | Outbox flushes in order, with an idempotency key | Server rejects → bill shows "Couldn't send", retry |
| 4 | System | Bill shows "Sent"; dashboard updates | Sale appears on the twin | — |

Approvals and delivery confirmations use the same outbox.

### j. Reorder within the owner's budget (SHOULD)

| # | Actor | Screen | System event |
|---|---|---|---|
| 1 | Agent | Shop app: "Suggested order for Thursday" | Items low on cover, sized to selling rate, capped by the shop's weekly budget (Manjunatha ₹8,000, ₹6,240 already spent) |
| 2 | Owner | Trims a line, taps **Send to distributor** | Draft order to the distributor |
| 3 | Distributor | Dashboard order list | Owner approval recorded before anything is invoiced |

---

## 4. Criteria map

Strength: **strong** = shown live with evidence; **ok** = shown, thin evidence; **weak** = claimed or dependent on something not yet in hand. Demo beats refer to `docs/DEMO_SCRIPT.md` (3-min acts **L1–L3**, finale beats **F1–F10**) and CRITERIA.md section C moments (**C-1…C-7**).

### Technical

| Line | Feature | Demo moment | Evidence | Strength |
|---|---|---|---|---|
| **T1** Architecture | Monorepo, generated `openapi.json`, event-driven twin, WebSocket to 3 surfaces, outbox, `docs/ARCHITECTURE.md` | L3 (delivery confirm updates dashboard), F6 (outbox), C-5 | Architecture diagram, deployed URL | strong |
| **T2** Quality of AI | Sarvam + keyterms → LLM → checksum; CP-SAT; memory and re-plan; eval page | L1, L3, F9 (eval page), C-1, C-2, C-7 | Synthetic (`backend/evals/results/REPORT.md`, 5 Dec): silent-wrong UPI bills 53 → 1 of 224 with the checksum and item F1 0.941 (rule parser); backtest −96% expired stock (40 shops, 90 days). **Real:** 30 team-recorded clips, planned (see below); none measured yet | ok → strong once real clips are in |
| **T3** Working prototype | The §0 slice on the S24 + two phones + dashboard | L1–L3 | 5 crash-free rehearsals; 3-min video | strong if §0 gate met |
| **T4** Innovation | Payment-as-checksum, batch-level route twin, refusal logic, shop-to-shop clearance | L1, L2 (refusal card), C-1, C-3 | Competitor table (MARKET.md §5): no product moves stock between shops | strong |

**T2 real-speech eval (smallest credible version).** 30 clips recorded by the three of us (prompt 05: `docs/field/clip_script.md`), by 4 Dec so prompt 17 has them before Parv's trial ends on 5 Dec. Labelled "team-recorded, not real shop counters". Ground truth transcribed by hand. Compare parser alone with parser + checksum. Report item F1, silent-wrong rate and latency, with the sample size stated. No target is set in advance; we report what we measure.

### Agentic AI

| Line | Feature | Demo moment | Evidence | Strength |
|---|---|---|---|---|
| **A1** Multi-step goal | Detect → refuse → plan → ask → re-plan → commit → route | L2–L3, C-3 | Trace page | strong |
| **A2** Plan | CP-SAT with budgets, selling speed, expiry | L2 | Plan time in trace (< 2 s for 40 shops) | strong |
| **A3** Act in external systems | Push to phones, route to delivery app, draft documents, Tally import (simulated), Lyzr | L3, F7 (documents), C-5 | Delivery app update; documents tab | ok: WhatsApp simulated, Lyzr depends on credits |
| **A4** Memory | Per-shop declines, caps, past consent | L3 ("Sri Sai not asked again"), C-4 | Trace `memory` lines | strong |
| **A5** Recover | Owner no → re-plan; bill doesn't add up → one tap; network drop → outbox; STT fails → Manual; LLM down → rule parser | L1 (one tap), L3, F6, C-2, C-4, C-6 | Failure drills in prompt 31 | strong |
| **A6** Human approval | Both owners approve every move; documents are drafts; consent screens | L2–L3, F8 (onboarding consent) | Approvals inbox; "Draft" labels | strong |
| **A7** Beyond answering questions | It acts, with a person approving | whole demo | — | strong |

### Booklet conditions

| Line | Feature | Demo moment | Evidence | Strength |
|---|---|---|---|---|
| **C1** Voice-first, vernacular | Code-mixed speech; English UI first, Hindi switch | L1, F5 (language switch), C-1 | String resources in en and hi | ok |
| **C2** Limited literacy | Icons, large one-tap answers, numbers spoken back (Bulbul SHOULD) | L1 (one tap), C-2 | — | ok |
| **C3** Entry-level Android, patchy network | Outbox, small payloads; QA run on the oldest team phone with a throttled network | F6, C-6 | Test note in `docs/` | ok: claim only what the test shows |
| **C4** JanAI Café assisted path | Assisted setup toggle, simulated catalogue import, helper stock check | F8 | — | **weak → ok**: minimal but real |
| **C5** Consent, limited data | Consent screens; audio deleted; receivers never see others' sales | F8; L2 (receiver message) | Privacy test in pytest | strong |
| **C6** Mock integrations labelled | "Simulated" tags in the UI + README list (§6) | every beat with a tag | README list | strong |

### Entrepreneurial

| Line | Feature or artefact | Demo moment | Evidence | Strength |
|---|---|---|---|---|
| **E1** Problem relevance | Desk research (MARKET.md), and the team talked to 4 kirana store owners (16 Dec update) | F10, deck | Cited secondary sources only | **weak** (accepted) |
| **E2** Market | Bottom-up sizing, each shop counted once: ₹702 Cr India, ~₹15 Cr Punjab (ESTIMATE, MARKET.md §8) | deck | Every number cited | ok |
| **E3** Business model | **Two plans (20 Dec, Daivik and Amogh):** (1) distributor plan, the main income: 2 months free, then ₹150 per connected shop per month (starting price, set in the pilot) for distributors above ~₹10 Cr turnover (MARKET.md §4 shows it doesn't pay back for small ones); (2) shop plan: billing, offers and ordering free; Shop Pro (expiry alerts, khata, stock by voice or photo) free for 2 months, then a small monthly fee set in the pilot, because most brands don't take expired stock back (what the 4 owners we met said; not measured). Later: a small cut on near-expiry stock sold through the app. **Alternatives to test:** an outcome-linked fee (a share of stock value moved) and brands as a second payer (ONDC says brands spend ₹200–250 per kirana per month, VERIFIED ONDC claim). All ESTIMATE | F10, C-7 | Desk research only (MARKET.md §4); not validated with distributors | **weak** (accepted) |
| **E4** Scalability | The route is the unit; onboarding through JanAI Cafés; per-shop cost table | deck | Per-shop cost: onboarding ₹250 per active shop (ESTIMATE, MARKET.md §9); speech + infra cost per shop **to be measured** in prompts 14 and 17 | ok |
| **E5** Job creation | Helpers paid ₹100 per onboarded shop + ₹150 if it stays active; ~₹12,750 a month part-time at 3 shops a day (ESTIMATE, MARKET.md §9; benchmark Paytm Service Agent ₹300) | F8, deck | ESTIMATE only (MARKET.md §9) | ok |

### CRITERIA section C demo moments

| Moment | Where in the demo | MUST? |
|---|---|---|
| C-1 Spoken sale + UPI saves the bill | L1, F1 | yes |
| C-2 Ambiguous bill, one tap | L1, F2 | yes |
| C-3 Refuses bread, drafts brand claim | L2, F3 | yes |
| C-4 Manjunatha "only 3", re-plan without re-asking Sri Sai | L3, F4 | yes |
| C-5 Delivery re-orders live; driver confirms; dashboard updates | L3, F4 | yes |
| C-6 Airplane mode, sale, sync | F6 | yes |
| C-7 Impact page + eval results | L3 close (one line), F9 | eval page MUST; impact page SHOULD |

---

## 5. Non-functional targets

| Area | Target | How we check |
|---|---|---|
| Sale latency | UPI notification to saved bill **under 3 s** (p95) on Wi-Fi | Timestamped log over 20 test sales |
| Planner | Plan **under 2 s** for 40 shops | Backtest world in `evals/` |
| Live updates | Event reaches the other surfaces in **under 1 s** on Wi-Fi | Log timestamps |
| Smoothness | **120 Hz, no jank** on the S24 for counter, inbox, route and the re-order animation | Perfetto or Macrobenchmark frame timing |
| Reliability | 0 crashes across 5 full demo runs in a row | Rehearsal log |
| Languages | en, hi from resources (English first; Punjabi removed by ADR-020) | Lint for hard-coded strings |
| Accessibility | 48 dp touch targets, AA contrast, TalkBack labels, font scaling to 200% | Android lint + manual pass; axe on web |
| Privacy and consent | Explicit consent before mic and notification access; audio processed then deleted, never stored; only amount and payer parsed from notifications; a receiving shop never sees another shop's sales; documents are drafts; minimal data | Pytest privacy rule; code review |
| Speech quality | Report item F1 and silent-wrong rate on real clips; no invented target. Baseline: synthetic F1 0.941 (rule parser) | Evals v2 (prompt 17) |
| Low-end | Shop APK run on the oldest team phone with a throttled network | Test note; claim only what it shows |

---

## 6. Simulated vs real

| Integration | Status | UI label |
|---|---|---|
| UPI payment notifications (PhonePe, Google Pay, Paytm, BHIM) | **Real** listener. A recorded run on a real payment is kept as proof | none |
| "Simulated payment" button (demo fallback) | Simulated | "Simulated" tag on the button and on any bill it closes |
| Speech to text (Sarvam, catalogue keyterms) | Real | none |
| LLM parse (NVIDIA NIM), rule parser fallback | Real | none |
| Planner (OR-Tools CP-SAT) | Real | none |
| WebSocket live updates; FCM push | Real | none |
| Tally catalogue import and document export | Simulated file | "Simulated" tag |
| WhatsApp messages to owners | Simulated | "Simulated" tag |
| Lyzr messaging agent | Real if credits arrive, else simulated | "Simulated" tag if simulated |
| Brand claim submission | Draft only | "Draft" |
| Credit notes, invoices, clearance bills | Drafts for the accountant | "Draft for the accountant" |
| Distributor books, shops, batches, selling rates | Synthetic seed | "Synthetic data" tag |
| Impact numbers, backtest | Synthetic | "Synthetic" label |

All of these are listed in the README before submission (prompt 33).

---

## 7. Open questions

### Gaps we can't close without field interviews
The team talked to 4 kirana store owners (16 Dec update); no distributor interviews yet. These stay open; answer any from desk research where a source exists, otherwise state them as assumptions in the deck.
**Kirana owners**
1. Roughly what share of your sales is UPI and what share is cash?
2. How do you note sales today, if at all?
3. Would you keep a phone listening at the counter? What would make you trust it?
4. Who in the shop would answer an offer from the distributor?
5. Would you take near-expiry stock from another shop on the route? At what discount?
6. How many days before expiry do you stop wanting a batch?
7. (Dropped: speech clips are team-recorded, see T2 above.)

**Distributors**
8. What share of purchases do you write off to expiry and damage each year?
9. What are your take-back rules and the brand's claim process? How long do claims take?
10. ₹150 per active shop per month, or a share of the stock value we move: which would you pay, and why?
11. How many shops and routes do you run, and how many stops per day?

**JanAI Café helpers**
12. What would you charge to onboard a shop, and to do a weekly stock check?

### For the official booklet or the organisers
13. Final judging criteria and weightings for the prototype round.
14. Required video length and format.
15. Must the demo use real UPI, or is a labelled simulation enough?
16. Is a deployed URL required?
17. When do Lyzr credits arrive?
18. The prototype-round email or form text, to fill `docs/round2_requirements.md`.

### For the team
19. How many Android phones do we have for the demo? The script needs three (S24 + two) plus a laptop.
20. Which is the oldest team phone, for the low-end test (C3)?

---

## Change log
| Date | Change | By |
|---|---|---|
| 26 Nov 2026 | v1 from prompt 01, after the Codex and Gemini plan review | Parv's session |
| 26 Nov 2026 | No field interviews: E1 and E3 rest on desk research; speech clips team-recorded | Parv |
| 5 Dec 2026 | Punjabi removed from personas, scope, criteria and languages (ADR-020, task c1) | autopilot c1 |
| 5 Dec 2026 | Demo route moved to Bengaluru (Jayanagar to JP Nagar): shop and owner names only, same story and numbers (ADR-021, task c2) | autopilot c2 |
