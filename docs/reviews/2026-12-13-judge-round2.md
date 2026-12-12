# Hackathon Judge Review — Round 2 (Combined: Gemini, Codex, Claude)

**Date:** 13 Dec 2026  
**Surfaces tested live:**
- **Dashboard:** `https://stockbridge-three.vercel.app` (`9000000001` / `123456`)
- **Shop app (Android, Galaxy S24):** `com.teamterra.stockbridge.shop` (`9000000101` / `123456`)
- **Delivery app (Android, Galaxy S24):** `com.teamterra.stockbridge.delivery` (`9000000003` / `123456`)
- **API:** `https://stockbridge-api-ur2b.azurewebsites.net` (reset cleanly before each review and once more at the end)

**Individual reports:**
- [Gemini review](2026-12-13-judge-round2-gemini.md)
- [Codex review](2026-12-13-judge-round2-codex.md)
- [Claude review](2026-12-13-judge-round2-claude.md)

---

## 1. Three one-sentence answers vs `AGENTS.md` §1

`AGENTS.md` §1 defines Stockbridge as three live surfaces plus one agent: a Shop app (counter speech + UPI checksum, offers, stock, khata, reorder), a Delivery app (live ordered route + count/owner confirm), and a Distributor dashboard (route twin, at-risk lots, detect → refuse unsellable moves with brand claims → CP-SAT plan → ask both owners → remember/re-plan → commit drafts → hand to delivery).

