# Gemini review: ux-simplify (2026-12-12 14:46)

**Question:** Do not run any commands or tools; answer only from the context below, which is the visible text of every page. Act as a hackathon judge opening this product (Stockbridge: an agent that moves near-expiry stock between kirana shops on a distributor's route) cold. List what makes it hard to understand, which text, labels and options to cut, shorten, group or hide (no feature may be removed), and how a first-time visitor should be guided in the first 2 minutes. Be concrete: page, element, suggested change. Also say how to honour 'Label every simulation' (AGENTS.md section 5) with far fewer Simulated/Synthetic tags. Under 800 words, ranked by impact.

### Ranked Issues (by Judge Impact)

#### 1. Critical — Cold-start dead end & 9-click approval wall
- **`agent` (cold start) · `Answer for owners` button:** Visible and active before the agent has even run, alongside `Run agent`. **Change:** Hide `Answer for owners` until at least one question is open; make `Run agent` the sole primary CTA on an empty route.
- **`agent` / `approvals` · `Answer for owners` sheet:** Forces 9 individual `Yes / Only N / No` answers with no shortcut; a judge will quit before seeing re-planning, documents, or delivery updates. **Change:** Add two top presets—`Demo: 1 shop declines (shows re-plan)` and `Approve all`—while keeping all 9 per-question controls below.
- **`login` · Phone + OTP form:** Typing a 10-digit number and `123456` slows evaluation. **Change:** Keep the OTP form, add two one-click buttons beneath it: `Continue as Admin (Nanda)` and `Continue as Accountant (Priya)`.

#### 2. Critical — Broken data, log noise & cross-app date mismatch
- **`daybook` · `Recoveries` rows (`Recovered from to .`):** Blank shop names read as broken software. **Change:** Fix template interpolation (or hide rows missing endpoints) and show `Recovered 6 × Horlicks: Sri Sai → Manjunatha`.
- **`daybook` · 27 of 30 entries say `Asked`:** Duplicates `approvals` and buries actual agent reasoning. **Change:** Group each outreach batch into one collapsible row (`Asked 7 owners · 9 questions`) so `Detected`, `Refused (claim)`, `Re-planned`, and `Committed` stand out.
- **`Delivery App` (`Route 4 · Tuesday`) vs Dashboard (`Friday, 11 Dec`):** Date mismatch breaks the three-surface demo story. **Change:** Sync both to `Friday, 11 Dec`.

#### 3. High — Jargon and inverted navigation obscure the story
- **`sidebar` · Primary vs `More` split:** `Overview`, `Delivery`, and `Documents` are hidden under `More`, while `Day book` sits in primary nav. Judges cannot trace detect → approve → commit → deliver. **Change:** Set primary nav to `Overview`, `Agent plan` (was `Route book`), `Approvals`, `Documents`, `Delivery`; move `At-risk lots`, `Activity log` (was `Day book`), `Route twin`, `What-if` (was `Without and with`), and `Impact & evals` under `More` (with `Overview` linking straight into each).
- **`agent` · `Fold A`, `Fold B`, `Unfold again`, `Cutting close`, `Route 4... book`:** Paper metaphors confuse cold readers. **Change:** Rename to `Move 1`, `Move 2`, `Re-plan`, `Near expiry`, and `Route 4 · Agent plan`. Shorten `At our price, on moves both sides said yes to` to `Approved value (distributor price)`.
- **`twin` · 21 SKU columns + verbose cell text:** Judges drown in `On track` cells, and repeated `Shop, SKU. Status.` strings add clutter. **Change:** Default-filter to `Needs action (5 lots + 3 low stock)` with a toggle for `All 21 SKUs`; make the repeated shop/SKU prefix screen-reader-only.
- **`whatif` · Inline 11-shop list under `Shop closed`:** Pushes the impact comparison below the fold. **Change:** Collapse `Shop closed` into a select dropdown and place `Without vs With` totals side-by-side at the top.

#### 4. High — Repetitive prose buries key proof
- **`lots` · `What the agent does` column:** Repeats the same 17-word return-window sentence on 3 consecutive rows. **Change:** Keep the short action label (`Take back`, `Clearance`, `Brand claim`) and put the rule once in a compact collapsible `How actions are chosen` legend.
- **`approvals` · `Channel` & `Asked, answered` columns:** Repeats `App / WhatsApp / Simulated` and `2:31 pm, No answer yet` 9 times. **Change:** Merge into `Waiting · 2:31 pm` and `App, WhatsApp (1 sent)`.
- **`evals` · Parser caveat paragraph:** Honest but dense. **Change:** Keep the honesty, shorten the sublabel to `Text-only script (30 lines, no audio)` and tuck methodology notes inside an expandable `How it was measured` drawer so `-96.4%` and `1/224 vs 53/224` lead visually.

#### 5. Medium — Mobile dead-end home & onboarding friction
- **`Shop App` · `Home` screen:** Instructional placeholder (`The counter is ready. Open Counter...`) wastes the landing tab. **Change:** Show today's bill count, pending Stockbridge requests (with tap-through), and a `Start counter` button; group `Khata, Reorder, Weekly report, Manual mode, Settings` under a `Tools` section.
- **`Shop App` · 6-step onboarding:** Keep explicit audio/UPI consent steps (mandatory), but merge `What we keep` + `Check what was agreed` into one screen and add a `Fill demo code` button on sign-in.

---

### First 2-Minute Judge Guide
Add a dismissible 3-step progress bar across the top of the dashboard (`1. Run agent` → `2. Simulate owner replies` → `3. Review drafts & route`):
1. **0:00–0:25 (`login` → `Overview`):** One-click demo login lands on `Overview` showing `₹5,018 at risk`, the map, the **refused Bread lot** (proving safety guardrails), and a `Run agent on Route 4` CTA.
2. **0:25–1:05 (`Agent plan`):** Agent surfaces 5 lots (4 moves, 1 claim). Next-step prompt highlights `Simulate owner replies`.
3. **1:05–1:35 (Approvals sheet):** Judge picks `Demo: 1 shop declines` to watch the agent re-plan (`v1 → v2`) and update `Approved value` live.
4. **1:35–2:00 (Commit → Deliver → Proof):** Banner links to `Documents` (draft credit note/claim), `Delivery` (live van route), and `Impact & evals`.

---

### Honouring "Label Every Simulation" Without Tag Spam
Replace 70+ repeated row/header chips with three clean, compliant layers:
1. **One global environment pill** in the app shell (remove all per-page `Synthetic` header chips and duplicate sidebar tags): `Demo · Synthetic route`—clicking opens a drawer listing every simulated integration (OTP, WhatsApp, Tally, UPI trigger, seed route).
2. **Boundary-only labels on simulated actions/columns:** Label once at the point of interaction—`Simulate owner replies`, column header `Channel (WhatsApp simulated)`, button `Export to Tally (simulated)`, and the Shop Counter `Demo tools` drawer header—never on individual table rows, stops, or log entries.
3. **One provenance subtitle per metrics section** (`Overview`, `What-if`, `Impact & evals`) stating `Synthetic seed route` or `Synthetic 40-shop backtest (N=5)`.
