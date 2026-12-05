# Delivery app screens

> **Old look (5 Dec 2026, ADR-021).** These boards use the p07 "Bahi v1" look and were made Hindi-first with Punjabi. **Build to design v2** (`design/v2/README.md`; tokens `design/tokens.json` v2.0.0; logo `design/brand/logo/`). Keep this screen inventory, its flows and states; ignore the colours, type and shapes. Shop, owner, place and distributor names and all numbers here are from the old Patiala demo: take them from the Bengaluru seed instead (`backend/app/seed/`, Route 4, Jayanagar to JP Nagar). Punjabi was removed (ADR-020) and the product is English-first.

**Status:** v1, 27 Nov 2026 (prompt 09). Brand Bahi (`design/brand/BRAND.md`), tokens from prompt 07 (`design/tokens.json` → `web/src/styles/tokens.css`), visual language and method from the shop app screens (prompt 08, `design/screens/shop/`). Owner: Parv.

## How these were made
- **Google Stitch was skipped** (a web tool for a person, no access from this session) and **Claude Design (`/design`) was not available**, as in prompt 08.
- Each screen is a static HTML mock-up at **412 × 915 dp** (Galaxy-class), styled only with the generated token variables, rendered headlessly to PNG in light and dark. `src/delivery.css` imports the shop mock-up CSS, so both apps share the phone frame, app bar, cards, lists, steppers, sheets, banners and snackbars; it adds only the route pieces and the outdoor sizes.
- One **board** per screen: its states side by side, plus motion notes (enter, select, success) and state rules. The re-plan board adds a timed **motion strip**. Boards are in Hindi (the primary language); `lang-en` and `lang-pa` show Today, Route and the pick-up count in English and Punjabi.
- The route is the seed's **synthetic** Route 4 (`backend/app/seed/demo_data.py`, PRD journeys e, f, g): Gupta Distributors, Tuesday 1 Dec, driver Gurpreet (synthetic name). Neighbourhood names are real Patiala areas; the shop placements are invented. **Hindi and Punjabi need native review.**

| Path | What |
|---|---|
| `index.html` | Overview of every board, light/dark switch |
| `<board>-light.png`, `<board>-dark.png` | 10 boards, 20 PNGs (each under 0.5 MB) |
| `STRINGS.md` | Every string per screen in English, Hindi and Punjabi (generated) |
| `src/strings.js` | The single source of copy: `{screen: {key: [en, hi, pa]}}`. Prompt 18 turns it into `values/`, `values-hi/`, `values-pa/` |
| `src/screens.js`, `src/delivery.css`, `src/delivery.html` | The mock-ups. `delivery.html?board=<id>&mode=light|dark[&lang=en|hi|pa]` |
| `render.sh` | Re-renders the PNGs with headless Chrome: `design/screens/delivery/render.sh [board …]` |
| `src/strings-md.mjs` | Rebuilds `STRINGS.md`: `node design/screens/delivery/src/strings-md.mjs` |

## The route on the boards
| # | Shop | Kind | Items (before → after the re-plan) | Papers |
|---|---|---|---|---|
| 1 | Sharma General Store | Pick-up | Horlicks 500 g 5 → **9** (B2307), Good Day ₹20 × 13 (G0418) | Credit note CN-0412, clearance bill CB-0087 |
| 2 | Verma Mart | Pick-up | Dettol soap 75 g × 19 (D554) | Credit note CN-0413 |
| 3 | Sethi General Store | Drop | Dettol × 19 | Invoice INV-2291 |
| 4 | School Road Store | Drop | Horlicks 2 → **6** | Invoice INV-2292 |
| 5 | Bansal Kirana | Drop | Horlicks × 3, Good Day × 8 | Invoice INV-2293 |
| 6 | Arora Kirana | Drop | Good Day × 5 | Invoice INV-2294 |