| Reviewer | One-sentence summary | Match with `AGENTS.md` §1? |
|---|---|---|
| **Gemini** | "Stockbridge pairs a kirana counter's spoken orders and UPI payments to track live shop stock by batch and expiry, then runs an AI agent that refuses unsellable near-expiry transfers, asks both shop owners to approve viable shop-to-shop moves, drafts accountant paperwork, and dispatches the pick-ups and drops on the distributor's delivery van." | **Full match** across all three surfaces, refusal logic, approvals, drafts, and capture-to-van loop (captured from deck + live flows; notes that the live 5-minute path skips counter speech capture unless opened manually). |
| **Codex** | "Stockbridge captures kirana sales, predicts batch-level expiry risk, gets both owners’ approval to move stock, then gives the approved pickups and drops to the delivery van." | **Core loop match** (accurate high-level summary; omits refusal/brand claims and accountant draft paperwork in the single sentence, and notes the 5-minute judge run didn't include a live counter-sale demonstration). |
| **Claude** | "Stockbridge watches which batches in kirana shops won't sell before they expire, plans moves to nearby shops that will sell them, gets both owners' yes, drafts the paperwork, and puts the moves on the distributor's van." | **Partial match on the agent loop** (omits how sales are captured via voice + UPI checksum and omits the refusal/brand-claim rule in the single sentence, mirroring what the live dashboard walkthrough emphasises). |

---

## 2. Combined change list per surface

**Size:** `S` (< half day), `M` (~1 day), `L` (>1 day).  
**Priority:** `must` (before 14 Dec submission freeze / S24 video), `should` (right after freeze / before 27 Dec finale), `could` (nice polish).  
No feature is removed in any item below.

### Dashboard (web)

| # | Where | Change | Why | Size | Priority | Feature kept: how |
|---|---|---|---|---|---|---|
| D1 | `/agent` → `Answer for owners` drawer | Close the drawer automatically once `"Say yes to all N"` finishes, disable the button while submitting with `"Re-planning N remaining…"`, show a confirmation toast, and disable `Answer for owners` when 0 questions remain. | All 3 reviewers hit confusion/brokenness: drawer stays open showing `"No owner has a question waiting."`, flashes disabled `"Say yes to all 7"`, or looks dead for ~10 s. | S | must | `"Answer for owners"` drawer and all per-question `Yes` / `Only N` / `No` controls stay identical while questions are open. |
| D2 | `/agent` → `Answer for owners` + `Start here` | Add a 1-click `"Demo: one shop takes fewer / says No (shows re-plan)"` preset at the top of the drawer (or a `Start here` hint `"Try No on one answer to watch it re-plan"`). | Judges clicking `"Say yes to all 9"` never witness the signature refusal/memory/re-plan beat (`Not asked again` stays 0), even though Claude proved the live re-plan works cleanly. | S–M | must | `"Say yes to all"` and every per-question row stay right below. |
| D3 | `/agent` pre-run (`GET /routes/{id}/plan`) | Return `200 { "plan": null }` (or guard client fetch) instead of emitting 404 console errors; disable `Answer for owners` before `Run agent`. | Emits 2–7 console/network 404 errors during a judge walkthrough and tempts a click before any questions exist. | S | must | Plan fetching and `Answer for owners` work unchanged once a run starts. |
| D4 | `/agent` waiting & `/whatif` valuation | Reconcile `₹4,655` (`/agent` + `/overview`) vs `₹4,746` (`/whatif`) with a 1-line note (`"Transfer price ₹4,655 · cost ₹4,746"`), show in-flight `₹` while waiting for owners, and hide `₹0 Approved to move` before answers arrive. | Judges see ₹5,018 drop to ₹0/₹272 while waiting, and ₹91 seems to vanish between `/agent` and `/whatif`. | S | must | Same numbers and calculations, clearly explained. |
| D5 | `/delivery`, `/overview`, `/agent` | Fix the plan-version mismatch (`v1`/`v2` on Route book vs `plan version 4`/`5` on Delivery); group identical pickup SKU lines on Stop 1 (`"9 × Horlicks 500 g (6 for Manjunatha, 3 for New Hira)"`). | Conflicting version numbers and split Horlicks rows undermine judge trust across screens. | S | must | Same batch, plan history, and split destination data remain visible. |
| D6 | `/settings?view=simulated`, `/whatif`, `/approvals` | Replace leftover `"At JanAI Café setup a sample bill is read…"` copy with clear wording (`"Assisted setup mode: sample bill…"`), fix `"not owners'"` typo, remove duplicate `[Simulated]` tags inside `/whatif` rows, fix `"13 units would expire"` under crossed-out `₹221 ₹0`, and label `/approvals` demo answers (`App (demo)`). | Stray program jargon, typos, and double `Simulated` chips look unfinished; `/approvals` currently hides whether `YES` came from the demo panel. | S | must | Settings list, What-if simulation, and Approvals table keep all data and provenance. |
| D7 | `/agent` & sidebar wording + links | Rename `"Fold A / Fold B"` → `"Split 1 / Split 2 (to <Shop>)"`, `"Unfold again"` → `"Replay"`, `"Cutting close"` → `"Won't sell in time"`, `"Not asked again"` → `"Yeses kept after re-plan"`, `"Agent log"` ↔ `"Day book"` consistently with the deck, hide `More` collapsed by default, and link `"Bread 400 g: Claim drafted"` → claim doc + finished `Start here` → `Results`. | Removes paper-metaphor decoding and surfaces `Results` + brand claim + `Simulate a sale` capture entry without making judges hunt under `More`. | S | should | Every page stays in the sidebar and all Route book animations/replay controls stay intact. |
| D8 | `/agent` drawer accessibility & `/login` | Change `-` / `+` aria labels in the Answer drawer from `"Only 8"` / `"Only 9"` to `"Fewer"` / `"More"`; add 1-click `"Continue as Nanda (demo)"` on `/login` and show which number received the OTP on step 2. | Fixes Screen Reader accessibility bug on `-`/`+` and eliminates 4-step manual login friction. | S | should | Manual phone/OTP form and Priya Nair demo sign-in remain. |
| D9 | `/overview`, `/delivery`, `/twin`, `/approvals` | Unclip `Sri Sai Super Mart` & de-overlap labels on the `/overview` map; clarify `"3 SKUs across 2 shops"`; add a stop map on `/delivery`; default `/twin` (`Stock by shop`) to `"Needs action only"` with `"All 21 SKUs"` toggle; make `/approvals` table scroll cleanly at ~970 px; add tooltips on collapsed sidebar icons at ~1024 px. | Fixes responsive clipping and empty-looking horizontal grids without dropping data. | M | could | Full map, 21-column matrix, and all table columns remain one toggle/scroll away. |

### Shop app (Android)

| # | Where | Change | Why | Size | Priority | Feature kept: how |
|---|---|---|---|---|---|---|
| S1 | `Stock`, `Counter`, `Bills` screens (Dark theme) | Replace hardcoded black `#1E2230` (`Ink`) text/icon colours with adaptive `MaterialTheme.colorScheme.onSurface` / `onSurfaceVariant` tokens. | Critical contrast bug observed on the Galaxy S24: headings, item names, pack counts, and bill amounts are unreadable black-on-dark-navy in Dark mode. | S | must | Light and dark themes both keep the ledger palette cleanly. |
| S2 | `Offer` (`Stock chit`) detail screen | Make body vertically scrollable with bottom `navigationBarsPadding()` and rename `"Return N"` on Sri Sai's move offer to `"Give N to <Shop>"` (keeping `"Return"` only for true distributor returns/claims). | Fixes clipped privacy sentence behind the Android gesture bar AND fixes misleading `"Return 9"` copy when Sri Sai is sending stock to nearby shops. | S | must | Privacy rule text, quantity stepper, and Decline action stay in full view. |
| S3 | `Home` + `Requests` + `Recent offers` | Show the signed-in shop name (`Sri Sai Super Mart`) on `Home`; use one name (**`Offers`** or **`Stock offers`**) across Home, bottom tab, detail top bar, and history; replace silent `"None waiting"` dead end with `"N answered today — View recent"` + text button on empty Offers screen; fix `Recent offers` count/credit-note mismatch (`"Return 3 · Yes to 0"` carrying `CN-104 ₹720` and `"Return 9"` showing `CN-101 ₹1,440`). | Fixes Step 3 dead end when judges answer on the dashboard first, unifies 4 competing names, and fixes broken paperwork numbers in Recent offers. | M | must | Both pending offers and settled history stay intact and separated. |
| S4 | `Recent offers` cards & `Stock` banner | Follow ADR-042: remove per-card `Simulated` chips on `Recent offers` (label the list once); change `"2 offers wait for your answer"` → `"2 offers waiting"` and Stock banner when >1 offer exists from `"Good Day won't all sell…"` to `"2 items won't sell in time"`. | Reduces repeated chips and fixes inaccurate singular/banner copy. | S | should | Simulation labelling and per-offer history stay clear. |
| S5 | Onboarding & Sign-in | Add demo numbers/OTP hint (`9000000101`, `123456`) + 1-tap `"Fill demo"` chip before `"Send code"`; format `+91 90000 00101`; auto-focus OTP box; add explicit `"Continue in English"` button or instant feedback on language selection. | Judges without the written brief get stuck before `"Send code"`. | S | should | Language choice and manual OTP verification stay intact. |
| S6 | `Counter` | Surface a labelled `"Demo: simulate voice + UPI sale"` trigger in Counter menu when notification alerts are off (`Simulated`). | Lets any judge witness the spoken-bill + UPI checksum flow (`C.Demo #1-2`) live in 10 seconds without system notification setup. | M | could | Auto listening, Manual quick-tap grid, and real UPI listener remain primary. |

### Delivery app (Android)

| # | Where | Change | Why | Size | Priority | Feature kept: how |
|---|---|---|---|---|---|---|
| R1 | `Today` route & `Stop 1` detail | Group split SKU rows or label destination (`"6 of 6 · for Manjunatha Provisions"`, `"3 of 3 · for New Hira Provisions"`); fix `"Count what you hand over"` on pick-up stops to `"Count what you pick up"`; change document subtext `"Handed over..."` (shown before ticking) to `"Mark handed over..."`; explain under disabled `Send count`: `"Check batch match and documents above to enable"`. | Stops 1 looks duplicated without reason, uses wrong hand-over wording on pick-up, and doesn't tell the driver why `Send count` is disabled. | S | must | Same per-move counts, batch check, and document checklist remain enforced. |
| R2 | Launch permissions & map prompt | Delay Android notification permission popup and `"Show where you are"` prompt until after `Today` route renders (or add a clean inline explanation card like Shop app); add a compact route map on `Today`. | Removes two blocking permission interruptions before a cold judge can see the route, and makes `"the van route"` visually memorable. | S–M | should | Explicit notification/location consent and `"Not now"` stay intact. |
| R3 | `Today` typography & sign-in | Use non-breaking spaces (`500\u00A0g`) so `"Bournvita 500 g"` never breaks `"g"` onto its own line; merge `"48 Units to pick up / 48 Units to drop"` or clarify `"48 moving"`; trim `"Later"` badges on queued stops; add `"Demo: 9000000003, code 123456"` hint on sign-in and match theme setting (`Dark`/`Light`) with Shop app. | Eliminates awkward text wraps, visual noise, and dark/light theme surprise on the same device. | S | could | All stop counts, queue states, and manual OTP flow stay intact. |

### README / Deck / Criteria (`playbook/CRITERIA.md`)

| # | Where | Change | Why | Size | Priority | Feature kept: how |
|---|---|---|---|---|---|---|
| P1 | `README.md` (lines 15–21) & `deck.html` (slide 12) | Replace `<YOUTUBE_URL>`, `<SHOP_APK_URL>`, `<DELIVERY_APK_URL>`, `<PUBLIC_REPO_LINK>` with live published URLs. | Unresolved template tags right at the top of README cost credibility (`T1` / `T3`). | S | must | Same table structure. |
| P2 | `deck.html` slide 6 & `/evals` (`T2`, `C1`) | Record and score even 20–30 real spoken clips (code-mixed Hindi/English) to replace `"Speech on real recorded clips: Pending / Not measured yet"`. | Currently undercuts the `"Voice-first"` claim on `T2` and `C1`. | M | must | Parser and 90-day backtest tables stay alongside it. |
| P3 | `deck.html` slide 4 & video (`T3`) | Capture the 3-minute uncut S24 video (spoken order → UPI checksum → owner offer → `"Only 3"` / `"No"` re-plan → live van update → drafts) and update slide 4 stills to S24 captures after `S1` contrast fix. | Moves `T3` from 1 to 2 by proving the entire counter-to-van chain live on hardware. | M | must | Existing architecture & synthetic backtest proof stay. |
| P4 | `deck.html` & `MARKET.md` (`E1`, `E3`) | Run 3–5 real kirana / distributor conversations (with consented quotes) and connect avoided expiry ₹ to the ₹150/shop/month fee. | Moves entrepreneurial criteria (`E1`–`E3`) off pure desk research. | M | should | Existing cited market sources remain cleanly labelled. |

---

## 3. Where the three reviewers agreed and disagreed

### Strong consensus (all three)
1. **The `"Answer for owners"` drawer UX is broken at completion:** `Say yes to all` runs slowly without clear progress and leaves the drawer stuck open over the updated dashboard when `0` questions remain.
2. **Pre-run `GET /routes/{id}/plan` 404 console errors:** All three hit multiple HTTP 404 errors on load/refresh (`2` observed by Gemini, `7` observed by Codex/Claude).
3. **Stop 1 splits `Horlicks 500 g` (`Batch B2307`) twice without destination labels:** All three flagged that listing `6 × Horlicks 500 g` and `3 × Horlicks 500 g` separately on both Web `/delivery` and Android Delivery without naming the receiving shops (`Manjunatha` vs `New Hira` / `Raghavendra`) confuses the driver.
4. **Plan-version mismatch (`v1`/`v2` vs `plan version 4`/`5`):** Route book history and Delivery disagree on version numbers.
5. **Re-plan beat (`Only N` / `No`) is hidden if you click `Say yes to all`:** Judges easily miss the strongest agentic behaviour (`memory + re-plan without re-asking givers`).
6. **Shop app `"Stock offers"` vs `"Requests"` vs `"Recent offers"` / `"Stock chit"` naming mismatch** — needs one consistent name, plus showing the signed-in shop name on Home.
7. **Evidence blockers in `playbook/CRITERIA.md`:** Unfilled README placeholders (`YOUTUBE_URL`, APKs, repo), `"Speech: Pending"` on real clips, missing live counter-capture beat in the 5-minute judge path, and lack of real kirana/distributor interviews (`E1`).

### Distinct catches & disagreements
- **Gemini uniquely caught (visual & device dark-mode audit):**
  - **Dark-mode black-text-on-dark-navy contrast failure** on Shop `Stock`, `Counter`, and `Bills` screens on the physical Galaxy S24 (`#1E2230` ink on dark cards).
  - **Clipped privacy footer** behind the Android gesture bar on the `Horlicks 500 g` Stock chit.
  - **Valuation gap (`₹4,655` vs `₹4,746`)** between `/agent` and `/whatif`, **leftover `"JanAI Café"` & `"not owners'"` typos**, double `[Simulated]` on `/whatif` rows, clipped `Sri Sai Super Mart` pin on `/overview` map, blank-looking 21-column `/twin` matrix, and clipped `/approvals` columns around ~970 px.
- **Claude uniquely caught (interactive `No` + Recent offers + accessibility audit):**
  - **Paperwork/count mismatch in Shop `Recent offers`** after a re-plan (`Return 3 · Yes to 0` paired with `CN-104 ₹720`, and `Return 9 · Yes to 9` paired with `CN-101 ₹1,440` for 6 units).
  - **`"Return N"` is wrong terminology** when Sri Sai is selling/giving stock to nearby shops (`Give N to <Shop>` matches the dashboard).
  - **Dead-end timing in the judge brief:** Answering on the dashboard first makes Shop Home say `"None waiting"`, hiding offers under a tiny clock icon (`Recent offers`).
  - **Accessibility bug:** `-` / `+` buttons in the Answer drawer announce `"Only 8"` / `"Only 9"`.
  - Missing route map on `/delivery` and Delivery app, plus `Home` lacking `"3 answered today"`.
- **Codex uniquely emphasised:**
  - **Blocking permission prompts too early on Delivery app** (`Allow notifications?` + `"Show where you are"` before showing the Today route; note Claude also noted the abrupt Android notification prompt vs Shop app's rationale card).
  - **"Answer for owners" phrasing** could read as impersonation unless framed clearly as **`"Simulate owner answers"`**.
  - **Shop language chooser** needs an explicit `"Continue in English"` cue; sidebar `More` should start collapsed.
- **Minor naming preference difference:**
  - On the trace page: **Codex** recommended **`Day book` (with `"Agent log"` subtitle)** to match the deck; **Claude** preferred replacing jargon (`Fold A/B`, `Cutting close`, etc.) while keeping plain words, and **Gemini** emphasised matching deck ↔ web terminology consistently either way.
  - On Shop offers: **Codex** suggested `"Stock requests"` / `"Move-stock requests"`, while **Claude** & **Gemini** picked **`Offers` / `Stock offers`** across all screens.

---

## 4. Curated Screenshots (`docs/reviews/judge-round2/`)

| File | Surface & Finding |
|---|---|
| [`01-web-signin.png`](judge-round2/01-web-signin.png) | Web `/login`: 4-step manual entry, unlabelled pre-login Settings icon |
| [`02-web-landing-prerun.png`](judge-round2/02-web-landing-prerun.png) | Web `/agent` pre-run: `Answer for owners` enabled before run; collapsed icon-only sidebar at ~1024 px |
| [`03-web-waiting-owners.png`](judge-round2/03-web-waiting-owners.png) | Web `/agent` post-run: `₹0` approved hides pending value; `7 owners 9 questions` vs `3 + 2 + 2 + 2` |
| [`04-web-fold-ab-jargon.png`](judge-round2/04-web-fold-ab-jargon.png) | Web `/agent` ticket card: `Fold A` / `Fold B`, `Unfold again` jargon |
| [`05-web-owners-drawer.png`](judge-round2/05-web-owners-drawer.png) | Web `/agent` drawer: missing `"One shop takes fewer"` / re-plan preset |
| [`06-web-route-done.png`](judge-round2/06-web-route-done.png) | Web `/agent` committed: `₹4,655` vs `/whatif` `₹4,746` discrepancy; `v1` vs Delivery `version 4` |
| [`07-web-whatif-discrepancy.png`](judge-round2/07-web-whatif-discrepancy.png) | Web `/whatif`: `₹4,746`, `"not owners'"` typo, double `Simulated`, `"13 units would expire"` under `₹0` |
| [`08-web-stock-by-shop-sparse.png`](judge-round2/08-web-stock-by-shop-sparse.png) | Web `/twin`: 21-column sparse grid forces horizontal scrolling at 1440 px |
| [`09-web-overview-map-clip.png`](judge-round2/09-web-overview-map-clip.png) | Web `/overview`: clipped `Sri Sai Super Mart` pin & overlapping labels; `"Stock-outs flagged: 3"` lists 2 shops |
| [`10-shop-home-offers.png`](judge-round2/10-shop-home-offers.png) | Shop Home (S24): `Stock offers` vs `Requests` tab mismatch; signed-in shop name hidden; duplicate Settings link |
| [`11-shop-offer-clipped-privacy.png`](judge-round2/11-shop-offer-clipped-privacy.png) | Shop Offer detail (S24): privacy guarantee clipped at bottom edge; `"Return 9"` wording |
| [`12-shop-stock-dark-contrast-bug.png`](judge-round2/12-shop-stock-dark-contrast-bug.png) | **Shop Stock (S24 Dark Mode Bug):** black ink headings/counts on dark navy background |
| [`13-shop-counter-dark-contrast-bug.png`](judge-round2/13-shop-counter-dark-contrast-bug.png) | **Shop Counter (S24 Dark Mode Bug):** black ink SKU names & prices on dark navy background; defaults to `Manual` |
| [`14-shop-bills-dark-contrast-bug.png`](judge-round2/14-shop-bills-dark-contrast-bug.png) | **Shop Bills (S24 Dark Mode Bug):** black ink totals, dates, and line items on dark navy background |
| [`15-delivery-today-route.png`](judge-round2/15-delivery-today-route.png) | Delivery `Today` (S24): split `6 Horlicks` + `3 Horlicks` lines; `500 / g` line wrap |
| [`16-delivery-stop1-duplicate-sku.png`](judge-round2/16-delivery-stop1-duplicate-sku.png) | Delivery `Stop 1` (S24): `"Count what you hand over"` at a pick-up stop; duplicate `B2307` cards with no destination labels |
| [`17-web-replan-after-no.png`](judge-round2/17-web-replan-after-no.png) | Web `/agent` drawer during re-plan (`Say yes to all 8` after declining 1 owner) |
