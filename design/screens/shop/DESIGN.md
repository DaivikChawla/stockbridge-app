# Shop app screens

> **Old look (5 Dec 2026, ADR-021).** These boards use the p07 "Bahi v1" look and were made Hindi-first with Punjabi. **Build to design v2** (`design/v2/README.md`; tokens `design/tokens.json` v2.0.0; logo `design/brand/logo/`). Keep this screen inventory, its flows and states; ignore the colours, type and shapes. Shop, owner, place and distributor names and all numbers here are from the old Patiala demo: take them from the Bengaluru seed instead (`backend/app/seed/`, Route 4, Jayanagar to JP Nagar). Punjabi was removed (ADR-020) and the product is English-first.

**Status:** v1, 27 Nov 2026 (prompt 08). Brand Bahi (`design/brand/BRAND.md`), tokens from prompt 07 (`design/tokens.json` → `web/src/styles/tokens.css`). Owner: Parv.

## How these were made
- **Google Stitch (prompt Step 1) was skipped:** it is a web tool for a person, with no access from this session. Layout ideas were tried in code instead.
- **Claude Design (`/design`) was not available** (as in prompts 06 and 07). Each screen is a static HTML mock-up at **412 × 915 dp** (Galaxy-class; the S24 is 1080 × 2340 px at about 2.6×), styled only with the generated token variables, and rendered headlessly to PNG in light and dark.
- One **board** per screen: its states side by side, plus notes for motion on enter, select and success, and the state rules. Boards are in Hindi (the primary language); `lang-en` and `lang-pa` show Home, the one-tap question and Requests in English and Punjabi.
- All numbers are **synthetic demo data** from `backend/app/seed/` (shops, items, MRPs, lots, selling rates, sample sales) and PRD journeys a to j. **Hindi and Punjabi need native review.**

| Path | What |
|---|---|
| `index.html` | Overview of every board, light/dark switch |
| `<board>-light.png`, `<board>-dark.png` | 17 boards, 34 PNGs (each under 0.5 MB) |
| `STRINGS.md` | Every string per screen in English, Hindi and Punjabi (generated) |
| `src/strings.js` | The single source of copy: `{screen: {key: [en, hi, pa]}}`. Prompt 18 turns it into `values/`, `values-hi/`, `values-pa/` |
| `src/screens.js`, `src/shop.css`, `src/shop.html` | The mock-ups. `shop.html?board=<id>&mode=light|dark[&lang=en|hi|pa]` |
| `render.sh` | Re-renders the PNGs with headless Chrome: `design/screens/shop/render.sh [board …]` |
| `src/strings-md.mjs` | Rebuilds `STRINGS.md`: `node design/screens/shop/src/strings-md.mjs` |

