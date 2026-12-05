# Gemini review: p28-plan (2026-12-05 16:12)

**Question:** Do not run shell commands (they are denied in headless mode); read files only if needed, otherwise use the context below. Review this implementation plan for prompt 28 (distributor dashboard agent views, Next.js + FastAPI) plus the backend diff already written. Repo rules: AGENTS.md sections 5-6 (human approval, label simulations, never invent numbers, design v2 paper-world look in design/v2/final/FINAL_DIRECTION.md, one main job per screen, no AI slop). Answer: (1) correctness or data-derivation errors, (2) anything that would mislead a judge or fake consent, (3) is the page split simple enough for a non-technical judge, should the Route book be the landing page, (4) top 5 concrete changes. Be concise.

Here is the review of the p28 plan and backend diff against [AGENTS.md](file:///Users/daivikchawla/stockbridge-app/AGENTS.md), [CRITERIA.md](file:///Users/daivikchawla/stockbridge-app/playbook/CRITERIA.md), [FINAL_DIRECTION.md](file:///Users/daivikchawla/stockbridge-app/design/v2/final/FINAL_DIRECTION.md), and [tokens.json](file:///Users/daivikchawla/stockbridge-app/design/tokens.json).

---

### 1. Correctness & data-derivation errors

- **[P0] `"Only N"` cannot be derived from `RequestOut`.**
  [schemas_agent.py](file:///Users/daivikchawla/stockbridge-app/backend/app/schemas_agent.py#L57-L74) has `qty` and `status`, **not `accepted_qty`**. While a lot is still waiting on other owners, `move.approved_qty` is `0` ([tables.py](file:///Users/daivikchawla/stockbridge-app/backend/app/models/tables.py#L450)), a `give` request has `move_id = None`, and [service.py](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L593-L610) does not include `accepted_qty` in `trace.data` (and logs partial `give` as step `"approve"`, not `"partial"`). You cannot render `"Only N"` or live `12 → 9` strike-and-rewrite without adding `accepted_qty: int | None` to `RequestOut`.

- **[P0] Accountant role breaks `/agent` and silently corrupts `/approvals`.**
  In [api/agent.py](file:///Users/daivikchawla/stockbridge-app/backend/app/api/agent.py#L127-L137), `get_cycle` returns `at_risk=[]`, `trace=[]`, and `message_params={}` for `ACCOUNTANT`.
  - `/agent` ("Lots on the van", "Claim drafted", "Not asked again") is built from `at_risk` and `trace`, so an accountant gets an empty book showing ₹0 claims (no role guard is planned for `/agent`).
  - `/approvals` derives WhatsApp channel, reminder count, and `answered_at` from `cycle.trace`, and pack name from `message_params` / `twin.lots`. For the accountant, `/approvals` will silently show `0` reminders, `"App"` instead of WhatsApp, blank answer times, and missing pack names.

- **[P1] Superseded, withdrawn, and carried-over requests will mis-render.**
  - **Superseded takes:** When a holder gives less than planned, [resolve_lot](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L672-L686) cancels the first `take` (`cancel_reason="superseded"`) and creates a second `take` for the same `move_id`. Because [cycle_requests](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L232-L234) orders by `(Proposal.round, Request.id)` (random UUIDv4), a naive `move_id → request` map can pick the superseded row over the live one. Filter out `cancel_reason === "superseded"` first.
  - **Withdrawn `give` requests:** [resolve_lot](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L650-L655) emits trace step `"decline"` with `request_id=str(give.id)` when all receivers decline and the system withdraws the holder's ask (`status="cancelled"`). Matching `/approvals` answer timestamps on trace step `"decline"` will attribute a system withdrawal as the holder's answer time.
  - **Round 2+ carried-over `give` requests:** [run_round](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L389-L393) creates an already-`accepted` `give` row with no `ask` or `approve` trace line. In `/approvals`, showing it as a normal round-2 request makes it look like the holder *was* asked again. Label/group it as carried over from round 1.
  - **Same shop across two rounds:** Key carton panels by `move.id` (not `shop_id`), or a round-2 top-up to the same receiver overwrites its settled round-1 stamp.

- **[P1] Claim slip number, Day Book document numbers, and link target are missing.**
  `useDocuments` is not in [queries.ts](file:///Users/daivikchawla/stockbridge-app/web/src/lib/queries.ts), and `refuse` / `commit` trace `data` only carry `document_id` UUIDs ([service.py](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L479-L485), [service.py](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L779)), not `CLM-xxx` numbers. Also, linking to prompt 29's `/documents` page in p28 creates a 404; either fetch `GET /v1/documents` ([documents.py](file:///Users/daivikchawla/stockbridge-app/backend/app/api/documents.py#L40)) and open an authenticated blob preview of `GET /v1/documents/{id}/pdf` ([documents.py](file:///Users/daivikchawla/stockbridge-app/backend/app/api/documents.py#L91)), or keep the slip non-navigating until p29.

- **[P1] Rupee/paise and `unsold` mismatches.**
  - `cycle.at_risk[i].value_at_risk` is in **whole rupees** ([twin.py](file:///Users/daivikchawla/stockbridge-app/backend/twin/twin.py#L135), multiplied by 100 at [service.py](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L463)), while `MoveOut.unit_price_paise` and `TwinLotOut.value_at_risk_paise` are in **paise**. Multiply `at_risk.value_at_risk` by `100` before passing to `rupees()`.
  - On `/lots`, [api/twin.py](file:///Users/daivikchawla/stockbridge-app/backend/app/api/twin.py#L133-L134) returns raw `unsold_before_expiry` without subtracting `reserved_qty`, while `value_at_risk_paise` *does* subtract `reserved_qty` ([twin.py](file:///Users/daivikchawla/stockbridge-app/backend/twin/twin.py#L119)). Display `Math.min(unsold_before_expiry, qty - reserved_qty)` so units × cost matches value at risk.
  - For the `/lots` "too far out" footnote, count only lots where `days_to_expiry > policy.horizon_days` and note they are outside the 90-day horizon (not necessarily unsold).

- **[P2] Demo sheet role/tenant gating & Playwright family mismatch.**
  - [simulate_answer](file:///Users/daivikchawla/stockbridge-app/backend/app/api/agent.py#L234-L236) requires `demo_mode`, `DISTRIBUTOR_ID`, and `ADMIN`. The plan hides "Answer for owners" only on `!session.simulated` ([auth.ts](file:///Users/daivikchawla/stockbridge-app/web/src/lib/auth.ts#L13) sets `simulated = simulated_otp`, true for accountants too). Gate on `session.simulated && isAdmin && session.me.distributor.synthetic`.
  - Playwright step 4 asserts family `route`, which `/daybook` folds into `commit`, and omits `answers` (which proves A6). Align the 8 families with [prompt 28](file:///Users/daivikchawla/stockbridge-app/playbook/prompts/28_dashboard_agent_trace.md#L27) and include `answers`.

---

### 2. Anything that could mislead a judge or fake consent (AGENTS.md §5 & CRITERIA.md A6/C6)

- **[P0] Simulated answers become indistinguishable from real owner consent once the sheet closes.**
  - `RequestOut` has no `simulated` flag, so a simulated answer renders the exact same green `YES` stamp on `/agent` and `/approvals` as a real shop owner's tap, violating AGENTS.md §5 ("Label every simulation").
  - Worse, in [approve_move](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L766-L779), the `commit` trace line unconditionally writes **`"Both owners said yes"`** and the `move.approved` audit row puts the admin's `user_id` in `approved_by` with **no `simulated: true` flag**; [finish](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L491-L493) unconditionally writes **`"All owners answered."`**
  - **Fix:** Expose `simulated: bool` on `RequestOut` (from `Answer` joined to `AppUser.role != 'shop_owner'`), render a visible `"Simulated"` tag on simulated stamps/approval rows, and qualify `commit`/`done` trace lines and `move.approved` audit detail when any approving answer was simulated.

- **[P1] Hardcoded `"0 can sell in time"` in "Why it refused".**
  Refusal happens when `days_to_expiry - lead_days < min_sell_days` ([twin.py](file:///Users/daivikchawla/stockbridge-app/backend/twin/twin.py#L125)), not necessarily because 0 units can sell (e.g. 5 days left − 2 lead days = 3 days < 7 `min_sell_days`). Never hardcode `0`; show real `qty` vs `qty - unsold` (selling at holder) and the policy threshold (`N days left; needs at least 7 after van arrival`).

- **[P1] `"Not asked again: N owners who already said yes"` miscounts.**
  Counting round ≥ 2 `memory` trace lines with `data.lot_id` ([service.py](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L389-L393)) counts **reused holder agreements per lot**, not unique owners, and excludes round-1 receivers whose approvals stayed untouched. Also rename `lib/agent.ts`'s `askedTwice` so code and copy agree (e.g., `carriedOverCount` → `"Agreements carried over without re-asking: N"`).

- **[P2] Synthetic badge & v2 contrast/copy rules.**
  - Include the `Synthetic` tag on `/agent` when `session.me.distributor.synthetic` is true (matching [dashboard.png](file:///Users/daivikchawla/stockbridge-app/design/v2/final/boards/dashboard.png) and [overview-page.tsx](file:///Users/daivikchawla/stockbridge-app/web/src/features/overview/overview-page.tsx#L188)).
  - Contrast/tokens: [tokens.json](file:///Users/daivikchawla/stockbridge-app/design/tokens.json#L109) forbids `haldi` (`#D99A1E`) as text on light grounds (use `warning` `#8A5A00` or `ink` for `"Waiting"` stamp text, haldi border/wash only) and restricts `munim` (`#D2401E`, 4.2:1) to ≥ 19 px bold (use `error` `#B83518` for body-sized rewritten numbers). Keep the Kalam red-hand line ≤ 12 words ([tokens.json](file:///Users/daivikchawla/stockbridge-app/design/tokens.json#L614) — 3-word Bengaluru shop names will push `"N would expire at <holder>. Now every pack sells in time."` over 12 words). Note also [tokens.json](file:///Users/daivikchawla/stockbridge-app/design/tokens.json#L616-L622) specifies **uppercase** weight `800` for stamps (matching [dashboard.png](file:///Users/daivikchawla/stockbridge-app/design/v2/final/boards/dashboard.png)), overriding [FINAL_DIRECTION.md](file:///Users/daivikchawla/stockbridge-app/design/v2/final/FINAL_DIRECTION.md#L3).

---

### 3. Page split & landing page

- **Is the 4-new-page split simple enough?**
  **Slightly too fragmented.** Adding 4 top-level pages makes 6 nav items now, and prompt 29 (Documents/Claims, What-if/Impact, Evals) will push the sidebar to 9 — double the 4-item sidebar in [dashboard.png](file:///Users/daivikchawla/stockbridge-app/design/v2/final/boards/dashboard.png). A non-technical judge seeing **Route book**, **Approvals**, and **Day book** as three separate top-level views of the *same* cycle has to guess which one to click.
  **Better split:** Keep the `/approvals` URL (for direct linking and prompt 28), or fold **Approvals** into a second tab inside **Route book** (`Cartons` | `Approvals`) so the top-level nav stays at 5 items (**Route book, At-risk lots, Day book, Overview, Route twin**) and approvals sit right beside the stamps on the carton.

- **Should Route book (`/agent`) be the landing page?**
  **Yes — for `distributor_admin`.** Prompt 28 is the hero judging view, `/overview` is pre-v2 and its "Run agent" button now just links to `/agent`, so landing on `/overview` wastes the first impression on a detour. Update [page.tsx](file:///Users/daivikchawla/stockbridge-app/web/src/app/page.tsx#L4), login redirect, and the p27 smoke test to land admins on `/agent` — while keeping `accountant` landing on `/overview` (until p29's Documents page exists) because `get_cycle` strips `at_risk` and `trace` for accountants.

---

### 4. Top 5 concrete changes

1. **Extend `RequestOut` + tag simulated commits in backend** ([schemas_agent.py](file:///Users/daivikchawla/stockbridge-app/backend/app/schemas_agent.py#L57-L74), [api/agent.py](file:///Users/daivikchawla/stockbridge-app/backend/app/api/agent.py#L127-L137), [service.py](file:///Users/daivikchawla/stockbridge-app/backend/app/agent/service.py#L766-L779)): add `accepted_qty`, `answered_at`, `reminded_at`, `whatsapp_at`, and `simulated` to `RequestOut` (from `Answer` / `Request` rows), render a `"Simulated"` badge on simulated stamps/rows, and qualify `move.approved` audit + `commit`/`done` trace lines when any approving answer was simulated.
2. **Harden `lib/agent.ts` state derivations:** filter out `cancel_reason === "superseded"`, key carton panels by `move.id`, label round-2+ carried-over `give` requests so they don't appear re-asked, convert `at_risk.value_at_risk` (rupees → paise), cap `/lots` unsold units at `qty - reserved_qty`, and rename/relabel `askedTwice` to match what it counts.
3. **Wire real data into "Why it refused" and claim slips:** add `useDocuments` (`GET /v1/documents`) for real `CLM-xxx` numbers on the carbon slip and Day Book details, preview the PDF via `GET /v1/documents/{id}/pdf` instead of dead-linking to p29's `/documents`, and derive refusal bars from real `qty`/`unsold`/`days_to_expiry` + policy rules (never hardcoded `0`).
4. **Add role & accessibility guards:** show a clean role message on `/agent` for accountants, gate "Answer for owners" on `session.simulated && isAdmin && session.me.distributor.synthetic`, fix `haldi` / `munim` contrast per [tokens.json](file:///Users/daivikchawla/stockbridge-app/design/tokens.json#L109), keep Kalam hand ≤ 12 words, and add the `Synthetic` tag to `/agent`.
5. **Make `/agent` the admin landing page and tighten navigation/Playwright:** redirect admin sign-in and `/` to `/agent` (keep accountant on `/overview`), fold Approvals into a tab on Route book (or keep nav tight), and align `/daybook` step families with Playwright step 4 (including `answers` and `route`).
