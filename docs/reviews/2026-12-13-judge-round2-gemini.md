# Hackathon Judge Review — Round 2 (Gemini)

**Reviewed:** 13 Dec 2026 (cold 5-minute walkthrough across README, pitch deck, live web dashboard at `https://stockbridge-three.vercel.app`, and both Android apps on the connected Samsung Galaxy S24 against `https://stockbridge-api-ur2b.azurewebsites.net`).  
**Screenshots:** [`docs/reviews/judge-round2/`](judge-round2/) (`01-web-signin.png` through `16-delivery-stop1-duplicate-sku.png`).

---

## (a) One-sentence summary of what Stockbridge does

Stockbridge pairs a kirana counter's spoken orders and UPI payments to track live shop stock by batch and expiry, then runs an AI agent that refuses unsellable near-expiry transfers, asks both shop owners to approve viable shop-to-shop moves, drafts accountant paperwork, and dispatches the pick-ups and drops on the distributor's delivery van.

---

## Prioritised Findings (Top 22 concrete items — covering (b) confusion, (c) text/labels/UI cuts & renames without removing features, (d) `playbook/CRITERIA.md` score lifts, and (e) bugs hit)

### 1. [Bug · Shop App · `C2` / `C3` / Accessibility] Dark-mode black-ink text on dark navy background makes 3 of 5 Shop tabs unreadable
- **Where:** Shop app (`9000000101`) → **Stock**, **Counter**, and **Bills** tabs ([`12-shop-stock-dark-contrast-bug.png`](judge-round2/12-shop-stock-dark-contrast-bug.png), [`13-shop-counter-dark-contrast-bug.png`](judge-round2/13-shop-counter-dark-contrast-bug.png), [`14-shop-bills-dark-contrast-bug.png`](judge-round2/14-shop-bills-dark-contrast-bug.png)).
- **Exact text / element:** Heading `"Sri Sai Super Mart"`, `"Stock · Sunday 13 Dec, 2:20 AM"`, `"On your shelf"`, `"Packs left"`, SKU names & pack counts (`Bread 400 g`, `12`, `Good Day ₹20 pack`, `20`, `Horlicks 500 g`, `9`), Counter tiles (`Parle-G`, `Maggi`, `Lay's`, `₹10`, `Most sold`), and Bills rows (`"Bills"`, `"6 bills · ₹1,580"`, `"Yesterday"`, `"2 Dairy Milk, 3 Parle-G..."`, `"₹340"`). On a phone in system Dark mode (`Theme: Like the phone`), these text elements render in near-black ink (`#1E2230`) on dark navy cards (`#1E2230`/`#252A3A`), failing WCAG AA contrast and looking broken.
- **Suggested change:** Replace hardcoded `Ink` text/icon colours on `Stock`, `Counter`, and `Bills` with adaptive theme tokens (`MaterialTheme.colorScheme.onSurface` / `onSurfaceVariant`) so light and dark themes both stay crisp.

### 2. [Bug · Shop App · `C2` / `T3`] Offer detail screen clips privacy guarantee behind Android navigation bar
- **Where:** Shop app → `Requests` → `Horlicks 500 g` Offer / Stock chit ([`11-shop-offer-clipped-privacy.png`](judge-round2/11-shop-offer-clipped-privacy.png)).
- **Exact text / element:** Bottom line `"Other shops never see your sales, and you never..."` is sliced in half vertically behind the bottom gesture bar.
- **Suggested change:** Make the `Offer` detail column vertically scrollable with `navigationBarsPadding()` / bottom content padding so the full privacy rule is readable on 1080×2340 phones.

### 3. [Confused / Score Lift · Web · `A4` / `A5` / `C.Demo #4`] "One shop takes fewer" preset is missing from the `Answer for owners` drawer, hiding the signature re-plan story
- **Where:** Web dashboard `/agent` → `Answer for owners [Simulated]` drawer ([`05-web-owners-drawer.png`](judge-round2/05-web-owners-drawer.png)).
- **Exact text / element:** Only `"Say yes to all 9"` appears at the top of the sheet. A judge with 5 minutes clicks `"Say yes to all 9"`, skips straight to `v1` committed (`Not asked again: 0`), and **never witnesses** the flagship `Manjunatha: "Only 3"` memory + live re-plan + Delivery route update (`C.Demo #4` / `A4` / `A5` in `playbook/CRITERIA.md`).
- **Suggested change:** Add a second top preset button next to `"Say yes to all 9"` — e.g., `"Demo: Manjunatha takes only 3 (shows re-plan)"` — that sends the partial answer so judges see `"Heard"` → `"Re-planned"` → `"Not asked again: 2"` in one click. Keep all 9 per-question controls below.

