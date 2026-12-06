# Gemini review: p23-plan (2026-12-07 00:01)

**Question:** Do not use any tools: everything you need is in the text below. Review this implementation plan (kirana stock/khata/reorder/report; FastAPI + Android Compose) against the code excerpts given. Find correctness and privacy risks (a shop must never see another shop's sales; owner approves every order; budget cannot be exceeded without an explicit override), missing states, wrong assumptions, and scope too big for one PR. Rank top issues P0/P1/P2, concise.

### P0 — Correctness, privacy, and data integrity

1. **Café helpers can likely read/write Khata (`backend/app/api/shopbooks.py`, `_khata_shop`)**
   - `_khata_shop` calls `shop_for_own_data(p, shop_id)` and only blocks `p.role in OFFICE`. Because `AGENTS.md` §5 and the Stock check flow allow JanAI Café helpers to access a shop's own endpoints via `shop_for_own_data`, `_khata_shop` would let café helpers read and mutate the shop's private khata—contradicting the plan's assumption ("café helpers get 404 → 'Only the shop sees its khata'").
   - **Change:** Explicitly restrict `_khata_shop` to `OWNER` and counter helpers (returning 404 for café helpers as well as `OFFICE`), and add a test asserting 404 for café helpers.

2. **Stale budget math and missing persistence for `over_budget_ok` (`backend/app/api/shopbooks.py`, `send_reorder` & `_reorder_out`)**
   - When `over_budget_ok=True` bypasses `Shop.spent_this_week_paise + total <= Shop.weekly_budget_paise`, computing `over_budget_paise` from the `shop` object loaded before `begin_idempotent` is racy under concurrent clearance-offer approvals or parallel sends.
   - The plan claims "all additive; no migration needed", yet adds `over_budget_paise` to `ReorderOut`. `_reorder_out(r)` only receives `ReorderSuggestion` (whose `budget_left_paise` is a creation-time snapshot, not the send-time budget), so `list_reorders` and `route_reorders` cannot return an accurate `over_budget_paise` without persisting it.
   - **Change:** Use `UPDATE ... RETURNING Shop.spent_this_week_paise, Shop.weekly_budget_paise` in `send_reorder` to compute the exact post-update overage for the audit row and response, and add a column (small Alembic migration) on `ReorderSuggestion` for `over_budget_paise`.

3. **Stock fate & consent bugs vs `RouteTwin` (`GET /v1/shops/{shop_id}/stock` vs `twin.py`, `unsold_before_expiry` & `at_risk`)**
   - **Reserved units ignored:** `twin.py` `at_risk()` computes `unsold = min(self.unsold_before_expiry(lot), lot.free_qty)` so units already reserved for an approved move are not flagged. The plan's fate rule checks `unsold > 0` without subtracting `reserved`, which will falsely show `will_expire` / `claim` on lots already scheduled for pickup.
   - **Missing `expired` and `horizon_days`:** `at_risk()` handles `dte <= 0` as `"expired"` and skips `dte > self.policy.horizon_days` (90). The plan omits both, so already-expired stock falls into `claim` and slow-moving stock >90 days out shows `will_expire`.
   - **No-consent lot loading:** `create_reorder` (`shopbooks.py`) checks `str(shop.id) not in twin.shops` for `data_use` consent. If `load_route_twin` omits non-consenting shops, `/stock` cannot read lots from `twin` when consent is off.
   - **Change:** Query `Lot` directly by `shop_id` from DB; gate `units_per_day`, `days_of_cover`, `fate`, `unsold_at_expiry` (and clarify `sold_30d`) on `data_use` consent; align fate logic with `at_risk()` (`free_qty`, `dte <= 0`, `horizon_days`).

---

### P1 — Edge cases, missing states, and UX correctness

4. **Khata adjustment on bill edit (`bills.py` edit excerpt)**
   - The existing check `select(KhataEntry.id).where(KhataEntry.sale_id == fresh.id)` only checks existence. Editing a khata bill needs the full initial `KhataEntry` (deterministic `ORDER BY id`) to copy `customer_label`, guard against `new_total - old_total == 0` (invalid `KhataEntry`), compute the delta before overwriting `fresh.total_paise`, and enforce non-`OFFICE`/non-café-helper access.

5. **Outbox `409` handling and ₹0 orders (`send_reorder`, Android `OutboxKind.Reorder`)**
   - Queueing `send_reorder` offline via `OutboxKind.Reorder` can hit terminal `409`s on sync (`over_budget`, `suggestion_stale`, `already_sent`). The outbox worker must surface `409` to the owner as a failed item requiring action, not retry indefinitely.
   - `send_reorder` currently allows all-zero quantities (`total == 0`), marking an empty order `"sent"`. Reject `total == 0` with `422` on the backend and disable "Send to distributor" when total is 0 on Android.

6. **Missing states on Android (Voice Khata offline, Report empty week, PNG share clipping)**
   - **Voice Khata:** `/khata/heard` requires server-side parsing and cannot work offline; disable or show "Needs network for voice" on `ManualMic` when offline, and ensure the 10 s **Undo** queues via `OutboxKind.Khata` if connectivity drops right after the heard call.
   - **Weekly report empty state:** `first_week` only covers shops with no prior bills ever. Add an empty-week state for returning shops with 0 bills in the selected 7-day range.
   - **Share as image:** `rememberGraphicsLayer().toImageBitmap()` on a scrollable container clips off-screen content; render an unclipped full-height layout for the `FileProvider` PNG export.

7. **Take-back privacy check (`shopbooks.py`, `create_reorder`)**
   - `ReorderSuggestion.lines` stores `reason` and `lot_id`. Verify `agent/reorder.py` never writes the source shop's name or selling rate into `reason`, and do not render `reason` in the Android Reorder UI—only `"From a nearby shop"`.

---

### P2 — Scope too big for one PR

8. **Split `p23-shop-stock-khata` into 3 PRs**
   - Packing 2 new backend endpoints, 3 behavior changes + migration + OpenAPI/codegen, 2 new Android modules (`:feature:stock`, `:feature:books`), 6+ screens/sheets, WorkManager notifications, deep links, Outbox extensions, PNG export, TTS, EN+HI strings, unit tests, and light/dark emulator screenshots into one PR creates high review and regression risk.
   - **Change:** Split into:
     1. **Backend + contracts:** `/stock`, `/weekly-report`, `over_budget_ok` + migration, `bills.py` khata adjustment, `/khata/heard` mic consent, `openapi.json` + TS/Kotlin codegen.
     2. **`:feature:stock`:** Stock tab, Item detail, Helper stock check, Daily expiry worker + deep link.
     3. **`:feature:books`:** Khata (+ voice/undo), Reorder (+ override dialog), Weekly report (+ PNG share).