Moves follow PRD journey e step 3 and f (Horlicks 9 → Bansal + School Road, Dettol 19 Verma → Sethi, Good Day 13 → 8 Bansal + 5 Arora). Journey g's re-plan: Bansal took only 3, School Road said yes to 4 more. About 18 km and the minutes per leg come from the seed's km grid (synthetic). The board's variant frame has Arora saying no before the pick-up; Day end has Arora saying no at the shop, so 5 Good Day go back to the godown.

## App structure
- **No navigation bar.** The app is one flow: Today → Route → Stop → back to Route; Day end, Settings and language are in the overflow menu. Fewer targets for one hand.
- **Outdoor sizes:** the one filled action per screen is 64 dp tall and full width at the bottom (thumb reach); count steppers 72 dp; item counts 26 to 48 px; stop names 17 px SemiBold; Hindi and Punjabi never below 14 with line height 1.5.
- **Status = icon + words + container colour:** Done, Retry later, Changed, Removed, Waiting to send, Couldn't send, Batch checked.
- **Pick-up vs drop:** an up arrow and the word for pick-up, a down arrow and the word for drop, on every row.
- **The driver never sees prices, sales or selling rates** (driver projection allow-list, ARCHITECTURE §5.3). Papers show type and number only, each marked "Draft for the accountant · shop copy".
- **Counter privacy:** a stop screen shows only that stop. Route changes and other shops' names appear on the Route screen only, never over a stop the owner may be looking at.
- **Colour roles:** primary container for the current stop, tertiary container for what changed, success for done, warning for retry and mismatch, info for waiting to send, error for couldn't send and shop closed.
- **Map:** MapLibre in the app; the boards draw the route with token colours instead of map tiles. Numbered pins are the stop order (the same number as the list), not decoration. Directions hands off to Google Maps by intent (no SDK).
- Motion follows BRAND §9 with `MotionScheme.expressive()`: counts and numbers never bounce; shape morphs on confirm; one medium haptic for a route change, a confirm haptic for the owner's tap.

## Components used
From `design/COMPONENTS.md`: top app bar (small, with back and call), cards on `surfaceContainer`, segmented list (stop rows, item lines, papers), stepper (large), bottom sheet (directions, problem choices, code), banner (offline, error), snackbar, radio rows, text field, checkbox, status tags, loading indicator and skeletons, keypad. New for this app: stop row (sequence tile + name + kind + items + status), current-stop card (expanded row with two actions), re-plan banner (tertiary), count card (stepper + batch question), drawn route map.

## Screens

### 01 Today (`today`)
- **Layout:** route name and date; stops card (6 stops, 2 pick-ups, 4 drops, about 18 km); tiles for units to pick up (37) and drop (37), papers to hand over (7); the first two stops in order with Listen and "4 more stops · see all"; "the route can change during the day"; **Start route**.
- **First run:** location consent: why, only between Start route and Finish day, shops see only the arrival time, turn off any time; refusal still works (the office sees each stop when it is done).
- **States:** loading (skeletons + loading indicator), no route today (next route date, call the office), couldn't load (route saved on the phone at 8:52, can start offline; PRD g step 1).

### 02 Route (`route`)
- **Layout:** drawn route map (godown square, numbered pins, van dot, my-location and collapse buttons); stop list in the planner's order; the current stop expanded with items, minutes and km, address, **I've arrived** (filled) and **Directions** (outlined). Done stops fold into one row mid-route.
- **Directions:** sheet with the shop, address and time; Directions opens Google Maps; Call shop.
- **States:** done (tick, low surface), retry later (warning), changed (tertiary), removed (struck through).

### 03 Stop (`stop-pickup`, `stop-drop`)
- **Pick-up (Sharma):** arrived (what to take, papers, Report a problem, Start counting) → count (large stepper per item prefilled with the plan, "Is the batch on the pack B2307?" Yes, same / Different, a "Counted" tick per line; Send stays off until every line is ticked) → **Send count to owner** → waiting ("Ask them to tap Confirm"; the shop app shows "Driver counted 9 Horlicks. Confirm?"; Change count; code fallback) → owner confirmed (success card, tick the papers, Next stop).
- **Drop (Bansal):** count what you give (no batch question: the pick-up checked it) → code sheet when the owner's phone is not there (needs a backend endpoint) → delivered.
- Only the owner's tap moves stock (ARCHITECTURE §6). Changed lines show the old number struck through.
- **States:** waiting more than 3 minutes → Call and Owner is not there; different batch → flagged for the office.