### 4. [Confused / Bug · Web · `T3`] `Answer for owners` drawer stays open saying `"No owner has a question waiting."` after clicking `Say yes to all 9`
- **Where:** Web dashboard `/agent` → `Answer for owners` drawer immediately after submission.
- **Exact text / element:** Clicking `Say yes to all 9` submits immediately, updates the page behind the scrim, but leaves the drawer stuck open showing `"No owner has a question waiting."` until you manually tap `Close` (`×`).
- **Suggested change:** Auto-close the drawer after `"Say yes to all 9"` completes and show a brief confirmation toast (`"9 demo answers saved · Plan committed"`). Keep the `Answer for owners` button secondary or disabled (with tooltip `"No questions waiting"`) once `0 waiting` (`Approvals` top-right and `/agent` header) instead of keeping an active CTA when empty.

### 5. [Confused · Web · `T1` / `T3`] Plan valuation discrepancy between `/agent` (`₹4,655`) and `/whatif` (`₹4,746`) is never explained
- **Where:** Web `/agent` (`"Approved to move ₹4,655"`) + `/overview` (`"₹4,655"`) vs `/whatif` (`"Kept from expiry ₹4,746"`) ([`06-web-route-done.png`](judge-round2/06-web-route-done.png), [`07-web-whatif-discrepancy.png`](judge-round2/07-web-whatif-discrepancy.png)).
- **Exact text / element:** Pre-run `/agent` starts with `"5 lots worth ₹5,018"`. Post-run, `/agent` shows `₹4,655` moving + `₹272` brand claim (`= ₹4,927`, missing `₹91`), while `/whatif` shows `₹4,746` + `₹272` (`= ₹5,018`).
- **Suggested change:** Add a 1-line inline note under `/agent`'s `₹4,655` (`"Transfer value ₹4,655 (cost ₹4,746)"`), and also show an `"In-flight / waiting"` ₹ amount between `Run agent` and owner answers so ₹5,018 doesn't vanish to ₹0 + ₹272 while owners are deciding ([`03-web-waiting-owners.png`](judge-round2/03-web-waiting-owners.png)).

### 6. [Confused · Delivery App + Web · `T3`] Pickup stop splits identical `Horlicks 500 g` (`Batch B2307`) into `6` and `3` without destination labels, and asks driver to `"Count what you hand over"` at a pick-up stop
- **Where:** Delivery app `Today` & `Stop 1` (`Sri Sai Super Mart`) ([`15-delivery-today-route.png`](judge-round2/15-delivery-today-route.png), [`16-delivery-stop1-duplicate-sku.png`](judge-round2/16-delivery-stop1-duplicate-sku.png)) and Web `/delivery`.
- **Exact text / element:** Route card reads `"Pick up 6 Horlicks 500 g, 3 Horlicks 500 g, 13 Good Day ₹20 pack"`; Stop 1 heading reads `"Pick up here"` followed immediately by `"Count what you hand over"`, then renders two stacked identical cards (`Horlicks 500 g / Batch B2307 / 6 of 6 agreed` and `3 of 3 agreed`), disabled `"Send count"` button at bottom, and `"Handed over. The owner sees it on their phone."` under unchecked document checkboxes (`CLR-101`, `CN-101`, `CN-102`).
- **Suggested change:** Label each split card with its destination (`"6 of 6 · for Manjunatha Provisions"`, `"3 of 3 · for New Hira Provisions"`), change `"Count what you hand over"` on pick-up stops to `"Count what you pick up"`, change checkbox subtext to `"Mark handed over (owner sees it on their phone)"`, and explain under disabled `Send count`: `"Check batch match and documents above to enable."`

### 7. [Confused · Web · `T1`] Version number mismatch: `/agent` says `v1` while `/delivery` and `/overview` say `plan version 4` / `version 4`
- **Where:** Web `/agent` (`"How the plan changed"` → `v1`) vs `/delivery` (`"plan version 4"`) and `/overview` (`"updated (version 4)"`).
- **Exact text / element:** Same committed run displays `v1` in Route book history and `version 4` on the van route.
- **Suggested change:** Use one consistent label (or clarify `"Agent cycle v1 · Route v4"` on both pages) so judges don't assume stale or mismatched state.

