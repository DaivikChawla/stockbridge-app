# Independent Design Review: 19 Directions for Stockbridge

---

## 0. Verification Scope: Browser-Tested vs. Stills-Only

Every PNG board across all 19 directions listed in [MANIFEST.md](stockbridge-panel/MANIFEST.md) was visually inspected, and interactive flows across Sets 1–4 were exercised in headless Chrome via [play.mjs](stockbridge-panel/tools/play.mjs) with multi-frame captures saved under `shots/`.

- **Tested live in browser (`tools/play.mjs`) — confirmed interactive:**
  - **Bahi** ([set-1.html](stockbridge-panel/html/set-1.html)): `counter` (tapping `Parle-G ×2` stamps green `PAID`, dims Basket B, updates shelf counts, adds `Wrong one — reopen`); `stock chit` (tapping `−` updates `×9`, `₹891`, and rewrites primary CTA from `Accept all 10` to `Take only 9`).
  - **Bol** ([set-1.html](stockbridge-panel/html/set-1.html)): `who said what` (clicking `PLAY SURESH'S REPLY` triggers yellow `RE-PLANNED IN 0.38 S` banner, updates Suresh's quote/counter badge, tags 4 prior owners `STANDS · NOT ASKED AGAIN`, activates Farooq's card, and switches CTA to `PLAY FAROOQ'S REPLY`).
  - **Loop** ([set-1.html](stockbridge-panel/html/set-1.html)): `Line 7 control` (toggling `3:41 · as planned` <-> `3:55 · after Suresh said "only 6"` rewrites the route diagram, adds the magenta `NEW · 4 batter` branch, and updates the van timetable).
  - **Fuse** ([set-1.html](stockbridge-panel/html/set-1.html)): `will it make the wall?` (clicking `Agent’s pick: 10` pivots both burn lines so Sri Sai clears early in cyan and Vinayaka hits zero right at `THE WALL`, dropping `DEAD AT THE WALL` from `10` to `0`).
  - **Docket** ([set-1.html](stockbridge-panel/html/set-1.html)): `counter, two readings` (tapping `READING B` thickens its blue frame, dims Reading A, updates header to `RULED BY YOU`, and prints inline shelf deductions).
  - **Tarazu** ([set-2.html](stockbridge-panel/html/set-2.html)): `weigh this move` (tapping `+` twice increments `TARE` to `4`, updates LED readout and rewrites CTA to `OFFER 20`).
  - **Pados** ([set-2.html](stockbridge-panel/html/set-2.html)): `the route group` (clicking `Only 6` edits the plan message in place to `plan v2`, appends the green `Re-planned in 0.38 s. Kept 4 yeses` footer, and posts your reply bubble).
  - **Almari** ([set-2.html](stockbridge-panel/html/set-2.html)): `counter tray` (tapping `Tray A` marks `Sold · closed`, dims Tray B, decrements live shelf counters, and reveals `Undo`); `every shelf on the route` (`Without Stockbridge` + `Sun` switches shelves to dark expired packs totaling `₹3,775`).
  - **Mausam** ([set-2.html](stockbridge-panel/html/set-2.html)): `your shelf's forecast` (`SEND 24` drops `82%` orange to `3%` blue and flips Saturday's storm icon to sun); `the route broadcast` (`AFTER PLAN V3` clears storm isobars into cyan flow arrows, drops Fri/Sat expiry totals, and scrolls the bottom ticker).
  - **Chaal** ([set-2.html](stockbridge-panel/html/set-2.html)): `the engine board` (clicking `14:11 Manjunath: "No"` and `14:12 Anitha: "Only 15"` updates board arrows, adds green padlocks to locked moves, crosses out `B d2-c2`, and animates the left ₹ eval bar from `₹840` -> `₹1,380` -> `₹1,755`).
  - **Mandi** ([set-3.html](stockbridge-panel/html/set-3.html)): `Live re-clear` (clicking `07:04 BOOK POSTED` and `07:12 FATHIMA PASSES` updates the re-clear table, split bar `ANAND 12 | RAVI 4 | NB 2`, `0.41 s` / `0.29 s` timing, and `0 OWNERS ASKED THE SAME QUESTION TWICE`).
  - **Clickfit** ([shop.html](stockbridge-panel/html/set-4/clickfit/shop.html)): clicking `Take fewer` performs an instant scene cut to `It fits.` (no animated block interlocking).
  - **Crease** ([dashboard.html](stockbridge-panel/html/set-4/crease/dashboard.html), [shop.html](stockbridge-panel/html/set-4/crease/shop.html)): `View original carton` -> `Unfold allocation` plays a genuine 3D perspective accordion unfold across panels `A/B/C`; tapping `Good Day Cashew` cuts directly to `Sale closed.`.
  - **Graft** ([dashboard.html](stockbridge-panel/html/set-4/graft/dashboard.html)): clicking `What if Focal had no stock?` cuts cleanly to the `6 could travel` counterfactual view.
  - **Rushes** ([dashboard.html](stockbridge-panel/html/set-4/rushes/dashboard.html)): clicking `Play forecast` switches to `II Pause` and animates step-by-step across `04 Dec` -> `05 Dec` -> `06 Dec` on the filmstrip (while the two B&W hero photos remain static).
- **Tested in browser — confirmed static (no DOM state change):**
  - **Barni** (`Barni · Shop` clicking `Basket B`) and **Chase** (`Chase · Match centre` clicking `PANEER 200g`).
- **Judged from stills only:**
  - All identity boards, non-interactive driver/projector boards in Sets 1–3, all boards of **Kaanch** and **Rishta**, and the secondary delivery/dashboard HTML screens of Set 4 whose states are already exhaustively captured in `boards/{clickfit,crease,graft,rushes}/*.png`.

---

## 1. Scores (1–10) & Overall Rank of All 19 Directions

> Scores are unweighted 1–10 per criterion (Total / 50). Ties in total score are broken by fit to the Bengaluru Tech4Bharat live demo + real kirana/outdoor usability + 2-week Jetpack Compose (M3 Expressive) / Next.js buildability.

| Rank | Direction | Counter clarity | Agent judgement | Memorable & distinct | Craft | Buildable | Total | One-line reasoning |
|---:|---|---:|---:|---:|---:|---:|---:|---|
| **1** | **Loop** | 7 | 9 | 9 | 9 | 9 | **43** | Cleanest unifying mental model across shop, sunlit driver phone, and Bengaluru projector; only real gap is lacking a dedicated two-basket counter resolution screen. |
| **2** | **Mandi** | 7 | 10 | 8 | 9 | 9 | **43** | Most complete end-to-end system (all 3 surfaces, counter reconciliation, refusal bar, and the strongest 3-step live re-plan demo); loses points only for finance jargon (`ASK`/`BID`/`BLOTTER`) on a kirana phone. |
| **3** | **Bol** | 8 | 9 | 10 | 8 | 8 | **43** | Unforgettable on a big screen and the #1 outdoor delivery screen in the entire review; held back by all-caps fatigue, a header collision (`MANJUNATH`), missing two-basket ambiguity state, and noisy-shop voice risk. |
| **4** | **Pados** | 9 | 9 | 7 | 9 | 9 | **43** | Fastest real-world kirana comprehension (WhatsApp-native live-editing plan + 1-tap counter chat + killer `v1->v2->v3` approval swimlanes); slightly too familiar visually to wow judges on its own. |
| **5** | **Fuse** | 7 | 10 | 9 | 9 | 8 | **43** | Best visual proof of Stockbridge's core expiry-velocity math (`THE WALL` interactive burn-line); dragged down by dark-mode outdoor delivery glare and no full two-basket counter screen. |
| **6** | **Bahi** | 8 | 9 | 8 | 8 | 8 | **41** | Tactile `PAID` counter stamp and dynamic `Take only 9` stock chit feel authentically Indian, but no delivery screen, slow-to-scan red cursive, and cream/serif editorial cliché risk pull it out of the top 5. |
| **7** | **Chase** | 5 | 9 | 10 | 9 | 8 | **41** | Electric Bengaluru hackathon storytelling (run-rate worm + DRS Ball-Tracking refusal + `Why fewer?` chips), but completely omits the counter UPI flow, uses dark outdoor delivery, and is 100% static. |
| **8** | **Kaanch** | 5 | 10 | 8 | 8 | 9 | **40** | Gold-standard AI auditability for technical judges (`SEE/DECIDE/REFUSE/REPLAN` trace, rejected-plans tree, editable memory), but no counter screen and git-diff syntax is dev-brained for a kirana owner. |
| **9** | **Barni** | 8 | 8 | 8 | 7 | 7 | **38** | Warm, culturally native sweet-jar metaphor covering all 3 surfaces including a clear counter card, but static boards, tangled multi-jar arcs (`1 bead = 2 packs`), and text-pill collisions limit clarity. |
| **10** | **Crease** | 9 | 5 | 8 | 8 | 7 | **37** | Best 1-second counter basket recognition (real Good Day / Parle-G pack photos) and slick 3D carton-unfold motion, but narrow 1-carton scope misses refusal/claim, live re-plan, and route overview. |
| **11** | **Mausam** | 7 | 8 | 8 | 7 | 7 | **37** | Smart live forecast feedback (`82% -> 3%`, clearing storm map) and explicit confidence gating (`<90%` asks), but dark outdoor delivery fails sunlight, labels clip (`Venkatesh.`), and odds add noise over unit counts. |
| **12** | **Almari** | 8 | 8 | 8 | 7 | 5 | **36** | Great visual counter trays, back-of-van crate diagram, and `Without vs With` day scrubber, but fatally overpromises real-time AR/CV shelf pack counting (`seeing 52 packs`) that a 2-week prototype cannot deliver. |
| **13** | **Docket** | 7 | 8 | 6 | 7 | 8 | **36** | Clean court-ruling discipline and sharp `Owners asked: 6 / asked twice: 0` metric, but cream newsprint + serif editorial styling reads as generic AI aesthetics, lacks a driver app, and broadsheet prose fails on a projector. |
| **14** | **Chaal** | 4 | 9 | 8 | 8 | 7 | **36** | Clever live chess-engine replay (moving arrows, padlocks, ₹ eval bar), but algebraic notation (`C a3-b3`) ruins 2-second counter clarity, hard-caps routes at 8 shops/8 days, and leans into cream/serif/mono tropes. |
| **15** | **Rishta** | 4 | 8 | 9 | 7 | 8 | **36** | Hilariously memorable Indian matchmaker framing (`31/36 match`) and sharp memory table, yet misses the counter screen, has static boards and an overlapping refusal stamp, and feels gimmicky for daily B2B ops. |
| **16** | **Clickfit** | 6 | 6 | 7 | 7 | 5 | **31** | High-contrast outdoor tiles and smart driver-to-owner handover (`Your turn, Noor`), but no counter UPI, no refusal/claim, no 3rd-shop re-plan, static cuts, and pre-rendered 3D wooden blocks can't render dynamic quantities. |
| **17** | **Rushes** | 4 | 5 | 7 | 8 | 5 | **29** | Poetic B&W documentary filmstrip forecast (`If all 18 stay` vs `If 14 move`), but omits counter UPI, refusal, and re-plan, fails outdoors on charcoal black, and depends on unscalable bespoke shop photography. |
| **18** | **Tarazu** | 5 | 8 | 7 | 3 | 6 | **29** | Strong physical kirana metaphor (counter scale + `TARE · KEEP BACK` + `0.00 GAIN` refusal), wrecked by illegible overlapping 7-segment LED digits and clipped copy across nearly every board. |
| **19** | **Graft** | 4 | 7 | 5 | 7 | 4 | **27** | Thoughtful `What if` counterfactual and `Carry 12 / Leave 8` pickup split trapped inside a textbook AI-editorial skin (blush paper, italic serifs, bespoke botanical guava art) totally mismatched to kirana logistics. |

---

## 2. Best Individual Elements Across All 19 Directions

1. **Burn-line vs. Expiry Wall interactive chart — `Fuse`, `04-will-it-make-the-wall.png` ([set-1.html](stockbridge-panel/html/set-1.html))**
   - *Why it works:* Turns an abstract inventory optimization problem into a 2-second geometric truth. When you click `Agent’s pick: 10`, Sri Sai's line drops to cyan (clears early) and Vinayaka's rises to hit zero exactly at `THE WALL`, dropping `DEAD AT THE WALL` from `10` to `0`. Judges immediately grasp *why* 10—not 8 or 12—is optimal, and why the refused bread fails on every shelf.
2. **`v1 -> v2 -> v3` Owner Approval Swimlanes — `Pados`, [05-distributor-desk-projector.png](stockbridge-panel/boards/pados/05-distributor-desk-projector.png)**
   - *Why it works:* Solid horizontal green lines labeled `kept` across re-plans (`0.38 s`, `0.41 s`) visually *prove* the hardest architectural claim—"nobody who already agreed is asked again"—far better than a text paragraph ever could.
3. **3-Step Live Re-Clear Timeline & Zero Re-Ask Counter — `Mandi`, `04-live-re-clear-play-it.png` ([set-3.html](stockbridge-panel/html/set-3.html))**
   - *Why it works:* Stepping from `07:04 BOOK POSTED` -> `07:08 ANAND SAYS 12` -> `07:12 FATHIMA PASSES` shows cascading partial re-planning (`ANAND 12 | RAVI 4 | NB 2`) in `0.29 s` with explicit `HELD · NOT RE-ASKED` badges and a giant `0 OWNERS ASKED THE SAME QUESTION TWICE` counter. Pure gold for a live technical demo.
4. **Horizontal Metro Route Diagram + Before/After Plan Toggle — `Loop`, `04-line-7-control.png` ([set-1.html](stockbridge-panel/html/set-1.html))**
   - *Why it works:* Maps 1:1 to a fixed van route without fake GPS clutter. Toggling `3:41 · as planned` <-> `3:55 · after Suresh said "only 6"` makes it obvious that the van adds zero extra stops, while the grey dashed line with an `×` cleanly marks the refused bread move.
5. **Real SKU Pack Photos on Two-Basket Counter Choice — `Crease`, [08-shop.png](stockbridge-panel/boards/crease/08-shop.png)**
   - *Why it works:* A shopkeeper with a line of customers recognizes yellow-orange *Good Day Cashew* vs. *Parle-G* visually in 300 milliseconds without reading a single word. Fastest counter resolution in the entire panel.
6. **1-Tap Counter Close with Tactile Stamp + Inline Shelf Delta + `Wrong one — reopen` — `Bahi`, `02-counter-₹134-two-baskets.png` ([set-1.html](stockbridge-panel/html/set-1.html))**
   - *Why it works:* Tapping the basket immediately closes the sale (true 1-tap, unlike Mandi's 2-tap select-then-settle), shows exact inventory decrements (`Parle-G 23 -> 21`), and leaves an instant undo escape hatch—while the dark bottom strip already listens to the next customer.
7. **Live Highlighted Counter Transcript + FEFO Batch Nudge — `Bol`, [02-counter-listening.png](stockbridge-panel/boards/bol/02-counter-listening.png)**
   - *Why it works:* Highlighting recognized items (`SUGAR`, `NANDINI DAHI`, `BROWN BREAD`) proves the ambient audio AI is live, and the yellow inline strip (`GIVE THE ONE DATED SUN 6 DEC — 4 OF THOSE LEFT`) turns Stockbridge from passive billing into active expiry prevention right at the moment of sale.
8. **Dynamic Quantity Stepper CTA + In-Place Self-Editing Offer — `Bahi` (`03-stock-chit`) + `Pados` (`02-the-route-group`) + `Chase` (`Why fewer?` chips on [02-shop-and-van.png](stockbridge-panel/boards/chase/02-shop-and-van.png))**
   - *Why it works:* Rewriting the button label (`Accept all 10` -> `Take only 6`), capturing a 1-tap structured reason (`FRIDGE FULL` / `SLOW WEEK` — "it remembers"), and showing the re-plan confirm in place in `0.38 s` eliminates modal fatigue and directly feeds agent memory.
9. **Sunlit Outdoor Driver Card + Van Crate Split + Owner Handover Confirmation — `Bol` ([03-driver-spoken-route.png](stockbridge-panel/boards/bol/03-driver-spoken-route.png)) + `Almari` ([04-the-van-s-shelf.png](stockbridge-panel/boards/almari/04-the-van-s-shelf.png)) + `Graft` ([05-delivery.png](stockbridge-panel/boards/graft/05-delivery.png)) + `Clickfit` ([07-delivery-owner-12.png](stockbridge-panel/boards/clickfit/07-delivery-owner-12.png))**
   - *Why it works:* Giant quantity (`10 BATTER`), struck-through diff (`DROP ~~10~~ 6`), explicit `Carry 12 / Leave 8 claim packs`, visual crate grouping, and the two-step phone-pass handover (`Counted 12 · ask Noor` -> `Your turn, Noor` -> `I received 12 packs`) solve every real-world friction point on a hot street.
10. **Rejected-Plans Decision Tree + `WOULD CHANGE ITS MIND IF` + Editable Owner Memory — `Kaanch`, [03-trace-projector.png](stockbridge-panel/boards/kaanch/03-trace-projector.png) & [04-every-plan-it-threw-away.png](stockbridge-panel/boards/kaanch/04-every-plan-it-threw-away.png)**
    - *Why it works:* Technical judges immediately ask "is this a hardcoded if-statement or a real planner?" Showing `11 plans scored in 0.21 s`, why each failed (`× rule`, `× time`, `₹1,215 < ₹1,425 claim`), what would flip the decision, and *"Owners can see and delete what's stored about them"* answers every AI-architecture and trust question on sight.
11. **`Without Stockbridge` vs. `With Stockbridge` ROI Toggle — `Almari`, `05-every-shelf-on-the-route-projector.png` ([set-2.html](stockbridge-panel/html/set-2.html))**
    - *Why it works:* One click flips `₹3,775 expires` to `₹25 expires + ₹1,620 claimed`. Entrepreneurial judges get the unit-economics story instantaneously.
12. **Third Umpire / DRS Three-Check Refusal Verdict — `Chase`, [04-third-umpire-move-refused.png](stockbridge-panel/boards/chase/04-third-umpire-move-refused.png)**
    - *Why it works:* Breaking refusal into three scannable `NO` checks (own shop? fastest shop? whole route combined?) before stamping `MOVE REFUSED · Moving it only moves the waste` is the cleanest refusal copy in the entire set.

---

## 3. Proposed Combined Direction

### The Base: **Loop** (Transit-Line Architecture + Crisp Light-Mode System)
Build on **Loop**'s visual foundation and structural metaphor: high-contrast light surface (`#F8F9FA` / pure `#FFFFFF` cards), deep navy-ink (`#10162F`) headers and primary type, tabular figures for all ₹/pack/time values, bold geometric sans (native to **Material 3 Expressive** in Jetpack Compose and **Tailwind** in Next.js), and a disciplined 4-colour semantic palette:
- **Deep Navy (`#10162F`)**: structure, active stop header, primary typography.
- **Line Magenta (`#C8175D`)**: active route line, live re-plan diffs (`NEW`, struck-through changes).
- **Safe Teal (`#00796B`)**: cleared/sold-in-time stock, confirmed consents, kept yeses.
- **Burnt Amber (`#D97706`) / Alert Red (`#C62828`)**: burning/FEFO nudge (amber) and refused/expired/claim (red).

Every imported element below MUST be **re-skinned into Loop's light-mode typography, colour tokens, and plain-English vocabulary** (`Route`, `Stop`, `Move`, `Offer`, `Kept`, `Refused -> Claim`).

### What to Bring In (Surface by Surface)

1. **Shop App — Counter Mode (Android, Galaxy S24):**
   - Import **`Bol` `02`**'s live highlighted transcript strip + amber FEFO shelf nudge (`Give Sun 6 Dec batch — 4 left`).
   - Import **`Crease` `08`**'s real SKU pack thumbnails (with **`Almari` `03`**'s clean vector pack silhouettes as deterministic fallback) inside two giant 1-tap cards (`Bahi` `02` / `Pados` `03` interaction: 1 tap immediately closes the bill, flashes teal `CLOSED` + inline shelf count deltas, and shows a 5-second `Wrong one — Undo` pill).
   - Import **`Pados` `03`**'s pinned bottom bar (`Listening for next customer · 1 waiting` + `Type` fallback button).
   - *Look:* Loop's white cards with crisp 2px borders on pale ground, zero cream paper or dark-mode glare.

2. **Shop App — Stock Offer & Consent Mode (Android, Galaxy S24):**
   - Keep **`Loop` `03`**'s clean route-segment ride card (`Sri Sai -> You · arrives ~4:15`) and `"Not routed here (would expire on your shelf)"` bottom board.
   - Import **`Bahi` `03`**'s inline `− / qty / +` stepper that live-updates total ₹ and dynamically rewrites the primary CTA (`Accept all 10` -> `Take only 6`), paired with **`Chase` `02`**'s optional 1-tap reason chips (`Fridge full` / `Slow week` / `Other · remembered`).
   - Import **`Pados` `02`**'s instant `<1s` in-place confirmation banner (`Re-planned in 0.38 s · 3 other yeses kept`).
   - *Look:* M3 Expressive large rounded-rect tactile controls (`56dp+` touch targets), teal fill for Accept, neutral outline for Decline.

3. **Delivery App (Android, Outdoors):**
   - Keep **`Loop` `02`**'s dark-navy top stop hero + sunlit white vertical metro stop list.
   - Import **`Bol` `03`**'s high-visibility plan-change alert banner (`PLAN CHANGED · 3:55`), oversized bold quantity (`10 BATTER`), struck-through stop diffs (`Drop ~~10~~ 6`), and optional speaker read-aloud button (tap remains primary).
   - Import **`Almari` `04`**'s compact crate-split pills (`6 -> Vinayaka | 4 -> Ganesh NEW`) and **`Graft` `05`**'s explicit `Carry 12 / Leave 8 (brand claim)` split when picking up partial batches.
   - Import **`Clickfit`/`Crease`/`Rushes`**'s 2-step phone-pass handover (`Counted 12 · ask Noor` -> `Your turn, Noor` -> `I received 12`).
   - *Look:* Pure white + dark ink body (100% sunlight readable), magenta badge for `NEW` / changed drops, red banner only for live route changes.

4. **Distributor Dashboard (Next.js + Tailwind, Big Screen / Projector):**
   - Keep **`Loop` `04`**'s top KPI bar + horizontal station-line diagram + before/after plan toggle (`3:41 as planned` <-> `3:55 after Suresh said "only 6"`), plus **`Almari` `05`**'s single-click ROI pill (`Without Stockbridge: ₹3,775 expires` vs `With Stockbridge: ₹25 expires + ₹1,620 claimed`) and **`Mandi`/`Docket`**'s hero metric `0 owners asked twice`.
   - Add **two clean view tabs** (not crammed onto one screen!) for the live judge walkthrough:
     - **Tab 1 — `Route & Re-Plan` (default):** Loop's horizontal route map on top + **`Pados` `05`**'s `v1 -> v2 -> v3` approval swimlanes (with **`Mandi` `04`**'s `0.38 s` / `HELD · NOT RE-ASKED` state badges) below.
     - **Tab 2 — `Why & Refusals` (drill-down on click of any batch or refused dashed line):** Left half = **`Fuse` `04`**'s interactive burn-line + `THE WALL` slider (re-tokenized for light mode: deep teal / burnt amber / crimson); Right half = **`Chase` `04`**'s 3-check refusal verdict (`NO / NO / NO`), **`Kaanch` `04`**'s compact rejected-plans list + `Would change its mind if`, and a 1-click `Sign & send claim` button.

### What to Leave Out
- **AR/CV shelf scanning** (`Almari` `02`) — unbuildable and fragile in a live demo.
- **Bespoke 3D renders, botanical plates, and documentary B&W shop photos** (`Clickfit`, `Graft`, `Rushes`) — impossible to generalize to arbitrary SKUs/quantities in 2 weeks.
- **Skeuomorphic 7-segment LEDs** (`Tarazu`), **chess notation** (`Chaal`), **matchmaking/wedding copy** (`Rishta`), **exchange jargon** (`Mandi`'s `ASK`/`BID`/`BLOTTER`), **broadsheet newspaper prose** (`Docket`), **red cursive script** (`Bahi`), and **scrolling news tickers** (`Mausam`).
- **Dark-mode-only mobile apps** (`Fuse`, `Chase`, `Mausam`, `Rushes`).

### Clash Flags (Where Combining Pieces Will Break Unless Resolved)
1. **Dark-Mode Accents on Light Surfaces (`Fuse`/`Bol` -> `Loop`):** `Fuse`'s electric cyan (`#4DD0E1`) and `Bol`'s taxi yellow (`#F9C80E`) fail contrast on white. **Resolution:** Remap to `#00796B` (deep teal), `#B45309` (dark amber), and `#C62828` (crimson) on white, OR house *only* the web burn-line chart inside a dark navy `#10162F` card matching Loop's header.
2. **Vocabulary Clash (Transit vs. Exchange vs. Cricket vs. Ledger):** Mixing "Alight", "Bid/Fill", "Chase", and "Stock Chit" will confuse both kirana owners and judges. **Resolution:** Drop *all* metaphor-heavy jargon on mobile; use plain English (`Pick up`, `Drop`, `Move`, `Kept`, `Refused -> Claim`) everywhere, keeping the metro line strictly as a clean spatial diagram.
3. **Projector Density Collapse:** Stacking Loop's route line + Pados's swimlanes + Fuse's burn-line + Kaanch's trace tree on one 1080p/720p projector will turn text into mush. **Resolution:** Strictly enforce the 2-tab split (`Route & Re-Plan` vs `Why & Refusals`) and a `>=18px` body / `>=36px` KPI floor on the web dashboard.
4. **1-Tap Counter Speed vs. Fat-Finger Errors:** `Mandi`'s 2-tap `Select` -> `Settle` slows down rush hour; `Bahi`'s 1-tap risks accidental closes. **Resolution:** Keep 1-tap instant close, paired with a high-visibility `Wrong one — Undo` bar for 5 seconds.
5. **SKU Cutout Photo Availability (`Crease`):** Real photos of *Good Day* and *Parle-G* look amazing, but won't exist cleanly for every SKU in 2 weeks. **Resolution:** Ship clean cutouts for the demo's hero FMCG SKUs and fall back automatically to `Almari`-style colour-coded pack icons (curd cup, bread loaf, milk pouch, biscuit pack) by category.

---

## 4. Critical Risks to Watch

### A. "Generic AI Design" Aesthetics
Several directions trip the exact clichés judges now recognize as LLM-generated templates:
- **Worst offenders:** **Graft** (blush-cream paper, high-contrast serif with italic accents `"Where it can take root."`, tiny monospace labels, boutique botanical plate) and **Docket** / **Chaal** / **Bahi** (warm cream `#F2EADB`–`#F3F0E8` backgrounds, editorial serifs with italic callouts, hairline rules, small uppercase monospace tags).
- **Subtle offender:** **Crease** and **Pados** also sit on warm cream surfaces with monospace metadata labels (though Crease's heavy grotesque type and Pados's crisp chat cards rescue them partially).
- **How to avoid it:** Stick to crisp neutral-cool white (`#F8F9FA` / `#FFFFFF`), bold grotesque/geometric sans + tabular numerals, saturated utilitarian accents (Loop's navy/magenta/teal or Bol's yellow/black), and zero decorative serifs or italic editorial subheads.

### B. Big-Screen (Unconfirmed Projector) & Outdoor Sun Readability
- **Outdoor glare killers:** **Fuse** (`03`), **Chase** (`02` right), **Mausam** (`04`), and **Rushes** (`06`) put the van driver on a black/navy background with thin or low-luminance text. Under Bengaluru midday sun on a budget Android display, dark-mode delivery apps become mirrors. The delivery app **must** be light-mode with thick black typography and `>=48dp` buttons (`Loop 02`, `Bol 03`, `Crease 05`).
- **Projector washout & distance killers:**
  - **Docket `04`** (multi-column newspaper prose), **Kaanch `03`** (dense monospace trace logs), **Almari `05`** (tiny 8-shop × 4-SKU pack grid with clipped text), and **Bahi `04`** (red handwritten script on faint ledger lines) will be illegible past row 3 if the venue projector is low-contrast or small.
  - **Tarazu `05`**'s glowing red 7-segment LEDs over dim `8888` ghost digits are illegible *even on a desktop monitor*, let alone a washed-out projector.
  - **Layout clipping already visible in the boards** that will worsen at non-1440px projector resolutions: `Tarazu 03/04/05` (`STOP 3` bleeds left, `MOVE TO VENKATESHWARA` clips right), `Almari 05` (`refused: 18 paneer would expir` clips), `Mausam 04` (`Venkatesh.` clips), `Bol 04` (`MANJUNATH` collides with `MANJUNATH PROVISIONS`), `Barni 02` (`Raju · sells 1.5/day` collides with pill), `Crease 02` (`Good Dav Cashew` descender clipped), `Rishta 04` (`No match possible` stamp obscures `Malnad Paneer 200g`).

### C. Accessibility
- **Colour-only encoding:** **Barni** (red/amber/green/grey beads inside jars), **Fuse** (cyan vs. ember bars), and **Almari** (orange-outlined vs. plain packs) rely heavily on colour alone. Always pair colour with explicit iconography/pattern (dashed vs. solid line like **Loop**, `✓` / `×` markers, and plain pack counts).
- **Low-contrast & decorative typography:** **Bahi**'s red cursive script, **Tarazu**'s red-on-black LEDs, **Bol**'s wall-of-all-caps condensed headlines, and **Clickfit**'s blue/orange blocks with thin monospace footers (`Synthetic route · Simulated`) strain dyslexic, older, or farsighted shopkeepers.
- **Touch targets & one-handed counter use:** On the Galaxy S24 while holding a customer's groceries, `−` / `+` steppers (`Bahi`, `Mandi`, `Tarazu`) and small chip buttons must be at least `48–56dp` and anchored in the lower half of the screen (thumb zone).

### D. Prototype Overpromises (What a 2-Week Build Cannot Reliably Deliver)
1. **Real-time AR/CV shelf pack counting (`Almari 02`):** Claiming a cheap Android phone pointed at a cluttered kirana rack detects exact batch IDs (`MD-C-1203`), expiry dates, and `52 packs` in real time will trigger instant skepticism from technical judges and fail live. Cut completely.
2. **Always-on voice commands on a noisy street (`Bol 03` `"OR SAY 'HO GAYA'"`) & noisy counter multilingual ASR (`Bol`, `Bahi`, `Pados`, `Mandi`):** Ambient speech-to-basket works great in a rehearsed S24 demo *only* if backed by a rock-solid manual fallback (`Type` / quick-tap SKU picker, as in `Pados 03` and `Crease 08`) and a clean push-to-talk or simulated-UPI trigger if the Bengaluru hall PA system drowns out the mic.
3. **Sub-second multi-shop re-plan latency (`0.38 s`) vs. LLM round-trips:** Nearly every direction advertises `0.38 s` re-planning. If your backend calls an external LLM API on every owner counter-offer, it will take `2–5 s`, not `0.38 s`! Keep the **constraint solver / re-planner deterministic and local/in-memory** (so it genuinely runs in `<50 ms`), and reserve the LLM for voice parsing, plain-English explanation copy, and brand-claim drafting.
4. **Live UPI payment webhooks:** PhonePe/GPay Soundbox/UPI apps do not expose open consumer APIs to third-party hackathon apps. Be transparent in the demo architecture (e.g., Android `NotificationListenerService` reading real UPI credit notifications on the S24, plus a clean simulator button as backup) rather than pretending you have a bank settlement hook.
5. **Custom per-SKU visual assets (`Clickfit` 3D blocks, `Graft` botanical plates, `Rushes` documentary photos):** Never tie core UI clarity to bespoke art assets that break the moment a judge asks "what happens if we test this with Amul Butter or Surf Excel?"