## App structure
- **Navigation bar (5):** Home, Counter, Requests (badge = waiting requests), Stock, Bills. Khata, Reorder, the weekly report and Settings open from Home.
- **Shop type:** body 16, headings Noto Sans SemiBold; Hindi and Punjabi never below 14 with line height 1.5. Money is tabular, Latin digits, Indian grouping (`₹2,160`).
- **One filled button per screen.** Equal answers (the one-tap question) are two tonal buttons of the same weight, because neither is a recommendation.
- **Status = icon + words + container colour** (Saved, Needs answer, Waiting to send, Cash, Couldn't send, 2 days left, Not selling, Lasts ~3 days).
- **Simulated tag** (info container, flask icon) on the catalogue import, the WhatsApp reminder and the demo tools.
- Motion follows BRAND §9: expressive springs from `MotionScheme`; money, error text and the checksum result never bounce; the mic shape is the only looping motion.

## Components used
From `design/COMPONENTS.md`: top app bar (small), navigation bar with badge, segmented button (Auto/Manual, filters), buttons (filled, tonal, outlined, text), cards on `surfaceContainer`, segmented list, bottom sheet, dialog, banner, snackbar, text field, switch, radio rows, stepper, item tiles, transcript block, quantity lines, status tags, loading indicator and skeletons, extended FAB (Khata), progress track (budget).

## Screens

### 01 Onboarding (`onboarding-consent`, `onboarding-setup`)
- **Layout:** full-screen steps, no nav bar. Icon tile, large question, plain body, three short facts with icons, one filled button and one text button (the refusal path). "Step 1 of 3" as text, no numbered circles. A Listen action on each page.
- **Language page:** title in all three scripts; three large rows with a speaker button each; the page reads itself out once.
- **Consent:** microphone (audio never stored, Auto only, turn off any time), payment alerts (only the amount, only PhonePe, Google Pay, Paytm, BHIM; Android opens its settings page), data use (what we keep, who sees it, other shops never see your sales).
- **Assisted setup:** owner or JanAI Café helper; helper ID `JC-PTA-0142` saved with the setup; catalogue from a photo of a distributor bill, **Simulated** (loads the sample Tally file); found items list to check prices.
- **States:** mic refused → "Manual mode it is"; payment alerts refused → type the amount or Cash; photo unreadable → retake hint.
- Strings: `STRINGS.md` → 01 Onboarding.

### 02 Home (`home`)
- **Layout:** shop name and date; today's sales card (total, bill count, UPI vs cash, link to the week); Auto/Manual switch; "Needs you" with at most one request card (filled Open) and one expiring item; Khata and Reorder rows.
- **States:** normal; first day (₹0, one action to the counter); loading (skeletons + loading indicator); couldn't load (last saved numbers with their time, retry, bills still save).
- Strings: 02 Home.

### 03 Counter, Auto mode (`counter-auto`, `counter-outcomes`)
- **Layout:** Auto/Manual switch; listening row (mic shape, "Listening", "audio is not stored"); transcript; heard items as quantity lines (count, name, pack, line amount); payment panel (waiting, possible totals, Cash and Type amount); the UPI amount card when the alert arrives.
- **Outcomes:** saved (success card, items, total, Undo for 10 s, back to listening); **one-tap question** (bottom sheet: amount received, the question read aloud, two equal answers each showing what the rest of the bill becomes, "answer later", "we never save a guess"); **doesn't add up** (error card: received vs heard, Check the bill, Add an item, held under Needs answer); mic failure banner with one tap to Manual; alert not read → Type amount or Cash.
- Examples: ₹50 = 3 Parle-G + Surf ₹20 (match); ₹30 = Surf and Good Day, two fits → question; ₹50 paid vs ₹40 heard → mismatch.
- Strings: 03 Counter.

### 04 Manual mode (`manual`)
- **Layout:** 3 × 3 tiles of the day's most-sold items with MRP; the ninth tile is "Say items"; selected tiles morph rounder and show the count; the bill lines, total and payment panel below.
- **States:** saying items (sheet with live lines), typing the amount (keypad, ₹ fixed), saved. Same three outcomes as Auto.
- Strings: 04 Manual mode.

### 05 Bills (`bills`)
- **Layout:** Today / Yesterday / This week; summary line; list rows (items, time and payment type, amount, status tag). Detail: amount and status, payment source, "items match the amount paid", lines, what was heard, Listen and Change bill.
- **Cash sale:** "Paid in cash?" card with the items, filled "Yes, got ₹28 cash", Change items, and the note that cash bills stay editable (10 of 74 confirmed cash bills were still wrong in the synthetic eval, PRD journey d).
- **States:** empty day.
- Strings: 05 Bills.

### 06 Requests (`requests`)
- **Layout:** cards from the distributor's agent: **Return** (Horlicks 500 g × 9, credit note ₹2,160; Yes, return / Only some / Not now), **Clearance** (Good Day ₹20 × 13 at ₹10, ₹130; outlined only so the screen keeps one filled button), **Refused move** (bread, 2 days left, Britannia claim drafted; information only).
- **Detail:** the question, then what you get, when, why we ask; privacy line; "Ask a question" box (prompt 16); Listen.
- **Only some:** stepper sheet, credit note updates with the count.
- **Receiving shop (Bansal Kirana):** "Add to order" with its own selling rate only, the total and what it leaves of this week's budget. Never the giving shop's name or sales.
- **States:** approved (button morphs to Done, card collapses to a one-line note), empty, couldn't load (States board), saved offline (Network board).
- Strings: 06 Requests.

### 07 Stock (`stock`)
- **Layout:** All / Expiring / Running low; rows sorted by what needs action: expiry tag, "Not selling", "Lasts ~N days" (units ÷ this shop's selling rate). Item detail: on shelf, sold in 30 days, expiry, MRP, batches, the waiting request.
- **Helper stock check:** helper-mode banner with the ID; pick a batch; stepper for the count; "the app expected 14", difference flagged for the distributor; Save count.
- **States:** loading (States board).
- Strings: 07 Stock.

### 08 Khata (`khata`)
- **Layout:** total due; customers sorted by amount with "since" date; extended FAB "New udhar". Ledger: dated lines and payments, Got paid (filled), Send reminder (outlined, WhatsApp, Simulated).
- **States:** empty ("Only you see this"). Customer names are synthetic.
- Strings: 08 Khata.

### 09 Reorder (`reorder`)
- **Layout (Bansal Kirana):** weekly budget card (₹8,000, ₹6,240 spent, bar); suggested lines with cost, days of cover and a stepper; order total and what is left; Send to distributor.
- **States:** over budget (bar and banner in error colour with the amount over, "Send anyway" outlined: the owner decides); sent ("nothing is billed until they confirm with you"); couldn't send → saved on this phone.
- Strings: 09 Reorder.

### 10 Weekly report (`report`)
- **Layout:** Synthetic tag; sales, bills, UPI, cash; one bar per day with the value on the bar (today in primary); stock that would have expired (credit note, claim); how many bills needed a tap. No percentages (BRAND §8). Listen.
- **States:** first week, no report yet.
- Strings: 10 Weekly report.

### 11 Settings (`settings`)
- **Layout:** language, how bills are made, permissions with Turn off, what we keep, JanAI Café helper mode, demo tools (Simulated).
- **States:** withdraw-mic dialog (says what still works); demo tools: Simulated payment buttons (₹50, ₹30, ₹38, ₹10) and the shop picker for the second phone.
- Strings: 11 Settings.

### 12 Network lost and back (`network`)
- Offline banner (pushes content down, never covers the counter); a cash bill "Saved on this phone"; an approval saved on the phone; back online snackbar "4 bills sent"; one bill "Couldn't send" with Send again.
- Strings: 12 Network.

### States board (`states`)
Loading (skeletons + loading indicator), empty (what will appear + the one next step) and error (what still works + retry) as used on every screen. Each screen's empty and error copy is in `STRINGS.md` (`*_empty_*`, `*_err*`, `*_error_*`).

## Rules checked
Tokens only (the mock-up CSS uses `--sb-*` variables; no raw hex). One filled button per screen. Status with icon and words. Touch targets 48 dp or more (tiles 88, answers 112, steppers 64). Hindi ≥ 14 px. Light and dark. No accent bars, glows, gradients, decorative pill rows, uppercase eyebrows, emoji icons, numbered circles or em dashes in UI copy. Receivers never see another shop's sales. Every simulation labelled.

## Open
- Native review of Hindi and Punjabi (`STRINGS.md`), including the one-letter weekday labels on the report.
- Punjabi for the screens outside the three variants ("–" in `STRINGS.md`), in prompt 18.
- Check 200 % font scaling on the device in prompt 18: the mock-ups are at 100 %; lines are built to wrap, not truncate.
- Test the counter on the S24 and a cheap phone in daylight.