### 8. [Bug / Confused · Web · `C6`] Leftover `"JanAI Café"` & awkward typos remain in `/settings?view=simulated` and `/whatif`
- **Where:** Web `/settings?view=simulated` (`Bill photo reading`) and `/whatif` (`With the agent` + move rows) ([`07-web-whatif-discrepancy.png`](judge-round2/07-web-whatif-discrepancy.png)).
- **Exact text / element:**
  1. Settings → Simulated: `"At JanAI Café setup a sample bill is read instead of the photo"` (never defines JanAI Café for a judge who skipped deck slide 11, and reads like stray project boilerplate; Shop sign-in also says `"JanAI Café helpers"` with no explanation).
  2. What-if summary: `"₹4,746 of it rests on Simulated yeses, not owners'"` (dangling possessive `owners'`).
  3. What-if rows: `"13 approved to move on a Simulated yes [Simulated]"` (repeats `Simulated` twice on one line) alongside `"₹221 ₹0"` / `"13 units would expire"` (still reads `"would expire"` after crossing out ₹221!) and `"Planned in 0 s."`.
- **Suggested change:** Clarify `"Assisted setup"` / `"JanAI Café helper mode (assisted shop onboarding)"`; fix grammar to `"Simulated yeses (demo panel, not live owners)"`; cut duplicate chip on `/whatif` rows and change `"13 units would expire"` to `"13 units saved from expiry"`; format `"Planned in < 1 s"` (or exact `ms`).

### 9. [Confused · Shop App · `C2`] Same feature uses four different names across one user flow
- **Where:** Shop app Home → Bottom nav → Detail bar → Card header ([`10-shop-home-offers.png`](judge-round2/10-shop-home-offers.png), [`11-shop-offer-clipped-privacy.png`](judge-round2/11-shop-offer-clipped-privacy.png)).
- **Exact text / element:** Home card says `"Stock offers"`, bottom tab says `"Requests"`, detail top bar says `"Offer"`, perforated card header says `"Stock chit"`. Home also has two `"Settings"` entry points (top-right gear icon AND bottom of `"More tools"`).
- **Suggested change:** Pick one term (**`Stock offers` / `Offers`**) for Home card, bottom tab, and detail title (keeping `"Stock chit"` as subtitle if desired), show the signed-in shop name (`Sri Sai Super Mart`) on Home just like `Counter` and `Stock` do, and keep Settings solely in the top-right gear icon to tighten `"More tools"`.

### 10. [Confused · Shop + Delivery Apps · `T3`] Android sign-in screens hide demo phone/OTP instructions before `"Send code"`
- **Where:** Shop app (`"Sign in with your phone"`) and Delivery app (`"Sign in with your phone"`).
- **Exact text / element:** Both show `"10 digits, like 98450 12345"` with zero mention of the demo numbers (`9000000101` / `9000000003`) or code `123456` until after you advance to the OTP screen; unlike the web login footer, a judge without the brief open gets stuck on screen 1.
- **Suggested change:** Add the single demo helper line from web (`"Demo: Shop 9000000101 · Driver 9000000003 · code 123456"`) and a one-tap `"Fill demo"` chip (keeping manual phone entry intact).

### 11. [Confused · Web Sign-in] Web `/login` requires 4 manual steps and sits behind a raw `Settings` gear before login
- **Where:** Web `/login` ([`01-web-signin.png`](judge-round2/01-web-signin.png)).
- **Exact text / element:** Text `"Demo: Nanda Kumar (admin) 9000000001 or Priya Nair (accountant) 9000000002, code 123456."` requires manual entry across 2 screens, OTP screen hides which phone received the code, and an unexplained Settings gear icon sits top-right before login.
- **Suggested change:** Add a one-click `"Continue as Nanda (demo)"` button that fills + submits both steps (keeping the phone/OTP inputs + Priya Nair below), confirm `"Code for +91 90000 00001"` on step 2, and move pre-login Settings link inside the demo footer if needed.