### 04 Live change (`replan`)
- **Layout:** before; the change arriving (tertiary banner "Route changed: School Road Store said yes to 4 more Horlicks, the ones Bansal Kirana didn't take.", Got it, Listen; changed rows tinted with old → new); what changed (per stop, approved by both owners, time); a variant where Arora refuses before the pick-up (Arora removed, Sharma's Good Day 13 → 8).
- **Motion strip:** 0 ms one haptic + banner pushes in (spatial default 0.8 / 380); +80 ms changed rows cross-fade to tertiary, rows are shared elements keyed by stop id and slide to new places; +160 ms old count struck, new count rolls (effects fast, no bounce); +200 ms map pins ring, a removed pin shrinks and the line re-joins (spatial slow); Got it collapses the banner, the tint stays until the stop is done; reduced motion → 150 ms cross-fade.
- Only committed changes reach the driver, so there is no "waiting for approval" state. The current stop never moves while the driver is at it.

### 05 Exceptions (`exceptions`)
- **Report a problem** sheet: Shop is closed, Owner is not there, Count doesn't match, Owner says no.
- **Shop closed:** try again at the end of today's route or next visit (Thursday), add a photo, Send report. Stock stays on the van.
- **Count doesn't match:** you counted 7, the plan says 9, optional reason; Send 7 to owner; the office gets a report and the planner adjusts the receivers.
- **Owner says no:** "Don't argue"; reasons; the units go back to the godown; snackbar "Report sent. Sent to Gupta Distributors".
- API: `POST /v1/stops/{id}/fail` with `shop_closed`, `owner_absent`, `other` (refusal, with the chosen text); mismatch is the delivery `discrepancy` status.

### 06 Day end (`dayend`)
- **Layout:** route done (5 of 6 stops, 1 report); picked up 41, dropped 36, papers 6 / 7; bring back to the godown (5 Good Day, Arora said no); sync status; Finish day (turns off location sharing).
- **Still sending:** 2 not sent yet with what they are; Finish anyway (outlined); the outbox keeps sending.

### 07 Offline (`offline`)
- Count saved on the phone ("will send when online"); the route keeps working with "Waiting to send" on the stop; back online snackbar "2 sent"; a change that came while offline is shown after the outbox sends; Couldn't send with Send again.

### Languages (`lang-en`, `lang-pa`)
Today, Route and the pick-up count in English and Punjabi (Gurmukhi).

## Rules checked
Tokens only (the mock-up CSS uses `--sb-*` variables; no raw hex). One filled button per screen. Status with icon and words. Touch targets 48 dp or more (main action 64, steppers 72, choices 72, keypad 60). Hindi ≥ 14 px. Light and dark. No accent bars, glows, gradients, decorative pill rows, uppercase eyebrows, emoji icons, decorative numbered circles or em dashes in UI copy. Consent before location. No prices or other shops' sales for the driver. Drafts labelled.

## Open
- **Confirm by code** needs an endpoint (not in `openapi.json`); until then the app hides it and "Owner not there → Retry later" is the path. A contract change goes through `docs/DECISIONS.md`.
- **Refusal reason:** sent as `other` with text; a dedicated `owner_refused` reason in `StopFail` would make the dashboard clearer (small contract change, same process).
- **Batch scanning** is drawn as a yes/no check; a barcode scanner would add ML Kit, a stack change, so it is not drawn.
- Native review of Hindi and Punjabi (`STRINGS.md`); Punjabi for the screens outside the three variants, in prompt 18.
- Report a problem from the Route card (closed shop before arriving): add as an overflow item on the current-stop card in prompt 18.
- Check 200 % font scale and sunlight legibility on the S24 in prompt 18 (the mock-ups are at 100 %).
