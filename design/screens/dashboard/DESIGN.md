# Distributor dashboard screens

> **Old look (5 Dec 2026, ADR-021).** These boards use the p07 "Bahi v1" look and were made Hindi-first with Punjabi. **Build to design v2** (`design/v2/README.md`; tokens `design/tokens.json` v2.0.0; logo `design/brand/logo/`). Keep this screen inventory, its flows and states; ignore the colours, type and shapes. Shop, owner, place and distributor names and all numbers here are from the old Patiala demo: take them from the Bengaluru seed instead (`backend/app/seed/`, Route 4, Jayanagar to JP Nagar). Punjabi was removed (ADR-020) and the product is English-first.

**Status:** v1, 27 Nov 2026 (prompt 10). Brand Bahi (`design/brand/BRAND.md`), tokens from prompt 07 (`design/tokens.json` → `web/src/styles/tokens.css`), visual language and method from the shop and delivery app screens (prompts 08 and 09). Owner: Parv.

## How these were made
- **Google Stitch was skipped** and **Claude Design (`/design`) was not available**, as in prompts 08 and 09.
- Each screen is a static HTML page styled only with the generated token variables through `design/system/sheet.css`, the same base as the kitchen sink and both phone apps. It is rendered headlessly to PNG. The layout is real responsive CSS, so the PNGs are a working sketch of prompt 19's build: a **sidebar at 1440 px**, a **navigation rail at 1280 px**, and a **top bar with one bottom action at 390 px** (the glance view).
- **Folder:** the prompt file says `design/screens/web/`; the session brief named `design/screens/dashboard/` to match `shop/` and `delivery/`. This is the dashboard's only screens folder.
- **Data:** the seed's **synthetic** Route 4 (`backend/app/seed/demo_data.py`): Gupta Distributors, 8 shops, godown at Sanauri Adda. The story follows PRD journeys e, f and g and is the same one the shop and delivery boards tell. Neighbourhoods are real Patiala areas; the map is drawn, not to scale. Eval numbers are copied from `backend/evals/results/capture_rules.json` and `backtest.json`, each shown with its file. **All Hindi and Punjabi need native review.**

| Path | What |
|---|---|
| `index.html` | Overview of every screen, light/dark switch, 1280 px under each, 390 px and languages at the end |
| `<screen>-light.png`, `<screen>-dark.png` | 12 pages at 1440 px |
| `<screen>-1280-light.png` | The same pages at 1280 px |
| `overview-390-*.png`, `agent-390-*.png` | Glance views at 390 px, light and dark |
| `zoom200-light.png` | Overview at 200 % zoom (720 CSS px, scale 2): it reflows to the glance view |
| `lang-hi-light.png`, `lang-pa-light.png` | Overview in Hindi, Agent run in Punjabi |
| `STRINGS.md` | Every string in English, Hindi and Punjabi (generated, 434 strings) |
| `src/strings.js` | The single source of copy: `{screen: {key: [en, hi, pa]}}`. Prompt 19 turns it into `web/messages/{en,hi,pa}.json` |
| `src/screens.js`, `src/dashboard.css`, `src/dashboard.html` | The mock-ups. `dashboard.html?screen=<id>&mode=light\|dark[&lang=en\|hi\|pa]`; the window width picks the layout |
| `src/check.mjs` | Fails if a string lacks a language, a key is unknown, or the CSS/JS has a raw hex colour or an em dash. `render.sh` runs it first |
| `render.sh`, `src/frame.html` | Re-renders the PNGs with headless Chrome (390 px views through a 390 px iframe, because headless Chrome lays out at 500 px minimum), then pngquant: `design/screens/dashboard/render.sh [screen …]` |

## The story on the screens (synthetic)
| When | What happens | Where it shows |
|---|---|---|
| Mon 10:02 | Rakesh Gupta runs the agent. **Detect:** 5 lots won't sell before expiry, ₹5,018 (Horlicks 9 × ₹240, Bournvita 7 × ₹232, Dettol 19 × ₹39, Bread 8 × ₹34, Good Day 13 × ₹17) | Overview KPI, At-risk lots |
| 10:02 | **Refuse:** Bread 400 g at Sharma, 2 days left; brand claim BC-0031 ₹272 | Refusal card on Overview and Agent run (PRD MUST: visible without opening the trace) |
| 10:02 | **Plan** (CP-SAT): 7 moves for 4 lots | Agent run flow |
| 10:03 to 10:26 | **Ask** 7 owners. Sharma, Gill, Verma, Sethi yes; Bansal **only 3** of 7 Horlicks; Arora **declines** Bournvita, takes 5 Good Day | Agent run (live), Approvals |
| 10:26 | **Remember** the cap and the no; **re-plan**: School Road +4 Horlicks, Kaur 4 Bournvita; Sharma and Gill **not asked again** | Agent run (live) |
| 10:31 | **Commit** 5 moves with both yeses: CN-0412, CN-0413, CB-0087, INV-2291 to 2294; Tuesday's route to the driver | Documents, Delivery |
| Tue 9:12 | School Road says yes on the way: route changes live, Sharma pick-up 5 → 9, School Road drop 2 → 6, INV-2292 → ₹1,440 | Agent run (done), Delivery, Overview |
| Tue 10:05 | Van at stop 3 (Sethi). Kaur still hasn't answered (Thursday's van) | Overview "Needs you", Approvals |