### 12. [Cut / Rename · Web `/agent`] Unexplained paper jargon (`"Fold A"`, `"Fold B"`, `"Unfold again"`, `"Book"`) and `Answer for owners` clickable before any run
- **Where:** Web `/agent` pre-run ([`02-web-landing-prerun.png`](judge-round2/02-web-landing-prerun.png)) and post-run card ([`04-web-fold-ab-jargon.png`](judge-round2/04-web-fold-ab-jargon.png)).
- **Exact text / element:** Pre-run shows `"Route 4, Jayanagar to JP Nagar book"` and an enabled secondary button `Answer for owners [Simulated]` when 0 questions exist. Post-run ticket uses `"Fold A"` / `"Fold B"` and `"Unfold again"`, plus missing expiry date / ₹ value on the selected Horlicks detail header.
- **Suggested change:** Rename `"Fold A"` → `"Split 1 → Manjunatha Provisions"`, `"Fold B"` → `"Split 2 → New Hira Provisions"`, `"Unfold again"` → `"Replay"`, add `"Expires 23 Jan · ₹2,160"` beside batch `B2307`, and disable/dim `"Answer for owners"` before `Run agent`.

### 13. [Cut / Group · Web `/twin`] `"Stock by shop"` renders a mostly blank 21-column horizontal matrix at 1440px
- **Where:** Web `/twin` ([`08-web-stock-by-shop-sparse.png`](judge-round2/08-web-stock-by-shop-sparse.png)).
- **Exact text / element:** At `1440px`, only 4 SKU columns fit (`Bread 400 g`, `Good Day ₹20 pack`, `Bisleri water 1 L`, `Bournvita 500 g`), making `Balaji Kirana` and `Basava General Stores` appear completely empty unless scrolled horizontally across 21 columns.
- **Suggested change:** Default to a **`Needs action only`** filter (batches expiring or stocking out soon) or grouped per-shop cards, with `"Show full 21-SKU matrix"` as a toggle so all data remains one click away.

### 14. [Bug / Layout · Web `/overview` & Responsive Shell] Map clips `Sri Sai Super Mart` & overlaps pins; unlabeled collapsed sidebar at ~1024px; `/approvals` clips at ~970px
- **Where:** Web `/overview` ([`09-web-overview-map-clip.png`](judge-round2/09-web-overview-map-clip.png)), `/agent` at narrower desktop ([`02-web-landing-prerun.png`](judge-round2/02-web-landing-prerun.png)), `/approvals` at `<1024px`.
- **Exact text / element:** Map pin `"Sri Sai Super Mart"` is cropped at bottom edge while `"Basava General St..."`, `"Sri Venkateshwara..."`, and `"Raghavendra Stores"` collide. KPI `"Stock-outs flagged: 3"` lists only 2 shops (`"Manjunatha Provisions, Mahaveer Kirana"`). At ~1024px, all 10 sidebar icons lose their text labels; on `/approvals` below ~1000px, `"Asked, answered"` clips on the right (`"Asked, a"`).
- **Suggested change:** Pad map `fitBounds` and enable label collision/de-overlap; clarify `"3 SKUs across 2 shops"` under `Stock-outs flagged`; show compact tooltips or drawer toggle on collapsed icon rail; add `overflow-x-auto` wrapper on `/approvals` table.

### 15. [Bug · Web Console] Pre-run `/agent` fires two `404` requests and map navigation logs aborted tile fetches
- **Where:** Web `/agent` on initial sign-in; `/overview` → any route navigation.
- **Exact text / element:** Browser network log shows two `GET /api/v1/routes/.../plan → 404` responses before the agent has run, plus `net::ERR_ABORTED` on OpenStreetMap tiles (`tile.openstreetmap.org/13/...`) when leaving `/overview`.
- **Suggested change:** Return `200 { "plan": null }` (or check route status first) instead of using `404` for "no plan yet", and abort/clean up MapLibre tile requests cleanly on unmount.

### 16. [Cut / Shorten · Web + Docs · `C6`] `"Simulated"` still repeats unnecessarily across `/whatif` & `/approvals`, while `/approvals` omits demo provenance on stamps
- **Where:** Web `/whatif` ([`07-web-whatif-discrepancy.png`](judge-round2/07-web-whatif-discrepancy.png)) vs `/approvals`.
- **Exact text / element:** `/whatif` repeats `"[Simulated]"` pill + `"on a Simulated yes"` on every move row AND in the right-hand total, while `/approvals` shows green `YES` stamps with no indication they came from the demo panel.
- **Suggested change:** Put one `"Includes simulated demo answers"` note at the top of `/whatif` + `/approvals`, drop per-row `Simulated` tags on `/whatif`, and label demo-panel rows `"App (demo)"` in `/approvals`.

### 17. [Score Lift · `playbook/CRITERIA.md` `T2` / `T3` / `C1` / `E1`] Unresolved placeholders in README & deck hurt credibility right before submission
- **Where:** `README.md` lines 15–21 and `docs/submission/deck/deck.html` slides 4, 6, 12.
- **Exact text / element:**
  - `README.md` still has `<YOUTUBE_URL>`, `<SHOP_APK_URL>`, `<DELIVERY_APK_URL>`, `<PUBLIC_REPO_LINK>`.
  - `deck.html` slide 6 & `/evals` still state `"Speech on real recorded clips: Pending / Not measured yet"`; slide 12 states `"No field interviews yet: the problem is desk research"`; slide 4 still uses emulator stills instead of the Galaxy S24 footage.
- **Suggested change:** Populate all 4 links before freeze; measure & publish the real recorded speech clips eval (even 30 clips fixes `Pending` under `T2`); add even 2–3 real Patiala shop/distributor quotes (`E1`) and replace slide 4 stills with real S24 captures (once dark-mode contrast #1 is fixed!).

### 18. [Score Lift · Shop App `Counter` · `T2` / `T3` / `A5` / `C.Demo #1-2`] Counter defaults to `Manual` with a warning banner blocking voice+UPI showcase
- **Where:** Shop app → `Counter` tab ([`13-shop-counter-dark-contrast-bug.png`](judge-round2/13-shop-counter-dark-contrast-bug.png)).
- **Exact text / element:** Opens on `Manual` mode with `"Payment alerts are off on this phone — Turn on"`, while a judge looking for the signature spoken-bill + UPI checksum demo (`C.Demo #1-2`) cannot immediately test a simulated spoken order + UPI alert from Counter without toggling settings/menus.
- **Suggested change:** Keep Manual quick-tap tiles, and surface a subtle `"Demo: simulate voice + UPI sale"` trigger in Counter's top/overflow menu (labelled `Simulated`) so a judge on any phone can test the checksum disambiguation flow (`"2 baskets fit ₹40"`) in 10 seconds even without granting notification listener permissions.

### 19. [Confused · Web `/agent`] `"Waiting for 3 owners"` vs `"7 owners 9 questions"` math feels inconsistent at a glance
- **Where:** Web `/agent` waiting state ([`03-web-waiting-owners.png`](judge-round2/03-web-waiting-owners.png)).
- **Exact text / element:** Action card reads `"The agent asked 7 owners 9 questions"`, status reads `"Waiting for 7 owners to answer"`, while the 4 lot cards show `Waiting for 3 owners` + `2` + `2` + `2` (= 9).
- **Suggested change:** Show `"Waiting for 3 approvals (giver + 2 receivers)"` on multi-receiver lots like Horlicks so `7 unique owners, 9 approvals` adds up intuitively.

### 20. [Confused · Web `/agent`] No inline reset button after completing the cycle
- **Where:** Web `/agent` committed state ([`06-web-route-done.png`](judge-round2/06-web-route-done.png)).
- **Exact text / element:** Once committed, `Start here` shows `See the van route` and `Run agent` (clicking `Run agent` on an already-planned route has nothing left to plan unless reset).
- **Suggested change:** Add a discreet `"Reset demo [Simulated]"` link next to `Demo data` in the header or under `Route book` secondary actions (or route judges cleanly to Settings → Reset) so a judge can replay the fresh agent story effortlessly.

### 21. [Cut / Shorten · Web `/whatif` Load State] Slow skeleton screen lacks a label
- **Where:** Web `/whatif` initial load (`~1–2 s` skeleton block before data arrives).
- **Suggested change:** Add `"Running what-if route simulation..."` text inside the loading placeholder so it never looks like a broken empty grey box.

### 22. [Minor Polish · Shop App Home] Slight awkward phrasing on Shop Home & Stock cards
- **Where:** Shop Home ([`10-shop-home-offers.png`](judge-round2/10-shop-home-offers.png)) and Stock (`12-shop-stock-dark-contrast-bug.png`).
- **Exact text / element:** `"2 offers wait for your answer"` (stiff English) and Stock top banner only names `"Good Day won't all sell in time"` when 2 offers (`Good Day` + `Horlicks`) are waiting. Also `"500 / g"` wraps across two lines on Delivery stop 4 ([`15-delivery-today-route.png`](judge-round2/15-delivery-today-route.png)).
- **Suggested change:** Change to `"2 offers waiting for you"`; change Stock banner when >1 offer is pending to `"2 items won't sell in time"`; use a non-breaking space (`500\u00A0g`) in product names so `"500 g"` never splits across lines.