Committed: 41 units, ₹3,122 kept from expiry at distributor price; ₹4,050 and 45 units if Kaur says yes. 3 Bournvita stay at Gill, flagged for next week.

## Layout and language
- **A ledger, not a SaaS admin.** Ruled panels (`surfaceContainerLowest` with an `outlineVariant` hairline) on the paper surface; tables with ruled rows and a double rule above totals; tabular, right-aligned numbers; no shadows, no accent bars. KPIs sit in **one ruled strip** with five cells, not five cards.
- **Same family as the phone apps:** the same tags (icon + word on a container), segmented filters, buttons (one filled per page), status colours, the tertiary "changed" role from the delivery app, the drawn route with numbered pins, Noto Sans in all three scripts, Fraunces only in the wordmark.
- **Colour roles:** info = refused (refusal card, brand claim); warning = won't sell in time; error = running out or declined; success = said yes, on track; tertiary = changed or new in round 2; primary container = current stop; secondary container = selected row or nav item. Every one carries an icon and a word too.
- **Synthetic, Indicative and Simulated** tags appear on every page header that has such numbers, under the KPI strip, on each eval section, on WhatsApp and on the Tally export.
- **Targets** are 48 px or more (buttons, filters, chips, nav, text buttons). Hindi and Punjabi never below 14 px with line height 1.6.

## Screens
### 01 Overview (`overview`)
Refusal card on top; KPI strip (stock at risk ₹5,018, moving this week 41 units, expiry avoided ₹3,122, waiting for owners 1, stock-outs flagged 2) with one Synthetic caption; the route today (drawn map, shops coloured by their worst lot with an icon in the pin and a legend; Thursday's Gill → Kaur leg dashed); **Needs you** (Kaur not answered → Remind; 3 Bournvita with no taker → Next week; Bansal running out → Add to order); latest trace steps. **Run agent** is the one filled button. 390 px: KPIs 2 × 2 with the first full width, Needs you, the map, Run agent pinned at the bottom.

### 02 Route twin (`twin`)
Shops × items. **Each cell is one lot:** units with a state icon, expiry date, batch, sells per day, then days of stock or what is happening to it ("moving today", "clearance", "brand claim"). Empty-but-sold cells show 0 and the rate (running out in error colour); unstocked cells are blank. A live line shows the last sale. The **shop drawer** (Sharma) lists lots by batch and expiry with their treatment and a 14-day selling-rate chart for Parle-G with today's bar counting live. Privacy line: only the distributor sees every shop's sales.

### 03 At-risk lots (`lots`)
Segmented filter: All 5, Take back 3, Clearance 1, Refused 1, Too far out 0. Table: lot and holder, units that won't sell of units held, expiry and days left, treatment tag plus where it goes, **why in one plain sentence**, value; total ₹5,018 under a double rule. The "Too far out" empty state and how treatment is chosen (30-day return window, 7 days to sell, 90-day horizon from `twin.Policy`).

### 04 Agent run, the hero (`agent`, `agent-done`)
- **Status bar** in plain words ("Bansal said only 3 and Arora said no. Re-planning around them without asking Sharma or Gill again.").
- **The plan as a flow:** lots on the left, receiving shops on the right, line width = units. Approved lines success, "only 3" tertiary, declined error dotted with ✕, round-2 lines tertiary dashed with "?" until answered. The refused lot sits in the column with no line out.
- **Owners' answers, move by move:** each move has **two gates**, giving shop and receiving shop, each with icon, word and time ("Not asked again" for a giver who already agreed), and a state: Both said yes, Waiting for receiver, Dropped, Committed. Tag: "Moves only when both say yes".
- **Trace:** detect, refuse, plan, ask, answers, remember, re-plan, commit, route, in plain English with times. Live state ends with "Re-planning…"; the done state adds School Road's yes and the live route change, tinted as new.
- 390 px: the flow becomes the move list with both gates per move.

### 05 Approvals (`approvals`)
Every question (12): shop, what was asked, sent, answer tag, channel and time. Kaur's open question is highlighted with Call owner; the header action is **Remind Kaur now**. WhatsApp fallback panel (**Simulated**) with the message and one-tap replies; the rules the agent keeps (never re-ask a giver who agreed; a no is remembered 7 days; a smaller amount is a new question, never a silent cut).

### 06 Documents (`documents`)
Filter by type; table of 9 drafts (2 credit notes and Gill's waiting for Kaur, 1 clearance bill, 4 invoices with INV-2292 "Updated 9:12", brand claim BC-0031). Preview of CN-0412 on paper with **Draft for the accountant**, from/to, line with batch and expiry, reason, total under a double rule, GST note, when it becomes final. **Export for accountant** (Tally XML, **Simulated**).

### 07 Delivery (`delivery`)
Banner: the route changed at 9:12 while the van was on the way, both owners approved. Stop table in the planner's order with pick-up/drop, items (old counts struck: 5 → 9, 2 → 6), papers, status (Owner confirmed 9:31 and count matched; At the shop now, waiting for the owner's tap; Changed 9:12; ETAs). Live map with numbered pins (done, current with ring, changed), van, location-sharing note; Thursday's leg.

### 08 What-if (`whatif`)
Sliders (demand change −30 %, delivery delay) and a shop-closed choice (Kaur). Result: expiring in 90 days if nothing moves vs with the plan (₹5,125 / 60 units vs ₹2,164 / 22 units), the change against today in one sentence, and paired bars by item. **Synthetic** and **Indicative**; hand-computed from the seed rates for the mock-up, the build reruns the planner.

### 09 Impact and evals (`impact`)
This route this week; **Capture** (file and sample: 300 synthetic bills, 224 UPI): silent-wrong UPI bills 56 → 1 of 224, 22 asked the owner instead; item F1 0.941, precision 0.996, recall 0.891. **Backtest** (5 seeds, 40 simulated shops, 90 days): expired value ₹3,294 → ₹562 (82.9 % less), lost sales −6.2 %, 94 moves, 188 owner questions, 7 brand claims. **Real speech** (team-recorded clips, due 4 Dec) and **Latency**: "Pending, no claim made", with the slots that will be filled. Nothing is shown that was not measured.

### 10 Settings (`settings`)
Policy (return window 30 days, 7 days left to sell, clearance 50 % of our price, look ahead 90 days, remind after 2 hours). Consent records per shop (counter mic, payment alerts, date, recorded by owner or JanAI Café helper; "Manual mode only" where the mic was not given; audio never stored). Who can sign in (owner, staff, helper) read-only: demo login only in the prototype (PRD OUT).

### States and motion (`states`)
Empty (no lots at risk), loading (skeleton rows with the loading indicator, no spinner over a table), error (server unreachable, showing the twin from 10:41, Try again) and stale (live updates paused), success toast and a running status bar, **planner fallback** (CP-SAT timed out, the greedy planner used the same rules; owners asked the same way), and the motion table.

## Motion (Motion for React, `web/src/styles/motion.ts` springs)
| What changes | How | Reduced motion |
|---|---|---|
| A number (KPIs, totals) | Counts to the new value, effects default, never overshoots | 150 ms cross-fade |
| A table re-sorts (lots, approvals) | Rows slide to new places (layout animation, spatial default) | Cross-fade |
| The plan re-flows | Declined line fades to dotted; new lines draw left to right (spatial slow); widths ease to new units; labels count | Cross-fade |
| An owner answers | Gate icon morphs from clock to tick or cross; row tint cross-fades (effects default); a toast names the shop | Cross-fade |
| A trace step arrives | Pushes in at the bottom (spatial default); the live step is the only moving thing and stops when the run stops | Appears |
| The route changes | Changed stops tint tertiary; old count struck, new count rolls in; pins ring once | Cross-fade |

No looping animation at rest; nothing animates on hover beyond colour.

## Rules checked
`src/check.mjs`: 434 strings in en, hi, pa; no raw hex; no em dashes in copy. One filled button per page (none on the live Agent run, where the only action is Pause). Status = icon + word + container. 48 px targets. Light and dark. 200 % zoom reflows. No accent bars, glows, gradients, decorative pill rows, uppercase eyebrows, emoji, decorative numbered circles (map and stop numbers are the stop order), 3-card feature rows or placeholder avatars. Synthetic and simulated things are labelled. The receiving shop's view is not shown here; the dashboard is the distributor's.

## Open
- **Hindi and Punjabi** need native review (`STRINGS.md`).
- **What-if numbers** are hand-computed for the mock-up; prompt 19 needs a what-if endpoint that reruns the planner with changed rates (not in `openapi.json` yet; a contract change goes through `docs/DECISIONS.md`).
- **Remind now** and **Call owner** need a reminder endpoint; WhatsApp stays simulated.
- **Real speech and latency** fill in after prompt 17.
- Check the drawn map against the MapLibre base style chosen in prompt 25.
