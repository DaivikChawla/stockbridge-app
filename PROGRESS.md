# PROGRESS.md: the hand-off log

Newest entry at the top. Every session, by any person or any agent, adds one entry before it stops. This file is how a fresh session on another account picks up with zero context.

## Template (copy this)

```
## YYYY-MM-DD HH:MM · p<NN> <prompt name> · <who> (<tool / account>)
**Branch / PR:** p<NN>-slug · #PR
**Done:** what now works (link files, screenshots in docs/screens/)
**Not done / next step:** the exact next action, so the next session can start immediately
**Decisions:** anything new (also add to docs/DECISIONS.md)
**Gates:** backend tests ✓/✗ · android build ✓/✗ · web build ✓/✗ · reviewed by codex/agy ✓/✗
**Blockers / questions for Daivik:**
```

---

## 2026-12-20 15:12 IST · p97 In-app voice & bill-photo stock intake polish · Parv

**Branch / PR:** `p97-voice-bill-photo-polish` (stacked on PR #190 `p96-whatsapp-multiturn-fix`; `main` remains frozen at `10f98f5`).

**Done:**
- Backend voice intake (`backend/capture/stock_voice.py`, `backend/app/api/stock_intake_voice.py`): expanded spoken date formats (`30th June 2027`, `June 30, 2027`, `21dec-2027`, `30 6 2027`, protecting commas inside dates from clause splitting), informal cost phrasings (`at 32 rs`, `bought for 11`), STT batch typos + spaced batch codes (`batch B 12` → `B12`), MRP-based pack disambiguation, and optional structured JSON enrichment when deterministic extraction leaves fields missing (never inventing expiry, batch, cost, or units-per-case).
- Backend bill-photo intake (`backend/capture/bill_photo.py`): added compact/text dates (`21dec-2027`, `Jun 30, 2027`), standalone quantity units (`24 pcs`, `2 cases`), and structured JSON parsing over Tesseract OCR output when a configured provider key is present.
- Android Shop app (`android/feature/stock/`, `android/app-shop/`): replaced low-res `TakePicturePreview` with full-resolution `TakePicture` via dedicated `BillPhotoFileProvider` (temp cache file deleted immediately after encoding), moved gallery/camera decode + EXIF rotation + `<= 1600 px` downscale onto `Dispatchers.IO`, raised `/bill-photo/image` Ktor timeout to 45 s, added 1-tap "Use ordered qty" button, replaced `catalogue.take(6)` with a searchable pack picker in both voice and bill-photo editors, preserved partial voice transcripts on stop, and added an editable heard-transcript box with Re-parse. Both English and Hindi strings updated.
- Built Shop debug APK pointed at live Azure (`/Volumes/PARV/dev/stockbridge/releases/stockbridge-shop-p97-azure-debug.apk`).

**Not done / next step:** Merge stacked PRs #189 → #190 → p97 after Daivik lifts the `main` freeze.
**Decisions:** Added `BillPhotoFileProvider` subclass so `:feature:stock` does not collide with `:feature:books`'s `FileProvider`.
**Gates:** backend unit tests ✓ (`33 passed`) · ruff ✓ · android `:feature:stock:testDebugUnitTest` ✓ · android `:app-shop:assembleDebug` ✓
**Blockers / questions for Daivik:** None.

---

## 2026-12-20 13:30 IST · p96 Multi-turn WhatsApp stock-intake conversation fix · Parv's Antigravity

**Branch / PR:** `p96-whatsapp-multiturn-fix` (stacked on PR #189 `p95-whatsapp-friendly-intake`; NOT merged into frozen `main` `10f98f5`).

**Done:** Fixed the 4 multi-turn conversation bugs in `backend/app/api/whatsapp_write.py`:
- `_find_draft(..., short_code=None)` now returns the most recent active draft updated within 30 min (`order_by(updated_at DESC)`) instead of returning `None` when 2+ pending drafts exist; added `CLEAR` / `RESET` / `NEW` and auto-cancellation of stale drafts (>30 min) on new `add`.
- Replying with a pack number (`1`) or label (`Maggi 70 g (MRP Rs 14)`, `70g`) updates the active draft in-place instead of starting a new draft and dropping `qty`; also guarded `intent == "add"` from creating a duplicate draft when matching a pending row's candidate with `qty=None`.
- Added deterministic `_parse_terse_draft_reply()` for unlabeled replies like `"10, 10rs,21dec-2027"` and `"skip batch confirm"`, plus fixed `_TEXT_DMY_RE` to accept hyphenated dates like `21-dec-27`.
- Fixed two `_confirm_draft()` signature mismatches from PR #189 (`request` + `draft.id` args).
- Tightened `classify_natural_intent()` prompt so it never tells the owner it cannot process raw data when a draft is active; added `cost_present` boolean while keeping stored `purchase_cost_paise` out of the provider prompt.
- Added unit + DB multi-turn sequence tests (including 3 pre-existing stale drafts) in `backend/tests/test_whatsapp_write.py`.

**Not done / next step:** Wait for `main` freeze to lift after the 4:20 PM pitch before merging PR #189 and this PR.

**Decisions:** Respects `main` freeze at `10f98f5` (Issue #56). No demo reset run.

**Gates:** `ruff check` ✓ · `pytest -m "not db"` ✓ · CI Postgres 17 DB tests running on PR.

**Blockers / questions for Daivik:** Review after Sunday pitch freeze lifts.

---

## 2026-12-20 07:13 IST · p117 Guard AudioRecord release in Sarvam mic source · Daivik's Antigravity

**Branch / PR:** `p117-mic-release-guard`.

**Done:** Check `AudioRecord.STATE_INITIALIZED` before starting and `RECORDSTATE_RECORDING` before calling `stop()` in `MicAudioSource.frames()`, wrapping `stop()` in `runCatching` so a refused/uninitialized start never throws inside `finally` and skips `record.release()` (leaking the mic during live demos).

**Not done / next step:** Merge after Android CI passes and include in the next APK rebuild.

**Decisions:** None.

**Gates:** `git diff --check` passed locally; Android CI runs spotless, unit tests, and demo build.

**Blockers / questions for Daivik:** None.

---

## 2026-12-20 07:10 IST · p116 Surface failed Clear session and dedupe utterance IDs · Daivik's Antigravity

**Branch / PR:** `p116-clear-session-error`.

**Done:** If `clearSession()` fails on the server (e.g. a momentary Wi-Fi blip right before a demo sentence), re-fetch the real server counter lines via `refreshCounter(shop)` and show the error via `problem(result.error)` instead of silently pretending the counter pool is clean. Also deduplicate `utteranceIds` before taking the last 100 so duplicate IDs never crowd out earlier lines.

**Not done / next step:** Merge after Android CI passes and include in the next APK rebuild.

**Decisions:** None.

**Gates:** `git diff --check` passed locally; Android CI runs spotless, unit tests, and demo build.

**Blockers / questions for Daivik:** None.

---

## 2026-12-20 07:01 IST · p115 Calm demo-reset cooldown and disabled messages · Daivik's Antigravity

**Branch / PR:** `p115-demo-reset-messages`.

**Done:** Show a calm cooldown message (`resetWait`, English and Hindi) in the dashboard's Reset Demo dialog when the server answers HTTP `429` from #174's 30 s cooldown, and treat HTTP `403` (reset secret required) as switched off instead of showing the generic failure message. Also ran the read-only `scripts/presubmit-check.sh` check (only remaining failure is Azure running `2e64fd6e` instead of latest `main`), and verified all 31 web pack photos, EN/HI message key parity, and deck image paths.

**Not done / next step:** Let web CI run, merge, and include in the Vercel redeploy alongside #178 and #180–#183.

**Decisions:** None.

**Gates:** `git diff --check` and JSON validation passed locally; web CI runs build/lint checks.

**Blockers / questions for Daivik:** None.

---

## 2026-12-20 08:00 IST · p111–p114 Amogh's last demo asks · Daivik's Claude

**Branch / PR:** `p111-web-pack-photos` (#180), `p112-demo-khata` (#181), `p113-about-simulated` (#182), `p114-free-first-pricing` (this PR).

**Done:**
- Missing item icons: the Shop app on `main` already maps all 31 live items in `packPhoto()`; a phone showing a plain box for the 13 newer items runs an APK built before #132. The dashboard mapped only 10, now all 31 (#180).
- Preloaded demo: the demo reset gives Sri Sai 10 synthetic khata lines, 5 customers, ₹705 owed (#181). Offers are not seeded (the agent makes them live in beat 2) and reorder needs nothing (the screen builds its suggestion on open).
- Settings > About and what is simulated now matches the code (#182).
- Pricing: the first 2 months free, then ₹150 per active shop a month (Amogh's proposal); updated in DEMO_SCRIPT, PRD E3, MARKET.md, deck slide 11 and the dashboard Savings page note.

**Not done / next step:** Daivik merges the four PRs, then the final APK build and Azure redeploy from `main`. The deck PDF needs a rebuild for the slide 11 line.

**Decisions:** free first 2 months (team, 20 Dec).

**Gates:** backend, Android and web CI on each PR (no local toolchain in this session).

**Blockers / questions for Daivik:** merge OK for #180 to #183.

---

## 2026-12-20 06:28 IST · p110 Final polish before APK rebuild · Daivik's Antigravity

**Branch / PR:** `p110-final-polish` · tracked on #150.

**Done:** Read `BILL_PHOTO_GROQ_API_KEY`/`BILL_PHOTO_GROQ_MODEL` from `Settings` as well as process env in `backend/capture/bill_photo.py`; include `counterparty_shop_id` when `void_docs()` emits `document.drafted` in `backend/app/agent/service.py`; and await the in-flight/flushed tap job in `CounterRepository.post()` via `flushChosenNow()` before posting the next payment.

**Not done / next step:** Rebuild APKs and redeploy Azure from `main` after this PR merges.

**Decisions:** None.

**Gates:** Ruff passed; `pytest backend/tests/test_bill_photo.py -q` passed (10 passed, 1 skipped); full backend and Android CI run on the PR.

**Blockers / questions for Daivik:** None.

---

## 2026-12-20 06:18 IST · p109 Remaining P3 cleanup · Daivik's Antigravity

**Branch / PR:** `p109-p3-cleanup` · tracked on #150.

**Done:** Strip `<think>...</think>` blocks in `speech/llm.py` `chat_json()`; emit `document.drafted` on `approve_export` to `counterparty_shop_id` as well as `shop_id`; include `line_ids`/`pair` inside `sale.question` before `write_bill()` emits split-question events in `capture_flow.py`; make the shelf-life stepper symmetric around 90 days in `web/src/features/scheme/scheme-page.tsx`; hide `"about 0 a week"` in `OfferScreen.kt`; and map `409 not_waiting` to `EditProblem.NotEditable` in `BillsViewModel.kt`. (Verified `planner.py` `trip` penalty matches `twin.items[...].unit_cost`, which is already in rupees from `store.py`.)

**Not done / next step:** Let backend, web, and Android CI run on the PR.

**Decisions:** None.

**Gates:** Ruff and focused pytest run locally; full CI checks run on the PR.

**Blockers / questions for Daivik:** None.

---

## 2026-12-20 06:16 IST · p108 Service WhatsApp stamp and inbound bill retry fixes · Daivik's Antigravity

**Branch / PR:** `p108-service-otp-ocr-fixes` · tracked on #150.

**Done:** Require `whatsapp_demo_to` in `whatsapp_everyone()` so `WHATSAPP_ASK_ALL` never targets unconfigured placeholder phones; stamp `request.whatsapp_at` only when `send_whatsapp()` succeeds without raising; and defer `_mark_seen()` in `inbound_whatsapp_bill()` until OCR succeeds so transient OCR failures remain retryable.

**Not done / next step:** Follow up with `p109-p3-cleanup`.

**Decisions:** None.

**Gates:** Ruff and focused pytest run locally; backend CI runs full DB tests.

**Blockers / questions for Daivik:** None.

---

## 2026-12-20 06:14 IST · p107 WhatsApp write, help and bridge safety fixes · Daivik's Antigravity

**Branch / PR:** `p107-whatsapp-write-safety` · tracked on #150.

**Done:** Require an explicit draft code (`CONFIRM WAXXXXXX`) on WhatsApp stock-save confirmations (uncoded regex and intent-router confirmations prompt for the code without writing). Confirm under the route lock and `FOR UPDATE` on both `Route` and `WhatsappActivity`, persist and publish `receive_row` events, check non-expired unreserved stock (`max(0, qty - reserved_qty)`) using `route.twin_today`, reject `bool` values as numbers, preserve `net_cost_paise=0` in `bill_draft_to_rows`, read WhatsApp/Groq flags from `Settings` as well as process env, commit read transactions before external HTTP calls, gate `parse_stock_voice` fallback behind stock-entry cues, add bounded `message_id` dedupe for action replies, and decouple bridge `HELP_ENABLED`/`WRITE_ENABLED` from `INBOUND_ENABLED`.

**Not done / next step:** Follow up with `p108-service-otp-ocr-fixes` and `p109-p3-cleanup`.

**Decisions:** None.

**Gates:** Ruff passed; 10 passed / 3 DB skipped in focused pytest; 10/10 bridge node tests passed; `node --check` passed.

**Blockers / questions for Daivik:** None.

---

## 2026-12-20 05:55 IST · p106 Hindi pack choices in Auto Counter · Parv Dua

**Branch / PR:** `p106-counter-hindi-pack-choices`.

**Done:** Generic `मैगी` and `पारले जी` now include the active packs matching their Romanized names. The rule parser matched all 16 baskets from the synthetic provider comparison, up from 13. Added Counter API regressions for all three original misses, including UPI resolution to larger packs and cancellation of Lay’s.

**Not done / next step:** Review the PR and verify the Hindi requests on the demo phone after deployment.

**Decisions:** ADR p106 in `docs/DECISIONS.md`.

**Gates:** Ruff, rule parser, live catalogue and focused Counter API tests on disposable Postgres.

**Blockers / questions for Daivik:** PR review.

---

## 2026-12-20 06:30 IST · p88 Safe server hardening before the jury round · Claude Code (thread)

**Branch / PR:** `p88-safe-hardening`.

**Done:** server-only guards, all generous enough for a live demo: request body limit (1 MB, 8 MB for photos and files; 413), bill-photo reading and what-if at most two at once with the database connection given back first (503 `busy` after an 8 s wait), per-user limits on bill-photo images (20/min) and what-if (10/min), a 16 MP / 8000 px ceiling before OCR decodes an image, OTP maps capped at 10,000 phones, 30 code requests per address per 10 minutes, no WhatsApp code sent to a phone without an account (same answer), stream caps (10 per user, 200 in all; the oldest ends, a new one always opens). Off unless set: `DEMO_RESET_SECRET`, `DEMO_RESET_COOLDOWN_S`, `DEMO_LOCK_SEEDED_USERS`. The counter's heard and parse endpoints have no rate limit. The demo OTP fallback is unchanged. 749 backend tests pass, no slowdown.

**Not done / next step (after Sunday):** legacy route switch-off, the demo-OTP change when WhatsApp OTP is on, the Dockerfile forwarded-allow-ips change, and dashboard security headers / CSP.

**Blockers / questions for Daivik:** whether to set the three switches on Azure (setting the reset secret turns the dashboard's Reset button off).

## 2026-12-20 05:40 IST · p105 Auto Counter chips recognition · Parv Dua

**Branch / PR:** `p105-counter-chips-alias`.

**Done:** The Counter derives spoken chips aliases from active catalogue packs, including Lay’s rows without the stored aliases. It keeps generic pack choices, recognizes Hindi variants, and rejects bare “chip” as a plural snack alias unless it is explicitly listed. The synthetic Counter API flow produced one Lay’s line and saved it after a ₹10 payment.

**Not done / next step:** Verify the spoken phrase through the microphone on the demo S24 after the reviewed backend is deployed.

**Decisions:** ADR p105 in `docs/DECISIONS.md`.

**Gates:** Ruff, parser, live catalogue and Counter API tests on disposable Postgres. Synthetic fallback probe used three transcripts and a catalogue without generic chips aliases. Both providers returned Lay’s plus Kurkure for at least one successful request. Provider-specific statuses and timings are in the PR.

**Blockers / questions for Daivik:** Review and merge. The deployed catalogue and handset transcript at the time of the reported miss were not captured.

---

## 2026-12-20 05:40 IST · p87 New stock gets no expiry prediction for its first week · Claude Code (thread)

**Branch / PR:** `p87-new-item-fates`.

**Done:** stock a shop took in under 7 days ago, for an item with no week of its own sales there, now shows no fate on the Stock tab (null, which the app already shows as no tag) and is left out of the agent's risk list. Past-date lots and drafted claims still show "claim". The Stock tab also stops calling "will expire" past the agent's 90-day horizon. Demo opening lots now date from a month back, so the story's fates and plan are unchanged (all backend tests pass).

**Not done / next step:** Azure redeploy from main, then a demo reset (needed: it re-dates the opening lots). No APK rebuild.

**Blockers / questions for Daivik:** merge OK.

## 2026-12-20 05:22 IST · p103 WhatsApp stored purchase-cost privacy · Daivik’s Codex

**Branch / PR:** `p103-whatsapp-intent-privacy` · tracked on #150.

**Done:** The WhatsApp intent request omits the stored purchase-cost amount from the pending-draft context. The saved draft retains the cost for owner review. The classifier still receives the owner’s current message and the names of missing fields.

**Not done / next step:** Review backend CI and the remaining WhatsApp stock-write findings on #150 before enabling live writes.

**Decisions:** None. This follows the existing minimum-data rule.

**Gates:** Ruff and `git diff --check` passed. The focused suites had 14 passes and two local database skips. The new test intercepts the outgoing request without contacting a provider.

**Blockers / questions for Daivik:** PR review.

---

## 2026-12-20 05:19 IST · p102 Speech handshake fallback · Daivik’s Codex

**Branch / PR:** `p102-speech-handshake-fallback` · tracked on #150.

**Done:** A 400 or 422 handshake refusal with speaker labels requested now enters the existing plain streaming retry. Authentication and rate-limit refusals retain the normal failure path. Added mocked handshake coverage for all paths.

**Not done / next step:** Review the backend CI results. Keep speaker splitting off for Sunday until the real-noise device check is recorded.

**Decisions:** None. This uses the existing speech fallback policy.

**Gates:** Ruff and `git diff --check` passed. Seven focused tests passed without opening a socket. CI runs the existing local-socket integration tests.

**Blockers / questions for Daivik:** PR review.

---

## 2026-12-20 05:17 IST · p101 Stock-intake price entry and refusals · Daivik’s Codex

**Branch / PR:** `p101-stock-intake-price-and-retry` · tracked on #150.

**Done:** Stock-intake prices keep valid thousands groups and accept a decimal point for paise. Malformed comma groups remain editable. Definitive stock conflicts or a route change leave a draft editable and show a review message. An uncertain send keeps its retry key and edit lock.

**Not done / next step:** Verify the Android workflow and try a malformed price, a valid grouped price, and a refused draft on the intended Shop build.

**Decisions:** ADR p101 documents the price format and retry distinction.

**Gates:** Token, string resource and diff checks passed. Added cases for comma grouping and confirmed versus uncertain stock conflicts. Android CI runs the tests.

**Blockers / questions for Daivik:** PR review.

---

## 2026-12-20 05:15 IST · p100 Voice stock microphone consent · Daivik’s Codex

**Branch / PR:** `p100-stock-voice-consent` · tracked on #150.

**Done:** The voice-stock parser uses the shared microphone-consent check and returns `403 consent_missing` when consent is missing. Shop recognizes the standard response and the older backend’s response. The API test forces a revoked grant, verifies the rejection, then grants consent and verifies parsing succeeds.

**Not done / next step:** Review the backend, contract and Android workflows. Verify the Shop consent message on the intended build after an owner declines microphone consent.

**Decisions:** None. This follows the existing microphone-consent convention.

**Gates:** Ruff, generated client checks and `git diff --check` passed. Local voice-stock tests had 20 passes and one database skip. CI runs the disposable-Postgres consent case.

**Blockers / questions for Daivik:** PR review.

---

## 2026-12-20 05:05 IST · p97 Stock offer cutoff and feedback · Daivik’s Codex

**Branch / PR:** `p97-offer-claim-window` · tracked on #150.

**Done:** The stock response exposes the route’s minimum days to expiry for a new offer. Shop hides the offer action below that limit, keeps withdrawal available, and explains expiry or stock-sharing refusals in English and Hindi. Added API and Android boundary coverage and regenerated both clients.

**Not done / next step:** Verify the backend and Android workflows, then check an eligible batch, a claim-window batch, and withdrawal on the intended Shop build.

**Decisions:** None. The existing server offer policy remains the source of the cutoff.

**Gates:** Ruff, token check, client generation and `git diff --check` passed. The focused backend suite had 3 passes and 4 local database skips. CI runs the database and Android cases.

**Blockers / questions for Daivik:** PR review and the S24 stock-offer check.

---

## 2026-12-20 05:13 IST · p99 Backend UPI credit wording · Daivik’s Codex

**Branch / PR:** `p99-upi-credit-wording` · tracked on #150.

**Done:** The server parser accepts “paid to you,” excludes balance clauses from payment amounts, and requires the credited amounts to agree. Added synthetic cases for credit wording, suffix INR, balance text, conflicting amounts and outgoing payments.

**Not done / next step:** Review the PR and check the parser workflow on the approved release build.

**Decisions:** None. The server now follows the app’s credit-amount rules for these cases.

**Gates:** Ruff, `git diff --check` and all 156 local capture parser tests passed. Backend CI runs with disposable Postgres.

**Blockers / questions for Daivik:** PR review.

---

## 2026-12-20 05:09 IST · p98 Khata voice amount grouping · Daivik’s Codex

**Branch / PR:** `p98-khata-grouped-amounts` · tracked on #150.

**Done:** The Khata voice draft keeps Indian and Western digit groups together, including Hindi-script digits. It reads back the full amount for credit or repayment and asks again for malformed groups or fractional rupee amounts.

**Not done / next step:** Review the PR and verify on the intended Shop build by entering a grouped credit and repayment and checking the read-back.

**Decisions:** None. Voice drafts still represent whole rupees.

**Gates:** Ruff, the agent-rule tests and `git diff --check` passed. Backend CI runs with disposable Postgres.

**Blockers / questions for Daivik:** PR review.

---

## 2026-12-20 05:01 IST · p96 Auto counter late-transcript window · Daivik’s Codex

**Branch / PR:** `p96-counter-late-window` · tracked on #150.

**Done:** Shop Auto keeps a server-accepted payment in Waiting until 90 seconds from the original alert. A payment posted after reconnect uses the same deadline. The offline pairing and consent wait stay at 30 seconds, and a stale offline timer cannot expire a server-accepted card.

**Not done / next step:** Review the Android CI result and run the S24 payment-first case. Speech at 45 seconds should enter the existing server confirmation flow. A payment with no words should offer manual entry after 90 seconds.

**Decisions:** None. This follows the current server matching policy.

**Gates:** Token check and `git diff --check` passed. Added repository and reducer regression coverage. Full Android CI runs on the PR.

**Blockers / questions for Daivik:** PR review and the S24 smoke test.

---

## 2026-12-20 03:57 IST · p92 Preserve paise in WhatsApp order totals · Daivik’s Codex

**Branch / PR:** `p92-whatsapp-order-total` · linked on #150.

**Done:** The WhatsApp reorder text uses the shared rupee formatter. A ₹14.99 regression case caught the previous ₹14 output and passes with the fix.

**Not done / next step:** Review the PR. The separate bridge pacing and recipient-scoping findings are tracked on #150.

**Decisions:** None.

**Gates:** Ruff and `git diff --check` passed. Focused WhatsApp bridge and write suites: 11 passed, 2 database tests skipped locally. CI runs with disposable Postgres.

**Blockers / questions for Daivik:** PR approval.

---

## 2026-12-20 03:15 · p89 Spoken dozen quantities · Daivik's Codex

**Branch / PR:** `p89-stock-voice-dozens`.

**Done:** Voice stock intake uses its existing number vocabulary for explicit dozen counts in English, Hindi and Hinglish, including Devanagari nasal spelling variants. Decimal dozens produce a quantity only when they convert to whole packs within the allowed range. Invalid totals stay blank for the owner to correct.

**Not done / next step:** Review the PR and rehearse voice intake only if the pilot feature is enabled.

**Decisions:** None.

**Gates:** The initial regression cases and six follow-up cases reproduced the reported quantity errors. The focused intake and counter suites then had 178 passes and one database-dependent skip. Ruff and `git diff --check` passed.

**Blockers / questions for Daivik:** None for review.

## 2026-12-20 03:30 IST · p90 Autonomous WhatsApp write + history API · Parv's Antigravity

**Branch / PR:** `p90-whatsapp-write-history` · (PR opened next)

**Done:** Added opt-in autonomous WhatsApp stock writes (`WHATSAPP_WRITE_ENABLED=false` default) and shop-scoped history API:
- Migration `0016_whatsapp_activity.py` (RLS enabled, `anon`/`authenticated` revoked) storing shop-scoped drafts, edits, confirmations, cancellations, before/after lot quantities, and `StockReceipt` IDs with unique `(shop_id, message_id)` idempotency.
- `backend/app/api/whatsapp_write.py`: `POST /v1/inbound/whatsapp/action` (`ADD`, `EDIT`, `CONFIRM`/`YES`, `CANCEL`/`NO`, `HISTORY`) requiring a verified live `shop_owner` with exactly one assigned shop (no demo fallback), reusing `parse_stock_voice` and `receive_row` (never infers missing expiry dates). Authenticated `GET /v1/shops/{shop_id}/whatsapp-history` and `/{activity_id}` enforce `OWNER` scope so purchase cost stays private to the owning shop.
- `backend/app/api/whatsapp_inbound.py`: optional draft persistence hook when `WHATSAPP_WRITE_ENABLED=true` so forwarded bill photos from verified single-shop owners receive a confirmable draft code.
- `backend/app/api/whatsapp_help.py`: tightened stock-lookup regex so general how-to questions containing `"stock"` go to the help assistant.
- `whatsapp-bridge/inbound.mjs` & `index.mjs`: `WRITE_ENABLED=false` routing for action commands away from help.
- Focused tests: `backend/tests/test_whatsapp_write.py` + `whatsapp-bridge/inbound.test.mjs`.

**Not done / next step:** Shop app Android UI screen consuming `GET /v1/shops/{shop_id}/whatsapp-history` (stacked PR); CI DB tests run on disposable Postgres 17. Keep `WHATSAPP_WRITE_ENABLED=false` until approved for live use.

**Decisions:** ADR p90 added to `docs/DECISIONS.md`.

**Gates:** `ruff check` ✓ · `pytest -m "not db"` 4/4 ✓ · `node --test` 9/9 ✓ · Android UI pending stacked PR.

**Blockers / questions for Daivik:** Review PR and confirm migration `0016` + flag rollout timing.

---

## 2026-12-20 05:00 IST · p86 Stock tab, add-stock and settings fixes from the phone test · Claude Code (thread)

**Branch / PR:** `p86-stock-intake-fixes`.

**Done:**
- Stock tab shows all 31 items at Sri Sai: the seed gives Sri Sai 19 more opening lots (the 13 live extras and the 6 core items it lacked), all dated past the 90-day horizon, with slow paces so each reads "sells in time". Agent story, demo tests and evals unchanged (692 backend tests pass; only lot and batch counts moved, 24 → 43).
- Stock tab re-reads the shelf every time it is shown or the app resumes, and on pull-down; before, it only re-read on start-up or a live event, so a missed event left the saved copy on screen.
- Add stock: tapping the pack search folds the voice and photo cards away, so the search box and results stay above the keyboard (inset counted once).
- Voice, bill-photo and typed stock rows say in plain words what is wrong under each field ("Printed MRP ₹22 doesn't match Bread 400 g (₹40)…") instead of API field names; an MRP the note or bill didn't give is filled from the pack. The server's MRP rule is unchanged.
- Settings › Catalogue (the design component sheet) shows only in debug builds, in both apps.

**Not done / next step:** Azure redeploy from main + demo reset (seed), then an APK rebuild with `-Pstockbridge.azureUrl` and `adb install -r` (app fixes).

**Blockers / questions for Daivik:** merge OK.

## 2026-12-20 04:17 IST · p95 WhatsApp bill-photo net costs · Daivik’s Codex

**Branch / PR:** `p95-whatsapp-zero-net-cost` · linked on #150 (B1).

**Done:** WhatsApp bill-photo drafts show a zero net cost for fully discounted rows. The list cost is used when net cost is missing. Regression cases cover zero, missing and fractional rupee costs.

**Not done / next step:** Review the PR. The WhatsApp write draft and the extraction retry policy are tracked separately on #150.

**Decisions:** None.

**Gates:** Ruff and `git diff --check` passed. Focused WhatsApp tests had 20 passes and two local database skips. The full database suite runs in CI on disposable Postgres.

**Blockers / questions for Daivik:** PR approval.

---

## 2026-12-20 03:12 · p88 Shop bill-photo OCR offload · Daivik's Codex

**Branch / PR:** `p88-stock-ocr-offload`.

**Done:** Shop bill-photo extraction runs on a worker thread so the API can keep handling counter and readiness requests while vision and OCR run. The regression test failed on the previous endpoint and passed after the fix.

**Not done / next step:** Review the PR and keep bill-photo stock intake opt-in for rehearsal.

**Decisions:** None.

**Gates:** Ruff and `git diff --check` passed. Focused bill-photo and inbound tests had 15 passes and one database-dependent skip. Backend CI runs with disposable Postgres.

**Blockers / questions for Daivik:** None for review.

## 2026-12-20 03:30 IST · p90 Autonomous WhatsApp write + history API · Parv's Antigravity

**Branch / PR:** `p90-whatsapp-write-history` · (PR opened next)

**Done:** Added opt-in autonomous WhatsApp stock writes (`WHATSAPP_WRITE_ENABLED=false` default) and shop-scoped history API:
- Migration `0016_whatsapp_activity.py` (RLS enabled, `anon`/`authenticated` revoked) storing shop-scoped drafts, edits, confirmations, cancellations, before/after lot quantities, and `StockReceipt` IDs with unique `(shop_id, message_id)` idempotency.
- `backend/app/api/whatsapp_write.py`: `POST /v1/inbound/whatsapp/action` (`ADD`, `EDIT`, `CONFIRM`/`YES`, `CANCEL`/`NO`, `HISTORY`) requiring a verified live `shop_owner` with exactly one assigned shop (no demo fallback), reusing `parse_stock_voice` and `receive_row` (never infers missing expiry dates). Authenticated `GET /v1/shops/{shop_id}/whatsapp-history` and `/{activity_id}` enforce `OWNER` scope so purchase cost stays private to the owning shop.
- `backend/app/api/whatsapp_inbound.py`: optional draft persistence hook when `WHATSAPP_WRITE_ENABLED=true` so forwarded bill photos from verified single-shop owners receive a confirmable draft code.
- `backend/app/api/whatsapp_help.py`: tightened stock-lookup regex so general how-to questions containing `"stock"` go to the help assistant.
- `whatsapp-bridge/inbound.mjs` & `index.mjs`: `WRITE_ENABLED=false` routing for action commands away from help.
- Focused tests: `backend/tests/test_whatsapp_write.py` + `whatsapp-bridge/inbound.test.mjs`.

**Not done / next step:** Shop app Android UI screen consuming `GET /v1/shops/{shop_id}/whatsapp-history` (stacked PR); CI DB tests run on disposable Postgres 17. Keep `WHATSAPP_WRITE_ENABLED=false` until approved for live use.

**Decisions:** ADR p90 added to `docs/DECISIONS.md`.

**Gates:** `ruff check` ✓ · `pytest -m "not db"` 4/4 ✓ · `node --test` 9/9 ✓ · Android UI pending stacked PR.

**Blockers / questions for Daivik:** Review PR and confirm migration `0016` + flag rollout timing.

---

## 2026-12-20 02:31 · p86 Sunday presubmit repair · Daivik's Codex

**Branch / PR:** `p86-sunday-presubmit`.

**Done:** `scripts/presubmit-check.sh` sends the demo phone in the API's international format and generates a UUIDv4 reset key, matching `scripts/demo-reset.sh`.

**Not done / next step:** After review, run the read-only check from the release laptop. Use `--reset` only when the release operator approves a live reseed.

**Decisions:** None.

**Gates:** `bash -n`, `git diff --check` and a local stubbed CLI test passed. The stub reproduced both original failures, checked that the normal run sends no reset, accepted two distinct UUIDv4 reset keys, and confirmed that HTTP 422 fails the check.

**Blockers / questions for Daivik:** The script fix is ready for review. Live reset verification is with the release operator.

## 2026-12-20 03:30 IST · p90 Autonomous WhatsApp write + history API · Parv's Antigravity

**Branch / PR:** `p90-whatsapp-write-history` · (PR opened next)

**Done:** Added opt-in autonomous WhatsApp stock writes (`WHATSAPP_WRITE_ENABLED=false` default) and shop-scoped history API:
- Migration `0016_whatsapp_activity.py` (RLS enabled, `anon`/`authenticated` revoked) storing shop-scoped drafts, edits, confirmations, cancellations, before/after lot quantities, and `StockReceipt` IDs with unique `(shop_id, message_id)` idempotency.
- `backend/app/api/whatsapp_write.py`: `POST /v1/inbound/whatsapp/action` (`ADD`, `EDIT`, `CONFIRM`/`YES`, `CANCEL`/`NO`, `HISTORY`) requiring a verified live `shop_owner` with exactly one assigned shop (no demo fallback), reusing `parse_stock_voice` and `receive_row` (never infers missing expiry dates). Authenticated `GET /v1/shops/{shop_id}/whatsapp-history` and `/{activity_id}` enforce `OWNER` scope so purchase cost stays private to the owning shop.
- `backend/app/api/whatsapp_inbound.py`: optional draft persistence hook when `WHATSAPP_WRITE_ENABLED=true` so forwarded bill photos from verified single-shop owners receive a confirmable draft code.
- `backend/app/api/whatsapp_help.py`: tightened stock-lookup regex so general how-to questions containing `"stock"` go to the help assistant.
- `whatsapp-bridge/inbound.mjs` & `index.mjs`: `WRITE_ENABLED=false` routing for action commands away from help.
- Focused tests: `backend/tests/test_whatsapp_write.py` + `whatsapp-bridge/inbound.test.mjs`.

**Not done / next step:** Shop app Android UI screen consuming `GET /v1/shops/{shop_id}/whatsapp-history` (stacked PR); CI DB tests run on disposable Postgres 17. Keep `WHATSAPP_WRITE_ENABLED=false` until approved for live use.

**Decisions:** ADR p90 added to `docs/DECISIONS.md`.

**Gates:** `ruff check` ✓ · `pytest -m "not db"` 4/4 ✓ · `node --test` 9/9 ✓ · Android UI pending stacked PR.

**Blockers / questions for Daivik:** Review PR and confirm migration `0016` + flag rollout timing.

---

## 2026-12-20 04:01 IST · p93 WhatsApp bridge pacing · Daivik’s Codex

**Branch / PR:** `p93-whatsapp-pacing` · linked on #150.

**Done:** The shared bridge pacer reserves slots for sends that fit the existing wait limit. Duplicate or empty text replies skip pacing. A regression test verifies that rejecting a send preserves the next available slot.

**Not done / next step:** Review the PR. The tenant recipient policy is tracked separately under B2 in #150.

**Decisions:** None.

**Gates:** All 10 bridge tests passed. `node --check index.mjs` and `git diff --check` passed. No live bridge test was run.

**Blockers / questions for Daivik:** PR approval.

---

## 2026-12-20 04:17 IST · p95 WhatsApp bill-photo net costs · Daivik’s Codex

**Branch / PR:** `p95-whatsapp-zero-net-cost` · linked on #150 (B1).

**Done:** WhatsApp bill-photo drafts show a zero net cost for fully discounted rows. The list cost is used when net cost is missing. Regression cases cover zero, missing and fractional rupee costs.

**Not done / next step:** Review the PR. The WhatsApp write draft and the extraction retry policy are tracked separately on #150.

**Decisions:** None.

**Gates:** Ruff and `git diff --check` passed. Focused WhatsApp tests had 20 passes and two local database skips. The full database suite runs in CI on disposable Postgres.

**Blockers / questions for Daivik:** PR approval.

---

## 2026-12-20 04:13 IST · p94 Android share attachment reads · Daivik’s Codex

**Branch / PR:** `p94-android-share-io` · #160 · C1 on #150.

**Done:** Shop validates shared files on the IO dispatcher. The activity ViewModel retains the work across rotation and cancels a superseded share. The English and Hindi banners describe how to continue with manual entry. Added a regression test for the attachment read thread.

**Not done / next step:** Verify WhatsApp image and audio shares on the S24. Share a photo during cold launch and a voice note while the app is open, then confirm the correct banner appears in Add stock. Rotate the phone during an attachment read.

**Decisions:** None.

**Gates:** Token check, string resource validation and `git diff --check` passed. [Android CI](https://github.com/DaivikChawla/stockbridge-app/actions/runs/50549496201/job/155975152666) passed formatting, lint, unit tests and the debug build. The S24 check is pending.

**Blockers / questions for Daivik:** S24 access for the device check.

---

## 2026-12-20 03:30 IST · p90 Autonomous WhatsApp write + history API · Parv's Antigravity

**Branch / PR:** `p90-whatsapp-write-history` · (PR opened next)

**Done:** Added opt-in autonomous WhatsApp stock writes (`WHATSAPP_WRITE_ENABLED=false` default) and shop-scoped history API:
- Migration `0016_whatsapp_activity.py` (RLS enabled, `anon`/`authenticated` revoked) storing shop-scoped drafts, edits, confirmations, cancellations, before/after lot quantities, and `StockReceipt` IDs with unique `(shop_id, message_id)` idempotency.
- `backend/app/api/whatsapp_write.py`: `POST /v1/inbound/whatsapp/action` (`ADD`, `EDIT`, `CONFIRM`/`YES`, `CANCEL`/`NO`, `HISTORY`) requiring a verified live `shop_owner` with exactly one assigned shop (no demo fallback), reusing `parse_stock_voice` and `receive_row` (never infers missing expiry dates). Authenticated `GET /v1/shops/{shop_id}/whatsapp-history` and `/{activity_id}` enforce `OWNER` scope so purchase cost stays private to the owning shop.
- `backend/app/api/whatsapp_inbound.py`: optional draft persistence hook when `WHATSAPP_WRITE_ENABLED=true` so forwarded bill photos from verified single-shop owners receive a confirmable draft code.
- `backend/app/api/whatsapp_help.py`: tightened stock-lookup regex so general how-to questions containing `"stock"` go to the help assistant.
- `whatsapp-bridge/inbound.mjs` & `index.mjs`: `WRITE_ENABLED=false` routing for action commands away from help.
- Focused tests: `backend/tests/test_whatsapp_write.py` + `whatsapp-bridge/inbound.test.mjs`.

**Not done / next step:** Shop app Android UI screen consuming `GET /v1/shops/{shop_id}/whatsapp-history` (stacked PR); CI DB tests run on disposable Postgres 17. Keep `WHATSAPP_WRITE_ENABLED=false` until approved for live use.

**Decisions:** ADR p90 added to `docs/DECISIONS.md`.

**Gates:** `ruff check` ✓ · `pytest -m "not db"` 4/4 ✓ · `node --test` 9/9 ✓ · Android UI pending stacked PR.

**Blockers / questions for Daivik:** Review PR and confirm migration `0016` + flag rollout timing.

---

## 2026-12-20 01:30 IST · p85 Azure keep-alive ping · Claude Code (thread)

**Branch / PR:** `p85-azure-keepalive`.

**Done:** `.github/workflows/keepalive.yml` opens `/v1/healthz` every 5 minutes (retries 3 times, fails if no 200) and prints `/v1/readyz` as a warning only. No secrets, read-only permissions. Also runs by hand (workflow_dispatch).

**Not done / next step:** Always On in the App Service settings is still the sure fix (docs/DEPLOY.md sets it on B1); check it is on.

**Blockers / questions for Daivik:** none.

---

## 2026-12-20 · p85 WhatsApp help and shop stock · Parv Dua

**Branch / PR:** `p85-whatsapp-helpbot` · #148.

**Done:** Added opt-in WhatsApp text help with provider fallback and read-only stock lookup for an active owner with exactly one current shop scope. The bridge accepts only allow-listed direct messages and the API requires its bearer token. Generated API clients and added tests.

**Not done / next step:** Configure both feature flags and the help model, then test on the linked spare SIM.

**Decisions:** ADR p85 in `docs/DECISIONS.md`.

**Gates:** Ruff, focused backend tests with disposable Postgres, and bridge tests. No Android build run.

**Blockers / questions for Daivik:** Multi-shop owners need a selection flow before stock lookup.

---

## 2026-12-20 00:58 IST · p84 Optional bill-photo vision provider · Parv Dua

**Branch / PR:** `p84-bill-vision-provider`.

**Done:** Added a bill-photo-only vision provider and local catalogue matching after transcription. Parse labeled values deterministically so unlabeled prices stay blank and month-only expiry stays partial. Keep the existing OCR fallback when vision fails.

**Not done / next step:** After approval, configure both bill-photo process settings on the main deployment and run a synthetic WhatsApp smoke test. The handwritten sample still needs manual completion of the quantities and prices. WhatsApp replies remain summaries.

**Decisions:** ADR p84 in `docs/DECISIONS.md`.

**Gates:** Ruff and focused bill-photo/WhatsApp tests passed. Live local extractor checks used the synthetic printed invoice and the cropped handwritten test. The printed fixture returned all three lines with expected quantities, costs, prices, and batch fields. The handwritten test returned three rows with uncertain numbers blank. No Android or web changes.

**Blockers / questions for Daivik:** Deployment and production credential configuration need approval.

---

## 2026-12-19 23:55 IST · p83 Bill-photo OCR fallback when vision API returns 503 · Parv's Antigravity

**Branch / PR:** `p83-bill-ocr-fallback`, PR #144, synced with `main` (`e3d005c`).

**Done:**
- `backend/Dockerfile`: added `tesseract-ocr` (no extra API keys needed).
- `backend/capture/bill_photo.py`: added in-memory `ocr_image_bytes()` (Pillow grayscale + upscale + `tesseract stdin stdout --psm 4`, zero temp files) and `extract_invoice_from_ocr_text()` (sends OCR text to the working text LLM first, falling back to deterministic `parse_invoice_text()`). `extract_invoice_with_vision()` now tries direct vision first, then automatically falls back to OCR + text extraction whenever direct vision is unavailable (e.g., upstream HTTP 503).
- `backend/tests/test_bill_photo.py`: added `test_vision_outage_falls_back_to_in_memory_ocr`.

**Not done / next step:** merge after CI passes, rebuild/push/deploy Azure image, and smoke test `synthetic_invoice.png` end-to-end against `POST /v1/inbound/whatsapp/bill`.

**Decisions:** ADR p83 in `docs/DECISIONS.md`.

**Gates:** backend `ruff` ✓ · `pytest tests/test_bill_photo.py tests/test_whatsapp_inbound.py -m "not db"` ✓. After syncing main, 12 focused tests passed and Tesseract read the synthetic invoice into three draft rows with vision disabled. Zero migrations or API contract changes.

---

## 2026-12-19 23:52 IST · p83 Auto counter Clear session + realigned Mismatch/Saved buttons · Amogh Anand (Antigravity)

**Branch / PR:** `p83-auto-clear-session-buttons`, based on `origin/main` (`d2908b4`).

**Done:**
- `android/feature/counter/.../CounterState.kt` & `CounterRepository.kt` & `CounterViewModel.kt`: added `hasSessionContent`, `CounterEvent.SessionCleared`, and `clearSession()` so Auto mode can reset the active bill, heard words, partial text, error banner, and swipe-deck history (`recentCards`) in one tap (cancelling any pending unsent undo and clearing open unbilled lines on the server via `/edit`, while preserving unverified payment alerts, Manual handoffs, and saved Bills).
- `android/feature/counter/.../CounterScreen.kt` & `strings.xml` (en + hi): added the `Clear session` (`सेशन साफ़ करें`) outlined button in Auto `ListenLine` whenever `hasSessionContent` is true; realigned `Mismatch` (`Fix this bill` full-width primary above equal-width/equal-height `Switch to Manual` and `Next customer`, stacking cleanly at large font scale) and aligned `Saved` (`Edit items` and `Next customer`) in an equal-width paired row.
- Added unit and UI tests in `CounterReducerTest.kt`, `CounterRepositoryTest.kt`, and `CounterOutcomesTest.kt`.

**Not done / next step:** rebuild `app-shop-demo.apk` from `main` with the original demo signing key and verify on device.

**Decisions:** none (UI layout alignment and demo-friendly Auto session reset; zero API/schema changes).

**Gates:** `spotlessCheck` ✓ · `:feature:counter:testDebugUnitTest` ✓ · `:feature:counter:lint` ✓.

**Blockers / questions for Daivik:** none.

---

## 2026-12-19 23:35 IST · p82 Opt-in inbound WhatsApp bill-photo draft reply · Parv's Antigravity

**Branch / PR:** `p82-whatsapp-inbound-bill`, based on `origin/main` (`8539f04`).

**Done:**
- Backend (`backend/app/api/whatsapp_inbound.py`): added `POST /v1/inbound/whatsapp/bill` gated behind `WHATSAPP_INBOUND_ENABLED=false` (default off) and constant-time `WHATSAPP_BRIDGE_TOKEN` auth. Deduplicates `message_id` in memory, maps `sender_phone` via optional `WHATSAPP_INBOUND_SHOP_MAP` (or synthetic demo tenant first shop in `demo_mode`), decodes PNG/JPEG/WebP strictly in memory (`<= 5 MiB`), reuses `capture/bill_photo.py`'s vision extractor (`llm._post` handles reasoning-off flag), checks duplicate invoice hash in `audit_event`, and returns a concise WhatsApp draft summary reply. Writes zero stock, stores no images/phone numbers/raw bill text, never infers expiry, and leaves ordered quantity unconfirmed.
- Bridge (`whatsapp-bridge/inbound.mjs`, `inbound.test.mjs`, `index.mjs`): added opt-in `messages.upsert` image listener behind `INBOUND_ENABLED=false` + `BACKEND_API_URL`. Filters groups, broadcasts, `fromMe`, stale messages, non-images, and non-`ALLOW_TO` senders; supports LID `remoteJidAlt`; deduplicates `message.key.id`; downloads media in memory (`<= 5 MiB`); forwards to backend; replies with the same 2 s pacer.
- Contract regenerated (`openapi.json`, `ApiModels.kt`, `schema.d.ts`) and registered `POST /v1/inbound/whatsapp/bill` in `tests/test_idempotency.py` `NO_KEY`.

**Not done / next step:** merge if approved; test end-to-end with one synthetic invoice forwarded to the linked spare SIM before enabling `WHATSAPP_INBOUND_ENABLED=true` and `INBOUND_ENABLED=true`.

**Decisions:** ADR p82 in `docs/DECISIONS.md`.

**Gates:** backend `ruff` ✓ · `pytest tests/test_whatsapp_inbound.py tests/test_idempotency.py::test_every_write_endpoint_takes_the_key tests/test_bill_photo.py -m "not db"` ✓ · bridge `node --test` ✓. Zero schema migrations or APK rebuilds.

**Blockers / questions for Daivik:** none.

---

## 2026-12-19 22:58 IST · p74 Auto swipe-deck live refresh on sale events · Amogh Anand (Antigravity)

**Branch / PR:** `p74-deck-live-refresh` · #135 (rebased on `main`).

**Done:**
- `android/feature/counter/.../CounterRepository.kt`: `onEvent()` now refreshes both the active bill (`s.sale`) and archived swipe-deck cards (`s.recentCards`) on `SALE_SAVED`, `SALE_NEEDS_ANSWER`, and `SALE_UPDATED`, skipping echoed events whose `version <= held.version`. `refreshSale()` also cancels any pending 5 s undo timer whose bill changed version or left `needs_answer`, so a stale tap is never sent.
- `android/feature/counter/.../CounterRepositoryTest.kt`: added two unit tests (`aLiveSaleEventRefreshesAnArchivedBillInTheSwipeDeck` and `aLiveSaleUpdateCancelsAStalePendingUndoForThatBill`) covering version-echo skip, archived card update/settlement (matching Bills edits, reclaim, and `#131` paired splits), and stale undo cancellation.

**Not done / next step:** Rebuild the Shop APK from `main` with the original demo signing key so the fix is included on device (pairs cleanly with `#131` in either merge order).

**Decisions:** none (extends existing `SaleChanged` reducer behavior in `CounterState.kt` and `EventOut.version` rule in `ARCHITECTURE.md` §5.4).

**Gates:** `spotlessCheck` ✓ · `:feature:counter:testDebugUnitTest` ✓ · `:feature:counter:lint` ✓ · Android CI `build` ✓.

**Blockers / questions for Daivik:** none.

---

## 2026-12-19 19:55 · p70 Live demo catalogue: 31 items at real MRPs · Claude Code (thread)

**Branch / PR:** `p70-live-catalogue`, stacked on `p69-two-customer-split` (#131).

**Done:**
- 13 archived products go live in the demo catalogue at MRPs read from store listings on 19 Dec (`LIVE_EXTRAS`); the 18 fixed items keep the demo story's prices.
- `evals/catalogue_clash.py`: ties on the first of two payments drop from 45.9% to 30.8% (each item said alone) and 12.0% to 6.5% (one sentence per customer).
- Spoken names checked: no bare "tel" alias (so "parachute tel" is one item); `tests/test_live_catalogue.py`.
- Item counts in tests 18 → 31.

**Not done / next step:** a demo reset on Azure applies it (the seed replaces the demo distributor's rows). Today's MRPs for the 18 (`LIVE_MRP_PAISE`) wait until after the jury round: they move the demo story's numbers.

**Decisions:** none new beyond docs/catalogue-mrp.md.

**Gates:** backend tests ✓ · ruff ✓.

**Blockers / questions for Daivik:** none (merged after #131).

---

## 2026-12-19 19:10 · p69 Two customers, same-price items · Claude Code (thread)

**Branch / PR:** `p69-two-customer-split`, based on main. Replaces #128 (the stock filter), which Daivik said was the wrong idea.

**Done:**
- `capture/checksum.py`: ties become a `split` question (`_split`): one basket per way, said first on the left, at most 4. Any fitting window of whole utterances/clusters counts, not only the ones leaving fewest out.
- `app/capture_flow.py`: `pair_split` (the next payment shares the waiting baskets' items when the rest adds up exactly), `answer_split` (one tap settles this bill and its pair), baskets name their counter lines by id.
- `POST /v1/sales/{id}/answer` takes `item_id: basket:<n>` for a split; docs in schemas and openapi.
- Android: `Question.Kind.Split`, `baskets()` draws split baskets (answer `basket:<n>`); Bills shows them too; en/hi strings; `BasketsTest`.
- Tests: `tests/test_two_customers.py` (₹30 then ₹20 over five ₹10 items, either bill's tap, "do lays" + three ₹10 singles, bad answers), unit tests updated.
- Catalogue: main already has the 18-item real-MRP catalogue (migration 0011); nothing to change.

**Not done / next step:** Azure redeploy and APK rebuild (Amogh, issue #56) to make it live.

**Decisions:** ADR p69 in docs/DECISIONS.md.

**Gates:** backend 613 tests ✓ · ruff ✓ · contract ✓ · android by CI · web contract types only.

**Blockers / questions for Daivik:** close #128.

---

## 2026-12-19 22:50 IST · p81 Opt-in WhatsApp login OTP · Parv's Antigravity

**Branch / PR:** `p81-whatsapp-otp`, based on `origin/main` (`003ec3f`).

**Done:**
- Added opt-in `WHATSAPP_OTP_ENABLED` (default `false`) in `backend/app/config.py`, `backend/.env.example`, and `backend/app/api/auth.py` (works for both Shop and Delivery apps and the web dashboard with zero APK rebuilds and zero contract/schema changes).
- When `DEMO_MODE=true`, `WHATSAPP_OTP_ENABLED=true`, `WHATSAPP_DEMO_TO` is set, and the WhatsApp bridge is live, `POST /v1/auth/otp/request` sends a random 6-digit single-use code (5-min TTL, stored in memory as an HMAC-SHA256 digest, never logged) to `WHATSAPP_DEMO_TO` and returns `simulated=false, label="WhatsApp OTP"`.
- `POST /v1/auth/otp/verify` accepts the WhatsApp code (single-use) while keeping `DEMO_OTP` (`123456`) as a fallback in demo mode so the jury round can never lock anyone out if the laptop or tunnel drops.
- Added `backend/tests/test_whatsapp_otp.py` (3 tests: flag off stays simulated, flag on sends 6-digit single-use HMAC-stored code to `WHATSAPP_DEMO_TO`, expired code rejected and pruned).

**Not done / next step:** merge if approved, rebuild/push API image when ready to demo live WhatsApp OTP, and set `WHATSAPP_OTP_ENABLED=true` only after rehearsing. Keep it `false` for safe fallback.

**Decisions:** ADR p81 in `docs/DECISIONS.md`.

**Gates:** backend `ruff` ✓ · `pytest tests/test_whatsapp_otp.py` (3/3 passed) ✓ · `pytest tests/test_whatsapp_bridge.py -m "not db"` ✓. Zero API contract or schema changes.

**Blockers / questions for Daivik:** none.

---

## 2026-12-19 21:20 IST · p67 WhatsApp from a linked phone number · Claude Code (thread)

**Branch / PR:** `p67-whatsapp-bridge` · #129 (merged with `main`).

**Done:**
- `whatsapp-bridge/`: a small Node service (Baileys 7.1.1) that links one phone number by QR, like WhatsApp Web, and sends what the server asks on `POST /send`. Token required; it only writes to numbers on `ALLOW_TO`, one message every 2 s; never logs numbers or text. README has the laptop steps.
- Server: `BridgeWhatsAppSender` sends the agent's WhatsApp messages through it, after the transaction, as a background task that never raises. Unset or down: simulated as before. `WHATSAPP_ASK_ALL` sends every agent question on WhatsApp too; `WHATSAPP_DEMO_TO` sends owners' messages to one team phone; `WHATSAPP_ORDER_TO` gets a copy of each order a shop sends.
- Risk, stated in the README: unofficial library, against WhatsApp's terms, the number can be banned. Use a spare SIM.

**Not done / next step:** set `ALLOW_TO` in local `auth/.bridge.env` (never committed), open a tunnel, set the env vars on Azure, and redeploy. The day book's "WhatsApp is simulated" note doesn't yet change when the bridge is on.

**Decisions:** none recorded as an ADR; demo switches only (default off).

**Gates:** backend Ruff ✓, pytest on local Postgres 16 (new tests in test_whatsapp_bridge.py and test_messages_api.py) · bridge `npm test` ✓ (3/3).

**Blockers / questions for Daivik:** spare SIM only; keep off unless rehearsed.

---

## 2026-12-19 20:25 IST · p80 WhatsApp voice and media Share/Open-in stock intake · Parv's Antigravity

**Branch / PR:** `p80-whatsapp-share-stock-intake`, stacked on PR `#137` (`p75-manual-stock-intake`).

**Done:**
- Verified PR `#129` (`p67-whatsapp-bridge`) directly in `whatsapp-bridge/index.mjs` (lines 75–76): it is **outbound-only** (`GET /status`, `POST /send`), with no `messages.upsert` or inbound webhook handler. Left `#129` untouched and disabled on the live demo.
- Added Android `ACTION_SEND` Share/Open-in intent filters for `image/*` and `audio/*` in `android/app-shop/src/main/AndroidManifest.xml`, wired through `MainActivity.kt` and `ShopApp.kt` (owner-only routing via `ShopLinksViewModel.canReceiveSharedIntake()`; never bypasses onboarding or exposes shares to helpers).
- Added `SharedIntakeAttachment.kt` (pure MIME validation incl. WhatsApp `audio/ogg; codecs=opus`, 5 MiB image / 10 MiB audio limits, SHA-256 dedupe key), `SharedIntakeStore.kt` (in-memory only, bounded stream read, session dedupe set, never writes to disk or logs contents/sender IDs), `SharedIntakeBanner.kt` (with duplicate-share warning and English/Hindi strings in `stock_shared_intake.xml`), and a minimal hook in `StockIntakeScreen.kt`.
- Added `SharedIntakeAttachmentTest.kt` (3 tests covering image/OGG audio acceptance, unsupported/empty/oversized rejection, and SHA-256 dedupe key stability).

**Not done / next step:** merge after `#137`, `#138`, `#139`, `#140`. For any future **automated inbound** WhatsApp pilot, coordinate separately with Daivik (spare SIM only, verified sender-to-shop binding, server-side message-ID dedupe, and explicit in-app confirmation before any stock write).

**Decisions:** ADR p80 in `docs/DECISIONS.md`.

**Gates:** Android `:spotlessCheck` ✓ · `:feature:stock:testDebugUnitTest` (`SharedIntakeAttachmentTest`: 3/3 passed) ✓ · `:feature:stock:lintDebug` (0 errors) ✓ · `:app-shop:lintDebug` (0 errors) ✓ · `:app-shop:assembleDebug` ✓ (`--max-workers=1 --no-parallel`). Zero backend/API contract changes.

**Blockers / questions for Daivik:** none (automated inbound bridge stays disabled on live demo).

---

## 2026-12-19 20:15 IST · p79 Purchase bill photo stock intake · Parv's Antigravity

**Branch / PR:** `p79-bill-photo-stock-intake`, stacked on PR `#137` (`p75-manual-stock-intake`).

**Done:**
- Backend parser (`backend/capture/bill_photo.py`): extracts invoice headers (`invoice_ref`, `invoice_date`, `supplier_name`) and line items keeping `ordered_qty`, `mrp_paise`, gross `purchase_cost_paise`, `discount_pct` / `discount_paise`, computed `net_cost_paise`, `batch_code`, and `expiry_on` / `expiry_hint` distinct. Never infers expiry dates or treats ordered quantity as received. Includes pack-date snippet parser, PNG/JPEG/WebP magic-byte + 5 MiB limit validator, per-shop salted SHA-256 invoice reference hash, and optional in-memory OpenAI-compatible vision extraction with safe fallback.
- Backend API (`backend/app/api/stock_intake_bill_photo.py`): `GET /bill-photo`, read-only `POST /bill-photo/parse`, `/bill-photo/pack-date`, `/bill-photo/image`, and idempotent `POST /bill-photo/record-invoice` (stores only salted invoice hash in `audit_event`, zero schema migration). Behind `BILL_PHOTO_STOCK_INTAKE_ENABLED=false` (plus `MANUAL_STOCK_INTAKE_ENABLED=true`). Regenerated `openapi.json`, `ApiModels.kt`, and `schema.d.ts`. Marked read-only parse endpoints in `tests/test_idempotency.py` `NO_KEY`.
- Synthetic invoice fixture (`backend/tests/fixtures/synthetic_invoice.png`), backend tests (`backend/tests/test_bill_photo.py`, 6 pure + Postgres API test).
- Android Shop app (`android/feature/stock/`): `StockBillPhotoApi`, `BillPhotoDraftRow`, `StockBillPhotoViewModel`, `StockBillPhotoSection`, English/Hindi string resources, minimal hook in `StockIntakeScreen.kt`, and `StockBillPhotoDraftTest.kt` (3 tests).

**Not done / next step:** merge after `#137`, `#138`, `#139`. Keep flags off for Sunday.

**Decisions:** ADR p79 in `docs/DECISIONS.md`.

**Gates:** backend ruff ✓ · `pytest tests/test_bill_photo.py -m "not db"` (6/6 passed) ✓ · `test_every_write_endpoint_takes_the_key` ✓ · CI backend `test` + `contract` + `image` + `agent-run` ✓ · Android `:spotlessCheck` ✓ · `:feature:stock:testDebugUnitTest` (`StockBillPhotoDraftTest`: 3/3 passed) ✓ · `:feature:stock:lintDebug` (0 errors) ✓ (`--max-workers=1 --no-parallel`).

**Blockers / questions for Daivik:** keep flags off for Sunday unless rehearsed.

---

## 2026-12-19 20:05 IST · p78 In-app voice note stock intake · Parv's Antigravity

**Branch / PR:** `p78-voice-stock-intake`, stacked on PR `#137` (`p75-manual-stock-intake`).

**Done:**
- Backend pure parser (`backend/capture/stock_voice.py`): parses Hindi, English, and mixed inventory phrases into editable draft rows (catalogue alias matching with candidate lists for ambiguous packs, packs/dozens/cases with explicit units-per-case, printed MRP kept separate from private purchase cost, batch code, exact or partial expiry hint). Merges comma-separated field clauses (`batch`, `MRP`, `cost`, `expiry`) onto the preceding row; never infers expiry from shelf life or guesses units per case.
- Backend endpoints (`backend/app/api/stock_intake_voice.py`): `GET /v1/shops/{shop_id}/stock-intake/voice` and `POST /v1/shops/{shop_id}/stock-intake/voice/parse`, gated behind `VOICE_STOCK_INTAKE_ENABLED` (default `false`) + `MANUAL_STOCK_INTAKE_ENABLED` + owner scope + live `microphone` consent. Parsing writes zero stock, touches zero Counter/UPI state, stores no audio, and logs no transcripts. Regenerated `backend/openapi.json`, `ApiModels.kt`, and `web/src/lib/api/schema.d.ts`.
- Android Shop app (`android/feature/stock/`): added `StockVoiceApi`, `VoiceDraftRow`, `StockVoiceViewModel`, `StockVoiceSection`, English/Hindi string resources, and a minimal hook inside `StockIntakeScreen.kt`. Mic starts only on explicit owner tap (reuses `HoldToTalkEngine` with `RECORD_AUDIO` prompt and disclosure). Each draft row is editable, removable, blocked until valid, and confirmed explicitly through `#137`'s atomic idempotent `POST /stock-intake`. Manual intake remains usable if voice is disabled or fails.
- Tests: `backend/tests/test_stock_voice.py` (8 pure tests + Postgres API test) and `android/feature/stock/.../StockVoiceDraftTest.kt` (3 tests).

**Not done / next step:** merge after `#137` and `#138`. For an approved pilot, set `MANUAL_STOCK_INTAKE_ENABLED=true` and `VOICE_STOCK_INTAKE_ENABLED=true`, rebuild the Shop APK, and verify live mic capture on a device.

**Decisions:** ADR p78 in `docs/DECISIONS.md`.

**Gates:** backend ruff ✓ · `pytest tests/test_stock_voice.py -m "not db"` (8 passed) ✓ · CI backend `test` + `contract` + `image` + `agent-run` ✓ · Android `:spotlessCheck` ✓ · `:feature:stock:testDebugUnitTest` (`StockVoiceDraftTest`: 3/3 passed) ✓ · `:feature:stock:lintDebug` (0 errors) ✓ · `:app-shop:assembleDebug` ✓ (`--max-workers=1 --no-parallel`).

**Blockers / questions for Daivik:** keep flags off for Sunday unless rehearsed.

---

## 2026-12-19 19:56 IST · p76 Excel stock intake · Parv Dua

**Branch / PR:** `p76-excel-stock-intake` · stacked on #137

**Done:** Add stock imports the first sheet of the Excel template into editable rows. Owners can use the manual fields to correct or remove rows and confirm the workbook together. A rejected row rolls back the whole write. The starter workbook is at `docs/field/stock-intake-template.xlsx`.

**Not done / next step:** Rebase onto main after #137 and regenerate clients if needed. Pilot with the updated API and Shop APK after the approved release. The existing stock intake flag defaults off.

**Decisions:** ADR p76. Import is a read-only preview. Confirmation uses the manual stock receipt and route write path. No new migration.

**Gates:** Ruff, five focused tests on local Postgres, API regeneration, Android format, Stock compilation and unit tests with one Gradle worker. Device file-picker run deferred. CI follow-up registers the workbook preview as read-only. All 18 focused intake, migration and idempotency checks passed.

**Blockers / questions for Daivik:** Review #137 first.

---

## 2026-12-19 19:46 IST · p75 Manual stock intake · Parv Dua

**Branch / PR:** `p75-manual-stock-intake` · #137

**Done:** Stock has a gated Add stock action for owners. Pick a catalogue pack, enter quantity, MRP, purchase cost, batch and expiry, then edit or confirm the draft. Confirmation adds units, records the receipt and refreshes stock. See `docs/screens/p75/` for the emulator flow.

**Not done / next step:** Before merging, align migration `0014` and regenerate API clients if #130 or another contract PR lands first. After approval, apply the migration and release the API and Shop APK from main. Enable `MANUAL_STOCK_INTAKE_ENABLED` only for the approved pilot.

**Decisions:** ADR p75. The shop’s purchase cost is private to its receipt. New packs are added to the shared catalogue by the distributor.

**Gates:** Ruff and the three intake tests passed on local Postgres. Android formatting, Stock lint and Stock unit tests passed, and the debug APK built with one Gradle worker. Emulator: changed the draft from 6 to 7 packs, checked zero receipts before confirmation, then verified a 7-pack lot and receipt. Full local suites were stopped to reduce CPU use. The CI follow-up checks the full schema against SQLModel and still requires RLS on every table. The focused migration and intake checks passed.

**Blockers / questions for Daivik:** Review the PR and coordinate the migration order with #130.

---

## 2026-12-19 19:30 · p73 Pack thumbnails for 13 live catalogue items · Parv's Antigravity

**Branch / PR:** `p73-live-pack-thumbnails`, based on `origin/main` (`9e573e4`). Not merged; merging waits for Daivik.

**Done:**
- Added 13 transparent `192×192` RGBA WebP pack thumbnails in `android/feature/counter/src/main/res/drawable-nodpi/` matching the existing 18 items' size and cutout style (Amul Butter, Amul Taaza, Mother Dairy Dahi, Aashirvaad Atta, Fortune Soyabean Oil, Tata Sampann Toor Dal, India Gate Basmati Rice, Everest Garam Masala, MDH Chana Masala, Haldiram's Bhujia, Parachute coconut oil, Vim bar, Harpic).
- Mapped all 13 IDs in `packPhoto()` (`Chits.kt`) so counter chits, manual entry, stock, offers, and reorder screens show pack photos across all 31 live catalogue items from `#132` (`p70-live-catalogue`).
- Added `PackPhotoTest.kt` verifying all 31 live catalogue IDs map to unique non-null drawable resources and unknown IDs return `null`.

**Not done / next step:** merge after `#132` (or independently — Android builds cleanly either way because IDs already exist as inactive items on `main`). Rebuild the Shop APK on Amogh's laptop with the original demo signing key so the new thumbnails appear on device.

**Decisions:** ADR p73 in `docs/DECISIONS.md`.

**Gates:** Android `:spotlessCheck` ✓ · `:feature:counter:lintDebug` ✓ · `:feature:counter:testDebugUnitTest` (incl. `PackPhotoTest`) ✓ · `:app-shop:assembleDebug` ✓.

**Blockers / questions for Daivik:** merge PR after review.

---

## 2026-12-19 19:16 IST · p72 Jury deck exports · Parv Dua

**Branch / PR:** `p72-jury-deck-artifacts` · #134

**Done:** Rebuilt `docs/submission/stockbridge-deck.pdf` and `docs/submission/stockbridge-deck.pptx` from the 14-slide jury deck source merged in #124. Updated the deck count and links-slide references.

**Not done / next step:** After Daivik merges, publish the PDF from main to the team Drive and the links site on the approved laptop.

**Decisions:** None.

**Gates:** Deck build passed. Visually checked all 14 PDF pages and all 14 PPTX slides rendered in LibreOffice Impress. Verified searchable PDF text, five clickable links on page 13, and slide images, alt text and notes in the PPTX. `bash -n scripts/set-youtube-link.sh` passed.

**Blockers / questions for Daivik:** Review and merge the deck exports before publishing.

---

## 2026-12-19 08:20 · p65 Scheme check page on the dashboard · Claude Code (thread)

**Branch / PR:** `p65-scheme-check`, based on main. Not merged; merging waits for Daivik.

**Done:**
- New page `/scheme` ("Scheme check", under More): pick a shop, an item and a salesman's offer ("buy 12, get 1 free", how many times, shelf life of the new stock). It says take it, take it and share it on the van, skip it, or can't tell yet.
- It reads each shop's own counter sales and stock from the route twin, keeps the agent's own margin before expiry (`policy.min_sell_days`) and gives moved stock `policy.lead_days` less time. When one shop can't sell the extra in time, it lists room at the other sharing shops, most first, and says how many times the scheme fits. Values at MRP. Nothing is ordered or moved from the page.
- Logic in `web/src/lib/scheme.ts`, tests in `scheme.test.ts`; copy in en and hi.

**Not done / next step:** redeploy Vercel to show it. No backend change.

**Decisions:** none.

**Gates:** web lint ✓ typecheck ✓ 78 tests ✓ build ✓ (`/scheme` static).

**Blockers / questions for Daivik:** merge the PR.

---

## 2026-12-19 11:30 · p68 Owner offers a batch to other shops · Claude Code (thread)

**Branch / PR:** `p68-owner-offer`, based on main. Not merged; merging waits for Daivik.

**Done:**
- Shop app, item screen: the owner gets "Offer N to other shops" under each batch with free units, and "Take the offer back" once offered. Helpers don't see it.
- `POST /v1/shops/{shop_id}/lots/{lot_id}/offer {qty}` (owner only, shop must share stock, 0 withdraws). Stored as shop memory kind `offer` until the lot expires; `offered_qty` on the stock view. The memory list hides offers, so older apps never see a kind they don't know.
- Agent: `with_offers` adds the owner's units to the at-risk list on its next run (a lot already at risk keeps the larger of the two; never more than is free; not within the claim window). Other owners still say yes or no, and this owner still confirms the give.
- Migration 0015 (renumbered from 0013 to follow main's 0014) widens the memory kind check. Before it runs, an offer answers 409 `not_available` and everything else works (tested).

**Not done / next step:** run `alembic upgrade head` on Supabase, redeploy Azure, rebuild the shop APK with the original key. Without the APK rebuild the button doesn't exist; without the migration the button says it isn't switched on yet. The demo path is unchanged either way.

**Decisions:** none recorded as an ADR.

**Gates:** backend Ruff ✓, pytest 613 passed on local Postgres 16 (tests/test_owner_offer.py) · API clients regenerated · web typecheck ✓ · Android not built here (no SDK): CI on this PR.

**Blockers / questions for Daivik:** merge the PR.

## 2026-12-19 20:30 · p71 Speaker labels split two customers (Sarvam diarization) · Claude Code (thread)

**Branch / PR:** `p71-speaker-split`, based on main. Not merged; merging waits for Daivik.

**Done:**
- `SARVAM_DIARIZATION=true` asks Sarvam's realtime socket for speaker labels (`with_diarization`). A final with two voices becomes one `transcript.final` per voice (`-s0`, `-s1`), so the checksum's utterance grouping keeps two customers apart even when they speak without a pause.
- Off by default; a final without labels is one utterance, as before.
- Tests: `test_two_voices_in_one_breath_are_two_customers_with_speaker_labels` (on: the first voice's Lay's + Kurkure make Rs 20, one confirm; off: three pairs make Rs 20, no single reading); Sarvam client query and turn grouping.

**Why Sarvam:** it already runs our Hindi/Hinglish streaming and has diarization on the same socket. ElevenLabs' realtime Scribe and AssemblyAI's streaming also label speakers, but each is a new vendor and AssemblyAI's streaming languages didn't show Hindi.

**Not done / next step:** Sarvam's realtime page describes diarized `words` on `transcript.final`, but its connection-parameter table lists `with_diarization` only for batch. If the socket refuses the parameter, the proxy reopens it without (tested); if it ignores it, words come without speakers and nothing changes. Turn it on only after a try with a live key on real counter audio (Sarvam's docs don't say whether speaker ids stay the same across utterances, so we only split within one utterance). Short phrases ("do lays") give a diarizer little to go on.

**Gates:** backend tests ✓ · ruff ✓.

**Blockers / questions for Daivik:** merge OK; whether to turn it on for Sunday (needs a Sarvam key and a test).

---


---

## 2026-12-18 21:50 · p64 Same shops, different rules: backtest baselines · Claude Code (thread)

**Branch / PR:** `p64-backtest-baselines`, based on main. Not merged; merging waits for Daivik.

**Done:**
- `evals/backtest.py --compare` replays the same simulated route under five rules: no agent, a simple rule (send each expiring lot to the route's fastest seller of that item, both owners asked), Stockbridge without memory, Stockbridge, and an ideal case where every owner says yes. Idea taken from another finalist's proof page; ours runs on our own worlds.
- Results (synthetic): 40-shop route, 90 days, 5 seeds: expired ₹3,247 / 191 / 139 / **116** / 111. Calibrated world, one 34-shop route, 365 days, 3 seeds: ₹5.37 lakh / 46,962 / 30,676 / **34,513** / 27,700; Stockbridge saves ₹52,989 more than the simple rule. Saved to `evals/results/backtest_compare*.json`; REPORT.md has both tables and a plain reading, including that memory of a no gets no credit in the simulation (simulated owners never mind a repeat ask) and costs ₹3,837 of stock in the calibrated run.
- `evals/report.py` `compare_section`; test `test_compare_runs_every_policy_on_the_same_world`; evals README commands.

**Not done / next step:** the dashboard's evals page doesn't show the comparison yet (REPORT.md only; `evals.json` changed only in its timestamp). No redeploy needed.

**Decisions:** none.

**Gates:** backend Ruff ✓, pytest 307 passed (17 Postgres tests error here without a database, same on main; CI runs them) · web/android untouched.

## 2026-12-18 20:40 · p63 Savings calculator page on the dashboard · Claude Code (thread)

**Branch / PR:** `p63-savings-page`, based on `b3bfdfa` (main). Not merged; merging waits for Daivik.

**Done:**
- New page `/savings` (More menu, Calculator icon): a distributor picks yearly sales, active shops, expiry share of sales and the share Stockbridge saves, and sees loss today, saving, our fee, net and how many times the fee it pays, plus the break-even share. Same maths as the deck's business slide (₹150 a shop a month; ₹15 Cr at 1.5% expiry breaks even at about 16% of the loss). Every figure carries the "Our estimate" tag.
- Under it, the calibrated simulation's own share saved (net saved over the expired value without Stockbridge) is read from the evals data with its Simulation tag, so the inputs can be compared with what we measured.
- `web/src/lib/savings.ts` holds the maths; `savings.test.ts` checks the deck example, the case that doesn't pay, and edge cases. All copy in en.json and hi.json.

**Not done / next step:** redeploy Vercel after merge so the jury can open the page. No screenshot (no browser here).

**Decisions:** none new; the fee and the vendor expiry range are the ones already in docs/MARKET.md.

**Gates:** web lint/typecheck/71 tests/build ✓ · backend untouched · Android untouched.

**Blockers / questions for Daivik:** merge the PR. PROGRESS.md will conflict with p62 (#124) at the top; whichever merges second needs a one-line rebase.

---

## 2026-12-18 21:00 · p62 Jury round deck: numbers slide and assumptions · Claude Code (thread)

**Branch / PR:** `p62-jury-deck`, based on `b3bfdfa`.

**Done:**
- Deck (`docs/submission/deck/deck.html`) is 14 slides for the 20 Dec online jury round.
  - New slide 2, "What we measured, and what we haven't yet": the before/after table (46 to 0 silent wrong bills; ₹24.9 lakh to ₹0.94 lakh expired; 6x the fee; 2.5x the fee in the low-expiry run; stock-outs −17%), the 4 owner conversations as reported by the team, and what is not measured yet. Every figure is from `backend/evals/results/REPORT.md` and labelled Synthetic.
  - New slide 14, "Every assumption, and how sure we are": each input marked Published, Vendor estimate, Our estimate, Indicative, Pending or Synthetic, including the simulation's limits.
  - Business model slide: adds the low-expiry result (2.5x the fee at 0.52% of sales).
  - Slides 2 to 12 renumbered to 3 to 13, with the "(slide N)" cross-references updated.
- Deck README updated to 14 slides.

**Not done / next step:** rebuild `stockbridge-deck.pdf` and `.pptx` (`docs/submission/deck/README.md`). They weren't rebuilt here because this machine has no browser for Playwright yet. Check all 14 pages.

**Decisions:** none.

**Gates:** docs only. PDF not rebuilt.

**Blockers / questions for Daivik:** merge the PR.

## 2026-12-16 21:45 · p55 Final polish: Auto counter fixes and phone speech default · Claude Code (thread)

**Branch / PR:** `p55-final-polish`, based on `e1865df` (main after #116). Not merged; merging waits for Daivik.

**Done:**
- **Phone speech is the default again (Daivik's call, 16 Dec):** `OnboardingStore.kt` and `ShopSettings.kt` default to `SpeechEngineChoice.Device`. Only an owner's pick in Settings is stored, so new installs and older installs where nobody picked start on the phone's own recognizer; an explicit Sarvam pick is kept. README, CHECKLIST fields 4 and 5, deck slide 7 text and ADR-005 say so.
- **Sarvam session dropped after a quiet minute:** Sarvam closes a realtime session after 60 s with no audio, and the phone sends only speech frames, so the first lull ended the socket and the phone fell back to its own recognizer for the rest of the session. `app/api/speech.py` now pings Sarvam after 20 s without audio (`speech/sarvam.py` `ping()`); test `test_a_quiet_counter_keeps_the_sarvam_session_open`. The ping message shape follows Sarvam's realtime docs; check it once with the real key.
- **Settings engine switch never fired:** in `CounterService.watchGates()` the hot-switch collector sat after a `collect` that never returns. Moved it before.
- **Cancel by naming an item again in one utterance:** "ek colgate aur dairy milk, colgate cancel" kept Colgate and removed Dairy Milk. `_rule_parse` now takes back the earlier mention of the named item (only the count said, if any), and the model's removal of an item already cancelled in that utterance no longer also removes it from earlier lines. Evals (`--no-llm --offline`) unchanged: 216/224, 46, 0.
- CHECKLIST field 4: no backticks in pasted answers.

- **F02 counter clip (16 Dec take):** cut from 1:33 to 45.5 s with ffmpeg (key moments at normal speed with sound, waits sped up and silent, audio denoised, payer's name masked on both UPI banners). Cut table in `video/FOOTAGE.md`. `F02_TRIM.b2` stays 0; `counterSoundFull` tightened to the spoken lines; Remotion's own Paid stamp now shows only over the stills, because the recording has the app's stamp. The cut file is not in git (team drive and the thread's attachment).
- Deck PDF rebuilt (slide 7: phone speech default, 607 tests); README test count 607. The PPTX was not rebuilt (needs `pptxgenjs`).
- `scripts/presubmit-check.sh`: one laptop check of main, the Azure API (ready, sign-in, 18 catalogue items, optional demo reset), the Azure image tag and keys, the dashboard, a history secret scan, the APK signers and contents, the public repo and the YouTube link.

**Not done / next step:** rebuild the deck PDF and PPTX once `<YOUTUBE_URL>` is pasted. Rebuild both APKs with the original demo signing setup and re-upload to Drive so judges get the phone-speech default. Redeploy Azure (it still served 44 SKUs in p54) so the Sarvam keepalive and parser fix are live.

**Decisions:** ADR-005 update (phone recognizer is the default; Sarvam an option).

**Gates:** backend 607 passed on local Postgres 16, Ruff, `gen-api-clients --check` ✓ · web lint/typecheck/64 tests/build ✓ · video test ✓ · Android not built here (no SDK): CI on this PR.

**Blockers / questions for Daivik:** merge the PR; the APK rebuild needs the original signing key.

## 2026-12-16 16:56 · p54 Demo readiness · Parv Dua

**Branch:** `p54-demo-readiness`, based on `16b27f1`.

**Done:** Clear and live edits now update the server's unbilled basket. A clear separates later payments from older lines and in-flight transcripts. Cash and UPI see the same quantities. Complete utterances can separate two customers inside one pause cluster, with owner confirmation for subset matches and a flag for ties. The seeded catalogue has 18 active SKUs at their existing pack prices. The migration archives earlier demo SKUs and keeps historical references. Shop has a different pack image for each active SKU and retains an existing Device speech preference. Rebuilt and checked the 12-slide PDF and PPTX.

**Gates:** 604 backend tests on disposable Postgres, Ruff, generated API clients, Android lint/format/unit tests and both Debug and Demo APK builds, and 64 web tests plus the production build. Both payment orders for the ₹30/₹20 case and the four cancellation phrases were checked against a local backend. The public dashboard opened with the demo account. The full-history secret scan found zero leaks and the earlier review transcript still contains personal email addresses.

**Release:** Azure answered readiness and sign-in but still returned 44 active SKUs. Verify its running image tag with Amogh, deploy the merged backend, then test the live flows. The APKs on Drive have a different signer from this Mac's builds. Rebuild with the original demo signing setup to support in-place installs. Reset the live demo after recording and checks.

**Blocked:** Daivik owns the visibility change and YouTube upload. The video checks passed and F04–F09 plus F08-twin are staged. Final render needs F02 and the 27 narration clips (or the timed voice master). Confirm the repository is public and paste the finished video URL into the submission materials before sending them.

## 2026-12-16 04:30 · p53 Submission package ready: deck rebuild, CHECKLIST, README, and Windows video scripts · Amogh's laptop
**Branch / PR:** p53-submission-ready · #115
**Done:**
- **Deck updated & rebuilt (`docs/submission/deck/deck.html`, `stockbridge-deck.pdf`, `stockbridge-deck.pptx`, `slides/slide-01..12.png`):** Swapped in the 5 crisp S24 light-mode screenshots (`s-bill.png` ₹50 Paid, `s-two.png` ₹30 two baskets, `s-stock.png` Expiring, `s-offer.png` Horlicks ₹1,440, `s-van.png` Route 4) with properly centered Slide 3 crops; updated Slide 3, Slide 7 (Sarvam default + phone fallback), and Slide 12 (clickable Dashboard, Shop APK, Delivery APK, and GitHub repo links); visually verified slides 3, 4, 7, and 12.
- **Submission answers & README (`docs/submission/CHECKLIST.md`, `README.md`):** Filled `<SHOP_APK_URL>`, `<DELIVERY_APK_URL>`, and `<PUBLIC_REPO_LINK>` (`https://github.com/DaivikChawla/stockbridge-app`, per 16 Dec decision to make the main repo public); updated all prototype-form answers to reflect Sarvam default + auto-fallback, swipeable payment deck, live itemized bill, cross-utterance cancel, pause-cluster matching, and clean `i` Info dialogs.
- **Windows Remotion script portability (`video/scripts/check-content.mjs`, `video/scripts/sync-assets.mjs`):** Wrapped dynamic ESM `import()` paths with `pathToFileURL()` so `check-content.mjs` and `sync-assets.mjs` run cleanly on both Windows and macOS (`check: 25 files clean; 29 caption rows match VOICEOVER.md`).
- **Full git-history secret & privacy scan:** Verified zero forbidden files (`.env`, `google-services.json`, keystores) and zero real API keys across all commits; flagged the one pre-existing review file containing personal email (`docs/reviews/2026-12-04-design-prompt-codex.md`) for Daivik before flipping visibility.
- **Live verification:** Azure `/v1/readyz` 200 ok, Vercel dashboard 200, S24 Shop & Delivery apps launched and visually verified with zero crashes.
**Not done / next step:** Merge #113, #114, #115; flip `DaivikChawla/stockbridge-app` to Public; redeploy Azure backend for #114; record `F02.mp4` + 24 voice clips → `render:final` → upload to YouTube → paste `<YOUTUBE_URL>` into README, deck slide 12, and CHECKLIST; run `scripts/demo-reset.sh`.
**Decisions:** Keep `<YOUTUBE_URL>` as the single remaining placeholder until the final video is uploaded.
**Gates:** PR #113 Android CI ✓ · PR #114 Backend CI (all 4 jobs including 599+ pytest) ✓ · Deck build (12 slides PDF + PPTX) ✓ · `video/scripts/check-content.mjs` & `sync-assets.mjs` ✓
**Blockers / questions for Daivik:** Review and merge #113, #114, #115; flip repo visibility to Public; record voice clips (`b1-1`..`b6-4`); redeploy Azure backend.

## 2026-12-16 04:05 · p52 Backend capture upgrades: cluster priority, leftover reclaim, cross-utterance cancel · Amogh's laptop
**Branch / PR:** p52-capture-algo · #114
**Done:** Upgraded Auto-mode capture accuracy and multi-customer handling in `backend/` with zero OpenAPI schema changes:
- **Contiguous utterance/pause-cluster priority (`capture/checksum.py`, `app/capture_flow.py`, `capture/capture.py`):** Added `Line.group` populated by `as_lines()` (grouping same-utterance or <= 4 s gap lines) so `checksum.reconcile_pool()` tests contiguous customer blocks before falling back to scattered subset checks. Resolves multi-customer same-MRP ties (1-tap confirm) while keeping equal-amount ties flagged.
- **Interleaved payment leftover reclaim (`app/capture_flow.py`):** Added `reclaim_unbilled()` in `bill_new_payment()` so earlier unbilled counter lines from an out-of-order payment sequence can still match an arriving payment as a 1-tap confirm without disturbing normal single-customer pools.
- **Cross-utterance cancel / remove (`capture/capture.py`, `app/api/counter.py`):** Added prefix cancel (`"cancel bread"`, `"remove 2 lays"`, `"hata do maggi"`) and standalone suffix cancel (`"maggi rehne do"`) extraction via `parse_with_removals()`, deducting or removing matching open `CounterLine` rows from the last `POOL_BEFORE` window.
- **Tests (`backend/tests/test_capture_improvements.py`):** Added unit tests covering cluster resolution, equal-amount ties, TV-noise fallback, prefix/standalone cancellations, mid-utterance self-corrections, and `as_lines()` grouping.
**Not done / next step:** Let GitHub Actions backend CI run full `pytest`/`ruff`/`evals`/`gen-api-clients.sh --check` on #114; merge and run `az acr build` + `az webapp` redeploy, followed by `scripts/demo-reset.sh` before judging.
**Decisions:** Keep FastAPI/Pydantic OpenAPI schemas untouched so Android and Web clients stay compatible.
**Gates:** `py_compile` ✓ · `test_capture_improvements` (7 pure-Python ✓, 1 `sqlmodel`-dependent skipped locally) ✓ · `test_capture_checksum` (8/8 ✓) · full CI (`pytest`/`ruff`/`evals`) pending PR check
**Blockers / questions for Daivik:** Redeploy Azure container after merging #114.

## 2026-12-16 03:55 · p51 Auto-mode Sarvam default, Khata refresh, and clean Info dialogs · Amogh's laptop
**Branch / PR:** p51-auto-clear-bill · #113
**Done:** Fixed live Auto speech recognition, Khata Paid refresh, and uncluttered screen explanations across both Android apps:
- **Auto speech fixes (`OnboardingStore.kt`, `ShopSettings.kt`, `CounterService.kt`, `EnergyVad.kt`, `DeviceSpeechEngine.kt`):** Defaulted speech engine to Sarvam (`Saaras v4`, `hi-IN` codemix) with auto-fallback; added live `speechEngine` hot-switch in `CounterService.watchGates()`; lowered `EnergyVad` default `minThreshold` from `400.0` to `220.0`; fixed `DeviceSpeechEngine` to clear `EXTRA_PREFER_OFFLINE` on `PhoneService` fallback.
- **Khata back-navigation refresh (`KhataScreens.kt`):** Added `LifecycleResumeEffect` on `KhataRoute` and `KhataCustomerRoute` so balances refresh automatically after recording Paid/Udhar entries.
- **Clutter-free self-explanatory Info dialogs (`InfoButton.kt`, `HomeScreen.kt`, `CounterScreen.kt`, `KhataScreens.kt`, `TodayScreen.kt`):** Added top-bar `i` `InfoButton` dialogs (English + Hindi) on Shop Home, Counter, Khata, and Delivery Today, and simplified Counter `Idle()` back to 2 crisp lines.
**Not done / next step:** Test updated Auto voice mode, Info dialogs, and Khata Paid refresh on Galaxy S24; merge #113.
**Decisions:** Keep explanations inside top-bar `InfoButton` dialogs rather than multi-line inline instructions.
**Gates:** android `spotlessCheck` + `lint` + `testDebugUnitTest` + `assembleDebug` + `:app-shop:assembleDemo` + `:app-delivery:assembleDemo` ✓
**Blockers / questions for Daivik:** Review and merge #113 when ready.

## 2026-12-16 03:38 · p51 Option A swipeable payment deck and self-explanatory live bill · Amogh's laptop (Antigravity)
**Branch / PR:** p51-auto-clear-bill · #113
**Done:** Added Option A multi-payment carousel and self-explanatory live billing controls to Auto mode on Android (`android/feature/counter/`):
- **Option A swipe deck & top pills (`CounterState.kt`, `CounterScreen.kt`):** Incoming payments archive the previous active/saved bill into `recentCards` (capped at 8) instead of dropping them off screen; a scrollable status pill row (`bill-deck-pills`) + Instagram-style `HorizontalPager` (`bill-deck-pager`) + indicator row (`bill-deck-indicator`) lets owners swipe right or tap pills to view and answer previous bills right in Counter.
- **Self-explanatory Auto guide & live itemized bill (`CounterScreen.kt`, `CounterRepository.kt`, `CounterViewModel.kt`, strings):** Wrapped `Idle()` in a numbered 3-step guide; upgraded `Listening()` into a `PaperChit` card showing each item's unit price, line total, `+` / `−` / `Remove` controls (`adjustLineQty` / `removeLine` with cash close via `ManualSaleIn` when edited), and a bold running **Total to tell customer** (`live-total`).
- **Saved bill quick edit (`CounterScreen.kt`):** Added `Edit items` button alongside `Next customer` on saved bills.
- **Tests:** Added reducer and Compose UI tests in `CounterReducerTest.kt` and `CounterOutcomesTest.kt`.
**Not done / next step:** Verify live voice/UPI + swipe carousel + itemized bill on Galaxy S24, record `F02.mp4`, and reset the Azure demo afterward.
**Decisions:** Keep PR #113 strictly Android-only + `PROGRESS.md` while keeping real kirana MRPs in seed catalogue.
**Gates:** android `spotlessCheck` + `lint` + `testDebugUnitTest` + `assembleDebug` + `:app-shop:assembleDemo` + `:app-delivery:assembleDemo` ✓
**Blockers / questions for Daivik:** Review and merge #113 when ready.

## 2026-12-16 01:42 · p51 Counter Clear bill, UPI listener export, Sarvam codemix, theme highlight, khata margin, and pack photos · Amogh's laptop (Antigravity)
**Branch / PR:** p51-auto-clear-bill
**Done:** Fixed 6 Android issues across counter, settings, books, and pack assets; verified with full Gradle checks and built updated Demo APKs pointing at `https://stockbridge-api-ur2b.azurewebsites.net`:
- Auto-mode **Clear bill** (`CounterState.kt`, `CounterRepository.kt`, `CounterViewModel.kt`, `CounterScreen.kt`, `CounterPreviews.kt`, `strings.xml` / `values-hi/strings.xml`, tests): clears ongoing heard words and bill lines (`CounterEvent.Cleared` + `LinesCleared` + `clearGen` cancellation) without dropping unverified UPI alerts or queued handoffs; also adds `Next customer` on `Mismatch`.
- **UPI notification pickup** (`AndroidManifest.xml`, `PaymentAlertListener.kt`, `UpiParser.kt`, `UpiParserTest.kt`): set `android:exported="true"` on `PaymentAlertListener` (keeps `BIND_NOTIFICATION_LISTENER_SERVICE` signature permission) so Android's `NotificationManagerService` binds reliably on modern Android; added `NotificationCompat.MessagingStyle` text fallback; accepted `"Paid to you"` while still rejecting `"Paid to <name>"`.
- **Sarvam Hindi + English detection** (`CounterModule.kt`, `SarvamSpeechEngine.kt`, `ManualPaymentTest.kt`): always passes `"hi"` to `SarvamSpeechEngine` so Sarvam Saaras v4 runs `hi-IN` + `mode=codemix` even when the UI is in English.
- **Light / Dark mode chip highlight** (`ShopApp.kt`, `DeliveryApp.kt`): collects `shell.settings` inside the `Settings` composable destination instead of capturing a stale value in the `NavHost` graph builder lambda.
- **Khata / Reorder / Report left-margin alignment** (`KhataScreens.kt`, `ReorderScreen.kt`, `ReportScreen.kt`): moved `LoadingState`, `ErrorState`, and `EmptyState` (including `"No udhar yet"`) plus list `contentPadding` start to `LedgerMargin.contentStart` (`32.dp`) so content never overlaps the red vertical ledger rule (`20.dp`).
- **Missing pack photos** (`Chits.kt`, `drawable-nodpi/pack_*.webp`): added `192x192` transparent RGBA `.webp` pack images for `maggi`, `lays`, `kurkure`, `colgate`, `dairymilk`, and `kissan_jam`.
**Not done / next step:** Install updated `app-shop-demo.apk` and `app-delivery-demo.apk` on Galaxy S24 (`RZCX10BLLGH`) once plugged in, record `F02.mp4`, and reset the Azure demo.
**Decisions:** Keep this PR strictly Android-only (`android/` + `PROGRESS.md`); do not alter `CounterModule.counterRepository` locale (`EN`/`HI`) for `/heard` or `DeviceSpeechEngine`.
**Gates:** android `spotlessCheck` + `lint` + `testDebugUnitTest` + `assembleDebug` + `:app-shop:assembleDemo` + `:app-delivery:assembleDemo` ✓ · S24 unplugged during build (pending USB connect)
**Blockers / questions for Daivik:** Review/merge PR once CI passes; plug S24 in to install updated APKs and finish `F02.mp4`.

## 2026-12-14 23:55 · p47 Demo video polish, revision 3 (readability and trust) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p47-video-polish · #112
**Done:** every item of the coordinator's revision 3, `video/` only.
- Readability: each dashboard cut is cropped to the one panel the voice names (Run agent, the Overview tiles, the Agent log rows, the carton, the answers drawer, the new splits, the credit note, the three shops), never the sidebar or the loading map. Text size against v2, from the view widths: Run agent 1.7 to 1.9x, Overview 1.65x, Agent log 1.35x, carton 1.65x, answers drawer 2.2x, new splits 1.4x, documents 1.7x, stock grid 1.2x (the four splits and the three grid columns cannot crop tighter without losing content); evals strip unchanged. The browser ends above the caption band (picture 1318 x 730), so they never touch. The camera keeps a highlight's whole box inside the window; phones get highlights without pushes.
- Trust: the answers drawer's hint under "One shop says No" (it names Mahaveer Kirana after the press) is covered, so nothing contradicts "New Hira says no"; values shown in footage are static (no "₹0 at risk" mid-count; ₹150 written, never animated); the re-plan says what the footage shows (8 of 9 placed, 1 still to place), the planner's "new in v2" labels are masked; the van runs route, count, then the owner's Confirm; documents show Sri Sai's CN-105 (4 jars to Raghavendra, ₹960) and the app's red demo note is a small Simulated tag; proof labels "Without the UPI check: 46 wrong, no warning" and "With it: 0 wrong, 8 became one-tap questions"; −96% "vs. no transfers between shops"; the decorative bracket and rule on the close are gone.
- Comprehension: the loop's van node is lit before the voice says "van" and the loop visibly runs back to the counter; the counter's check card "₹50 by UPI = 3 × ₹10 + ₹20 ✓"; one ledger card ("The agent's run") is written in row by row, older rows fold to one line; first-use glosses for UPI, credit note, brand claim and kirana.
- Script v3 (`VOICEOVER.md`, timeline rows): the phone hears the sale; "check", not "checksum"; the giver named; "In this demo we tap the other answers ourselves, marked Simulated"; beat 5 and 6 per the coordinator. Every beat ≤150 wpm and within ±10% of its v2 word count.
- New numbers in `src/numbers.ts` (as recorded): 8 of 9 placed, CN-105 ₹960 for 4 jars, Parle-G ₹10, Surf ₹20, ₹50 paid.
**Not done / next step:** record the voice from `video/VOICEOVER.md` (HUMAN) and F02 (HUMAN); set `F02_TRIM.b2`, then `pnpm -C video render:final`. The stock grid (F08-twin) has no visible change in the recording; a re-take that shows the Sri Sai cell updating would make "the live stock view updates" literal.
**Decisions:** none new (video layout only). Grid exception: the browser is now 1320 px so the ledger column is 384 px.
**Gates:** `pnpm -C video test` ✓ (25 files clean, 29 caption rows match, pace ≤150 wpm); `pnpm -C video render` ✓ 180.0 s 1920x1080 30 fps · reviewed by fresh-eyes self-review and an advisor pass
**Blockers / questions for Daivik:** none new.

## 2026-12-14 23:30 · p47 Demo video polish: design system, comprehension layer, script v2 · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p47-video-polish · PR opened from this branch
**Done:** `video/` only, to the coordinator's brief (footage dominant, one design system, a comprehension layer, script v2).
- `src/design.ts`: one file for the grid (96 px margins, 12 columns, 24 px gutter), the type scale (nothing under 20 px; captions 42 px), colour roles (one red accent, only where the voice points) and motion (critically damped spring enters over 20 frames, eased 12-frame exits, 5-frame stagger, 54/42-frame camera moves, pushes at most 1.15x).
- Comprehension: chapter rail (1 The counter … 5 Business); a carbon-sheet title card for the first 1.5 s that dissolves onto the hook; the hook (two Horlicks shelves a kilometre apart, the Kerala ₹5 crore with its source); the product loop drawn node by node with the accent on the current one; one highlight per narrated UI element (Run agent, Stock at risk, the Refused log row, the carton, credit note, "You sell about 3", Answer for owners, the new splits, the draft invoice, the delivery stop, Sri Sai's lots, the 46 and 0 rows); step cards beside the dashboard (Runs, Saw, Refused, Planned, Asked, Re-planned); counted-up numbers with labels after they land; a closing carbon-sheet card held 3.6 s with the URL.
- Footage: the browser is 72.5% of the width; each cut is cropped to the part that matters (`view`) and the camera moves between crops; the evals beat shows the two checksum rows as a full-width strip, then 46 and 0 as two hero numbers. Phones are as tall as they can be while clearing a two-line caption; two side by side in beat 3. F08's route-to-stop slide is replaced by a dissolve. Recording defects trimmed (F04, F07, F08-twin, F09 open on skeletons; F09 now starts after its scroll).
- Transitions: an 18-frame dip through the paper between beats; inside a beat a frame or card leaves before the next lands in its place (no double exposures). Captions sit on a 92% paper band (dark on the closing card), with a "Customer:" prefix.
- Script v2 (`VOICEOVER.md`, `timeline.ts` rows): beat 1 rewritten as hook plus loop; beat 3 slowed from about 160 to 133 wpm and made true to the recorded dashboard (New Hira says no; two more shops take the stock); rows over 150 wpm trimmed. Customer lines and F02 timing unchanged. `scripts/check-content.mjs` now fails any row or beat over 150 wpm (`pnpm -C video check -- --pace` prints the table).
- Stills `docs/screens/p47/before-*.png` / `after-*.png` (15 times), contact sheets `contact-sheet-8.jpg` and `contact-sheet-6.jpg`, motion strips `docs/screens/p47/motion/*.jpg`.
**Not done / next step:** record the voice from `video/VOICEOVER.md` (HUMAN) and F02 (HUMAN); set `F02_TRIM.b2`, then `pnpm -C video render:final`.
**Decisions:** none new (video layout only). Grid exceptions: 54 px vertical safe margin, the 5-node loop and the 1392 px browser do not snap to columns.
**Gates:** `pnpm -C video test` ✓ (24 files clean, 29 caption rows match, pace ≤150 wpm); `pnpm -C video render` ✓ 180.0 s 1920x1080 · reviewed by fresh-eyes self-review (second opinion not required for this task)
**Blockers / questions for Daivik:** none new.

## 2026-12-14 19:05 · p49 Judge QA fixes (reset, finished run, take-more, rates, plurals, Results, 404) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p49-judge-qa-fixes · PR opened from this branch
**Done:** from a judge-style QA of the live dashboard. Counter and checksum code untouched.
1. Route book: "Start the demo again" (Simulated tag) after a finished or failed run, with an in-page confirm ("Puts the demo route back to its start for everyone using the demo."), `POST /v1/demo/reset`, all queries refetched; errors inline, a 404 says reset is switched off on that server. `web/src/features/agent/reset-demo.tsx`, `useResetDemo` in `lib/queries.ts`.
2. A finished run no longer invites a re-run: Run agent becomes a quiet "Start a new run" link; the van route stays the main button; in the demo, "Start the demo again" sits beside it. Memory model unchanged.
3. Re-plan asks a receiver that already said yes only for more: an approved take was already carried (its move is stock on its way, so round 2 plans only the extra units); now the question says "5 more × Horlicks 500 g (already agreed: 3)", params carry `already_agreed` (in `TAKE_PARAMS`), the Agent log says "New Hira Provisions already agreed to take 3 × Horlicks 500 g; not asking about those again, only about 5 more.", Approvals shows "Take 5 more × ..." with "3 already agreed earlier, not asked again", and the answer sheet says "take 5 more". The smaller-yes re-ask says "more" too. No planner change.
4. "You sell about 0 a week": `rules.rate_words` says "about 1 every N weeks" or "You have not sold any lately." in the trace text. `weekly_sales` param unchanged (the app and WhatsApp templates need it).
5. Plurals: `rules.plural` used for moves planned, lots in shops, moves approved, days left (service and prototype).
6. Results: evals.json gets `capture_saved_no_tap_combined` (216 of 224, from `capture_combined.json`), rules + LLM parser metrics first (216, 0, 46), rebuilt with `python -m evals.report --json-only` (date and commit kept). Headline adds "That is ₹24.9 lakh down to ₹0.94 lakh, −96%." computed from the same figures; headings neutral ("Stock that expired, without and with the agent", "Agent backtest on a simulated distributor").
7. Search says "Search shops, routes, pages"; `app/not-found.tsx` (paper look, back to the Route book); filter rows stack the label and show a thin scrollbar on phones; DEMO_SCRIPT 2:48 says 200-shop distributor over a full year.
- Tests: backend `test_agent_rules.py` (rates, take-more, plural), Postgres `test_demo_story.py::test_one_shop_says_no_asks_a_receiver_that_said_yes_only_for_more`, `test_evals.py` (deck numbers in evals.json); four reminder tests use a new `open_all_day` fixture (they failed on main from about 15:00 IST to midnight before the pinned van day, as the offers closed at that midnight). Web `agent.test.ts`, `insights.test.ts`; Playwright `e2e/p49.spec.ts` (6 tests). Screens `docs/screens/p49/` (1440 and 390, light and dark).
**Not done / next step:** after merge, redeploy the backend (agent wording; `/v1/evals` serves the new evals.json with the no-tap count) and Vercel. Check `DEMO_RESET_ENABLED=true` on the demo API, or the reset button shows "switched off". Follow-ups: Android offer and stock screens still print "about %d a week" from the rounded number (can be 0); the "One shop says No" button picks the first pending take, so which shop says No varies.
**Decisions:** none new (no API shape change; `message_params` is a free dict; openapi.json unchanged).
**Gates:** backend ruff ✓, pytest 591 passed (throwaway pgserver Postgres) · web lint ✓, typecheck ✓, test 64 ✓, build ✓, Playwright p49 6/6 ✓ (local API on pgserver) · android not touched · reviewed by codex ✗ (out of quota until 19 Dec), gemini ✗ (headless permission refusal), reviewer subagent ✗ (usage limit), self-review of the diff ✓
**Blockers / questions for Daivik:** none.
## 2026-12-14 20:30 · p48 Counter actions look like buttons · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p48-counter-buttons · #110
**Done:** Android only, from Daivik's S24 test ("Clear doesn't look like a button, very small black text").
- `core/designsystem/.../StockbridgeButton.kt`: the Text kind's label is underlined and set in `labelLargeEmphasized` (ink, M3's faded colour when disabled). One change, every remaining Text button (dialog Cancel, Retry, Later, Listen, hint dismiss, Allow, Type amount) now reads as tappable. The kind's doc says when to use which.
- Counter: Clear bill, Change (cash step), Stop (listening and paused), Next customer (saved, waiting, queued), the handoff drop and Undo (`UndoLine`, shared) are now `ButtonKind.Outlined`.
- Manual bill: "Clear" is now "Clear bill" ("बिल हटाएँ"), moved from beside the "Bill" heading to below the total, at the end side, so it is near the thumb and never squeezes the heading at 200% font. Behaviour unchanged (no undo existed; the counter has no snackbar pattern).
- Clear bill is off while the bill is saving (Codex plan review: a failed save after Clear would lose the basket). Tests `ManualScreenTest.clearBillIsAButtonBelowTheBillThatEmptiesIt` and `clearBillIsOffWhileTheBillIsBeingSaved`. Previews: `ManualTilesPreview` (bill with items) and `ManualCashPreview` (Change) already run light, dark, Hindi and 200% via `@StockbridgePreviews`.
**Not done / next step:** check on the S24 (steps in the PR body) and rebuild the demo APKs after merge.
**Decisions:** none new (design-system tweak inside ADR-021).
**Gates:** backend and web untouched · android build ✓ in CI only (no SDK on this Mac): `spotlessCheck lint testDebugUnitTest assembleDebug` BUILD SUCCESSFUL, run 49291423080 on `359c135`; no emulator or device run · reviewed by codex plan ✓, codex diff ✗ (usage limit until 19 Dec, self-reviewed instead), agy not run
**Blockers / questions for Daivik:** HUMAN: S24 screenshots of Manual and Auto in light, dark and 200% font.

## 2026-12-14 18:30 · p46 Counter beat from one S24 screen recording (video) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p46-counter-screenrec · PR opened from this branch
**Done:** video only, per Daivik's 14 Dec plan (issue #56): no counter camera, no shade clip, no team clip.
- `video/src/timeline.ts`: F01, F03 and F10 removed. F02 (one S24 screen recording with the mic on; the UPI shade is pulled down inside it) plays in the phone frame for beat 1 (`b1Counter`, 0:03 to 0:09.5, sound low) and the whole of beat 2 in one piece (`b2Phone`, 0:20 to 1:05, sound full while the customer speaks, ducked under the narration). One knob per beat: `F02_TRIM.b1`, `F02_TRIM.b2`. The stills stay as the fallback until `F02.mp4` exists.
- `scenes/Counter.tsx`: the phone at full stage height (750 px) with the callouts in a column beside it; "Real UPI notification" shows only over real F02. `scenes/Problem.tsx`: the beat 1 counter is the phone, centred left of the numbers. `scenes/Close.tsx`: a team title card (Team Terra; Daivik Chawla, Amogh Anand, Parv Dua; Thapar Institute of Engineering and Technology, Patiala) from 2:45 to 2:52 replaces the team clip. Caption prefix "Customer, in Hindi:" is now "Customer:" (the take may be in English, as the plan says).
- `scripts/sync-assets.mjs`: `render:final` needs F02, F04 to F09 and F08-twin (and the voice, as before); F01, F03, F10 no longer exist. A silent F02 is a note, not a failure (the plan allows Sound: None when the app can't hear while the recorder uses the mic).
- `video/FOOTAGE.md` (Daivik's shot list, plus the timing the single trim needs), `video/README.md`, and the Footage cells of `video/VOICEOVER.md` (no Voice cell changed).
- F02b (the optional mismatch take) is not wired in: FOOTAGE asks for the second sale inside the same take instead.
**Not done / next step:** record F02 (HUMAN: the real UPI payment), drop it in `video/public/footage/F02.mp4`, set `F02_TRIM.b1` and `.b2` in Studio, run `pnpm -C video render:final` once the voice is in. If the take's order isn't "Three Parle-G and one Surf" for ₹50, the subtitles, callouts and VOICEOVER must change with it.
**Decisions:** none new.
**Gates:** docs/video only; `pnpm -C video test` ✓ (23 caption rows match VOICEOVER.md); `pnpm -C video render` ✓; frames at 5, 30, 50, 168 s checked · reviewed by self-review of the diff (second opinion not needed for this task)
**Blockers / questions for Daivik:** none new; F02 needs a person to send the UPI payment.

## 2026-12-14 06:20 · p45 Judge round 4 fixes (deck, form, README, video script) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p45-judge4-fixes · PR opened from this branch
**Done:** from a blind judge review; text and deck layout only. Full list, with what was skipped and why: `docs/reviews/2026-12-14-p45-judge4-pr-decision.md`.
- Deck: speech box (phone's free recogniser by default, Sarvam an option); slide 7 test counts with dates (582 server tests 14 Dec, 7/7 drills 8 Dec, 26/26 browser tests 11 Dec); speed rows say "optimiser alone, laptop" (the 99 ms on screens is the same solve_ms, on another run); slide 6 title "counter orders"; slide 8 "No product we found does both"; slide 5 adds the optimiser-and-rules line and a readable Agent log crop; slide 9 drops "soon", adds PayNearby 61%; "Vendor estimate" for Rs 22-45 lakh; Kerala "expired and damaged"; slogans only on 1, 2, 6, 12; footers name publications; slide 12 points to the repo; larger type where slides had room; slide 3 screenshots shown whole. PDF and PPTX rebuilt; overflow check clean on all 12.
- Form: "a basic Android phone", owner's consent, manual path, vendor estimate, "224 synthetic counter conversations paid by UPI", "more servers added as routes join".
- README: live stock view of the route, Agent log, speech default in the diagram, "30 to 90", 582 tests, vendor estimates.
- Video: owner turns listening on (voice, caption, callout, FOOTAGE), synthetic conversations, batches, Agent log and Stock by shop labels, narration 366 + 13 customer words.
**Not done / next step:** if the voice-over is recorded already, re-record 0:20, 1:12, 1:55 and 2:25. Swap in fresh S24 screenshots when they exist (slides 3 and 4).
**Decisions:** none new.
**Gates:** docs only; deck build ✓, overflow check ✓; `pnpm -C video test` ✓ (23 caption rows match) · reviewed by codex ✗ (rate-limited until 07:29 IST, skipped as instructed), agy ✗ (not run, lean task)
**Blockers / questions for Daivik:** none.

## 2026-12-14 05:50 · p42 Judge round 3 text fixes (form, deck, README, video script) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p42-judge3-text · PR opened from this branch
**Done:** from `docs/reviews/2026-12-14-judge-round3-gemini.md`, text only:
- Form (`docs/submission/CHECKLIST.md`): field 4 says the shop app listens only after the owner turns it on with consent, audio is never stored, English, Hindi or a mix, cash is one tap, a receiving shop never sees another shop's sales, and ends with the live link. Field 5: no model family name; speech explained (free phone recogniser by default, Sarvam streaming as an option with the shop's product names); Sarvam Bulbul replaced by the phone's built-in text to speech, which is what the apps use (no app calls the backend's Bulbul endpoint). Field 6: speech free by default with about Rs 80 as a paid ceiling (indicative); Rs 22 lakh is "net of clearance discounts" (REPORT.md: net saved Rs 22.2 lakh). Internal notes reworded (no "exams", no "leave the field empty").
- Deck: slide 3 subtitle (consent, audio never stored, UPI checks, cash one tap); slide 6 title "turns spoken orders into bills", conversations "generated ... written as text", "simulated distributor"; slide 10 same speech story, Rs 283 shows its working (Rs 100 per shop set up + Rs 150 bonus, 3 in 4 stay active; MARKET.md section 9), "even at the speech ceiling" Rs 69; slide 11 "20 working days" and "no extra trucks or trips". PDF and PPTX rebuilt; slides 3, 6, 10, 11 checked as rendered PDF pages, nothing overhangs.
- Backtest figure ₹0.95 lakh → ₹0.94 lakh (task 39, #104) in the form, deck, README and video.
- README: "Try the live dashboard in 90 seconds" (Route book, Run agent, Answer for owners, One shop says No (shows re-plan), See the van route, See the drafts, Agent log and Results under More); route twin defined at first use; "task 36", "ADR-020", "ADR-042" in judge sections and the model id removed; "pretend"/"made-up" now "simulated"/"generated". Backtest numbers unchanged (task 39 may update them).
- Video: VOICEOVER beat 1 says what Stockbridge does (spoken Kerala and 1.3 crore lines are now on screen only, cards unchanged), beat 2 "Audio is never stored" and "Cash sales take one tap too." (new row in the 1:02 gap), beat 4 "live stock view", beat 6 "JanAI Café helpers" (also on the close card). `timeline.ts` rows match.
- `playbook/CRITERIA.md` E1 evidence stated neutrally.
**Not done / next step:** none for this task. If the voice-over is already recorded, re-record beats 1, 2, 4 and 6.
**Decisions:** none new. Kept field 5's "Built with Claude Code; plans and code reviewed with Codex and Gemini" for Daivik to decide.
**Gates:** docs only; deck build ✓; `pnpm -C video test` ✓ (23 caption rows match) · reviewed by codex ✗ (rate-limited until 7:29 AM IST, skipped as instructed), agy ✗ (not run, lean task)
**Blockers / questions for Daivik:** keep or drop the build-tools sentence in field 5.

## 2026-12-14 05:45 · p39 A holder's yes counted once; calibrated backtest re-run; /evals shows the 200-shop year · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p39-agent-yes-evals · #104
**Done:**
- `backend/agent/agent.py`: a give carried from memory (`Request.carried`) no longer adds to the holder's yes; a re-plan caps each agreed lot at the yes left and drops a used-up one (as `service.plan_input`); `cycle_start` keeps a yes inside its own cycle (the prototype re-runs one agent). Tests: `test_agent.py` (two fail on the old code), Postgres `test_agent_cycle.py::test_a_holders_yes_is_spent_once_across_replans`. The live service had no double count (a carried give has no answer row).
- Re-ran calibrated (200 x 365 x 6), conservative (3 seeds) and legacy backtests; REPORT.md, README tables, evals.json rebuilt. Baseline rows identical. Headline: −96.2% and ₹24.9 lakh unchanged, ₹0.95 lakh -> ₹0.94 lakh (₹94,764 -> ₹93,709), stock-outs −17.3% -> −17.1%, fee 6.18x and ₹22.2 lakh unchanged; with opening stock −93.9%, ₹28.8 lakh, 8.01x unchanged; requests 19.98 -> 19.68 and moves 9.6 -> 9.48 per shop-week. Legacy 40-shop numbers identical.
- /evals: the backtest section and headline bars are the 200-shop distributor year (without the made-up opening stock), Synthetic, N = 6; the 40-shop route stays in REPORT.md only. Screens `docs/screens/p39/`.
**Not done / next step:** deck and video say ₹0.95 lakh; W changes it to ₹0.94 lakh (or keeps "under ₹1 lakh"). Live follow-ups from the plan review: a carried yes is keyed by lot only (a mode or van-day change within a cycle should ask again), and `discrepancy` moves are not debited from the yes.
**Decisions:** none new (no API change; evals.json shape unchanged).
**Gates:** backend ruff ✓, pytest 582 passed (local throwaway pgserver Postgres) · web lint, typecheck, test (61), build ✓; Playwright p29 evals test ✓ (local API on pgserver) · android not touched · reviewed by codex ✓ (plan; diff review out of quota, reviewer subagent instead), gemini ✗ (headless permission refusal)
**Blockers / questions for Daivik:** none.

---

## 2026-12-14 02:50 · p33p Public copy prep (dry run, nothing published) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p33p-public-prep · #101
**Done:**
- README headline is deck slide 1 ("tracks kirana stock just by listening at the counter ..."); so is the public repo description in `docs/submission/PUBLIC_REPO.md` (266 characters).
- README numbers match `backend/evals/results/REPORT.md`: capture 216 of 224 saved right, 0 wrong without warning, 46 wrong without the checksum; clip-script table 23 / 24 of 30 (was 21 / 22); English-run latency on its own run; 576 tests (was 427). New section: the calibrated distributor backtest (200 shops, 6 routes, 365 days, 6 seeds, Synthetic): ₹24.9 lakh to ₹0.95 lakh, −96% leaving out the made-up opening stock (−94% with it), stock-outs −17%. Removed from pitch sections: the "real-clip results pending" block, Lyzr "not yet run live", "one agent worker ... one after another".
- Privacy and AGENTS.md section 8 in docs: Daivik's two personal Gmail addresses, the Supabase project ref, and build-tool model version names removed. The two 4 Dec design-prompt research transcripts and `.claude/agents/prompt-runner.md`'s model names are dropped or scrubbed in the copy only.
- `PUBLIC_REPO.md`: block A stages, checks (fail closed: `ok:` or `STOP`), and commits locally as Team Terra with the GitHub noreply address; block B (gh repo create, topics, homepage) runs only on the stage block A approved and was **not run**. Both run through bash, so they paste into zsh. `.gitleaks.toml` allows only the idempotency-key UUID lines in one test file.
- Dry run of block A from the branch head: every check ok (gitleaks: no leaks; patterns, emails, model names, files, Homingo links, backend builds), 7 placeholders left as expected (4 README, 3 deck.html), 1,829 files, about 155 MB tracked, .git 134 MB; block B refused the rehearsal stage; negative tests with planted secrets stopped block A. Stage: `/private/tmp/claude-501/s/501322847688/scratchpad/public-stage` (local commit, no remote; scratch, may be cleared).
**Not done / next step:** on the final day, after the placeholders in README.md and deck.html are filled and merged: block 0, block A (without `DRY_RUN`), look through the folder, then block B. Then paste the URL in field 9 and record the source SHA here.
**Decisions:** none new (ADR-041 process). Plan and PR review decisions in `docs/reviews/2026-12-14-p33p-public-prep-plan-decision.md` and `-pr-decision.md`.
**Gates:** docs only; backend `uv sync && ruff check` from the staged copy ✓; android, web not touched · reviewed by codex ✓, gemini ✗ (headless permission refusal)
**Blockers / questions for Daivik:** see the PR: personal machine paths in 40 review transcripts (optional shortening line in block A), the noreply commit identity, and the deck's −96% wording.

---

## 2026-12-14 01:10 · p33b Remotion demo video (placeholders) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p33b-remotion-video · #100
**Done:**
- `video/` is a Remotion project (pnpm, TypeScript, Remotion 4.0.549): composition `StockbridgeDemo`, 1920 x 1080, 30 fps, 3:00, following `VOICEOVER.md` beat by beat. Design v2 paper look from `design/tokens.json` (ledger page, red margin rule, Anek and Kalam, label tags as in the deck). One file for the whole cut: `video/src/timeline.ts` (beats, every use of every clip with its trim, the voice lines).
- Footage slots F01 to F10 (plus `F08-twin` for the dashboard insert in beat 4): each plays `video/public/footage/<id>.mp4` when present, otherwise a placeholder from existing stills with a dashed red border and "Placeholder Fxx". Footage is git-ignored. Tested with H.264 and AAC test clips (portrait phone, landscape camera with sound) through the CLI render: decoded by the Playwright headless shell, found by `getStaticFiles()`, sound mixed.
- Number overlays animated with the deck's labels: 1.3 to 1.4 crore and ~₹5 crore with sources, ₹5,018 at risk (Synthetic), 46 to 0 of 224 bars and 216 of 224 saved correctly (Synthetic, the #96 eval), −96% over 200 shops for a year with ₹24.9 lakh to ₹0.95 lakh (Synthetic), ₹150 (Our estimate). Every number lives in `video/src/numbers.ts`; overlays and captions read it. Title card and closing card (stockbridge-three.vercel.app; Team Terra, Thapar; Tech4Bharat GAVS 2026, PS 5.1). No limitations or "pending" anywhere.
- Captions for every voice line, burned in at 50 px; customer lines as English subtitles. Optional voice: `voice/voiceover.mp3` from 0:00, or `voice/beat1..6.mp3` at each beat. F01's sound full under the customer's lines, 15% under the narration.
- `pnpm render` rendered the placeholder cut: 180.0 s, 5,400 frames, 1920 x 1080 H.264, 32.4 MB (no audio track until the voice or F01 is in). `pnpm render:final` refuses to render while any clip or the voice is missing. Stills: `docs/screens/p33b/`.
- `video/README.md` (drop in footage, trims, voice, render, swap a clip) and `video/FOOTAGE.md` (S24 recording with scrcpy or `adb shell screenrecord`; emulator only as a fallback; F09 scroll stops before the backtest rows).
**Not done / next step:** record F01 to F10 and the voice (FOOTAGE.md), drop them into `video/public/footage/` and `video/public/voice/`, set each `trim` in `timeline.ts` in Studio (`pnpm studio`), then `pnpm render:final`, watch it end to end, upload, and put the link in the deck (`<YOUTUBE_URL>`).
**Decisions:** none new (video tooling inside the fixed stack; plan review decision in `docs/reviews/2026-12-14-p33b-remotion-video-plan-decision.md`). Open for the coordinator: Codex suggests "excluding opening stock" next to −96%; the deck has no such qualifier, so the video follows the deck.
**Gates:** backend, android, web not touched · video: `pnpm test` (typecheck + content check) ✓, full render ✓ · reviewed by codex ✓ / agy ✓ (plan and diff; decisions in docs/reviews/2026-12-14-p33b-remotion-video-pr-decision.md)
**Blockers / questions for Daivik:** HUMAN: Amogh, Daivik, Parv record F01 to F10 on the S24 and the test phones (real UPI payment and mic needed; not possible on the emulator) and one voice take; the video can't be submitted with placeholders.

---

## 2026-12-14 01:00 · p36 Unmatched UPI payments + English at the counter · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p36-counter-unmatched · #96
**Done:**
- Counter (ADR-043), from Daivik's live test on 13 Dec:
  - a payment never ends with no bill: late words that don't add up flag it at once (the phone gets the bill in `HeardOut.sale` and shows "Heard X, paid Y" with Fix the bill); a payment still waiting when the next one arrives gets an empty flagged bill;
  - late window 90 s (was 30 s); a match after 30 s is a confirm question;
  - a payment's words are those after the previous payment and before the next; a flagged Auto bill holds its lines, so leftovers never join the next bill (only an exact match by the very next payment takes them back, as a confirm);
  - Manual with `payment_id` takes over an untouched flagged Auto bill (no 409); a rejected confirm keeps its lines;
  - heard lines stamped on arrival; the same alert re-posted with a new key is one payment; flagged bills emit `sale.updated`.
  - Tests in `backend/tests/test_counter.py` reproduce all three live cases.
- English rules (`capture/capture.py`, `catalogue.py`): a/an, a couple of, dozen; counts after the item; "Do you have Maggi" is 1; to/too/for never numbers; Rs/₹/10rs/20/-/ten rupees/"Good Day 20" are the pack, never the count; plurals, joined/split names, "Maggi noodles", clause breaks. LLM prompt has the English rules. Tests in `test_capture_parse.py`.
- Eval: `python -m evals.eval_capture --lang en` (300 English conversations, rules only, `results/capture_rules_en.json`): UPI bills saved correct 69 -> 209 of 232, silently wrong 10 -> 0, item F1 0.46 -> 0.95. Mixed slice: 203 -> 206 of 224, silently wrong 1 -> 1. Codex diff review: 5 of 7 findings fixed (`docs/reviews/2026-12-14-p36-pr-decision.md`).
- 14 Dec additions (ADR-044): default NIM model `nvidia/nemotron-3.5-super-vl-120b-a12b` with thinking off (the old default answers 400 DEGRADED); `LLM_TIMEOUT_S` 4 s (accuracy over speed, Daivik); a payment that arrives while earlier words are still being parsed waits for their lines; the model may correct a count said after the item but only to a count that was said and is no other item's; "de do", "one second" and "Rs 10" are not counts; Manual takes over an unanswered late question.
- Evals re-run with the new model from the shared answer cache (REPORT.md, README, evals.json): mixed 216 / 0 / 8 of 224 (correct / wrong without warning / flagged; rules 206 / 0 / 18); a size word before the item or after its count picks the pack ("ek chhota surf", "surf 1 chhota"), which fixed the last silent wrong; English 224 / 0 / 8 of 232 (rules 210 / 0 / 21).
**Not done / next step:** script-text section of REPORT.md still shows its 5 Dec run (needs the speech eval command). Android (task 35): `CounterRules.WORDS_AFTER_PAYMENT_MS` and the "next 30 seconds" strings should become 90 s. Re-test the three cases on the S24 after deploy.
**Decisions:** ADR-043, ADR-044.
**Gates:** backend ruff ✓, pytest 576 passed (local throwaway Postgres) · web schema.d.ts regenerated (doc comments only), web gates not run (no node_modules) · android not touched · reviewed by codex ✓ (plan + diff, twice), gemini ✗ (headless permission refusal)
**Blockers / questions for Daivik:** HUMAN: set `STOCKBRIDGE_MODEL` (or leave it blank) and `LLM_TIMEOUT_S` blank on the live server when deploying, so the new defaults apply.

---

## 2026-12-13 23:50 · p35 Judge round 2 fixes (Amogh's import, reviewed) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p35-judge-round2-fixes · #95
**Done:**
- Cherry-picked Amogh's 493ab18 onto main (author kept) without its deck changes (the deck on main is final). Reviewed every hunk; decisions in `docs/reviews/2026-12-13-p35-judge-round2-fixes-pr-decision.md`.
- S1 dark text: the theme gives the ground's ink as the content colour (tabs drew on a bare ledger, so Text fell back to black). Robolectric test `core/ui/.../LedgerContentColorTest.kt`; Stock and Bills rows set their own ink.
- Fixed in the import: JanAI Café helper restored (booklet rule), no per-row Simulated chip on /approvals ("App (demo)"), no em dash or raw colour in Stock by shop, Manual tiles grow with 200% fonts, unit price back, ledger rule under the app bar back, route-book cost now the moved units at cost (₹4,655 transfer · ₹4,746 cost, same as What-if), the one-tap No answers a take (shows the re-plan), honest "answered" counts, give-only Stock banner, magic numbers to tokens.
- Codex review: answer sheet has one lock and closes only once the plan has settled (driven locally: No, Say yes to all 8, round 2 asked 2, Say yes to all 2, closed, Plan complete); delivery asks for notifications once Today loads; mobile Stock by shop names items and hides empty shops; Needs action hides shops with nothing to act on; claim link opens that draft; More collapses with 48 px targets; e2e specs follow the new labels.
- Screens at 1440 and 390, light and dark: `docs/screens/p35/` (local disposable Postgres via pgserver, local API and web; nothing on Azure).
**Not done / next step:** after merge, check S1 on the S24 in dark mode (Stock, Counter, Bills), then deploy web and APKs. Open items: D5 versions are relabelled not reconciled; R1 destination shop on the delivery app's split lines (VisitItem has no destination); S2 shop name (Offer whitelist has none, by design); S5 "Continue in English"; S6; R2 map; D9 map overlap partly; Home answered count after a fresh sign-in; exact paise cost on the cycle; nullable plan endpoint (D3 proper).
**Decisions:** none new (font width token 125 to 112 kept from the import; flagged in the PR).
**Gates:** backend not touched · web lint, typecheck, test (61), build ✓ · android ktlint 1.8.0 on changed files ✓ locally; CI android.yml (spotlessCheck lint testDebugUnitTest assembleDebug) ✓ · e2e (CI) ✓ · reviewed by codex ✓
**Blockers / questions for Daivik:** HUMAN: S1 needs a look on the S24 in dark mode. Keep or revert the 112 headline width.

---

## 2026-12-13 15:30 · p34b Calibrated distributor backtest · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p34b-backtest-scale · #92
**Done:**
- `backend/evals/backtest.py`: `--world legacy|calibrated|conservative`, `--shops`, `--days`, `--seeds`, `--route-shops`, `--jobs`, `--out`, `--baseline-only --set key=value`, `--calibration-log`, `--resummarise`. The legacy 40 x 90 x 5 run is unchanged (summary identical to the committed `backtest.json`; seed 1 pinned by a test). A distributor is split into routes of at most 34 shops, each with its own twin and agent. The indexed twin gives the same answers as the product twin (parity test after every mutation). In the calibrated world CP-SAT runs with one worker and a deterministic budget, so runs reproduce.
- Calibration on no-agent runs only (`results/backtest_calibration_log.json`): first guess 0.50% of sales; chosen = per-SKU rates halved, 12 SKUs per real item (11 synthetic stand-ins), sigma 1.2, 45-85% shelf life left on arrival, demand re-drawn 4 times a year, 91-day burn-in.
- Result (`results/backtest_calibrated.json`, 200 shops, 6 routes, 365 days, 6 seeds, Synthetic): sales ₹15.9 Cr (₹7.9 lakh per shop; benchmark ₹7.5 lakh); expired ₹32.5 lakh (2.05% of sales) without the agent, ₹2.0 lakh with it (-93.9%); net of clearance markdown ₹28.8 lakh saved, 8.0x the ₹3.6 lakh fee. Without the made-up opening stock (the every-year figure): 1.57% of sales, -96.2%, ₹22.2 lakh, 6.2x the fee. Stock-outs -17%. Cost: about 20 owner requests and 9.6 moves per shop per week; ₹29 net saved per move.
- REPORT.md: new section "Calibrated distributor backtest" (legacy section untouched); `evals.report --only backtest` rebuilds the report from saved results.
**Not done / next step:** the in-memory agent can count a holder's yes twice across re-plans (Codex PR review 4, `agent/agent.py`), so moves may be slightly overstated; fix in the agent, then re-run. Delivery lag (moves land on the shelf the same day here), a distributor-only ledger and receipt cohorts are follow-ups. The dashboard's evals.json still shows only the legacy backtest.
**Decisions:** none new (eval-only change).
**Gates:** backend ruff ✓, pytest 196 passed, 258 skipped, 17 pre-existing DB setup errors (same on main; no local Postgres) · android, web not touched · reviewed by codex ✓ (plan + diff), gemini ✓ (plan only)
**Blockers / questions for Daivik:** none. The deck can quote the every-year figure (1.57%, -96%, ₹22 lakh, 6x the fee) as Synthetic, with the owner-request load next to it.

---

## 2026-12-13 06:00 · p34a Spoken quantity saved as 1 ("5 lays ke packet") · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p34a-qty-fix · see PR
**Done:**
- `capture.parse_answered`: the rule parser's lines win, quantity included. The model only adds items the rules missed (no shared candidate id, not a mention taken back), and gives the count only where the rules heard none right before the item ("maggi, four packets"). Rules find nothing: the model's lines as before.
- Labels without a migration: each `Line` has `source`; `counter_line.parser` is stored per line; a bill says "rules" if the rules decided any of its lines (`capture_flow.pool_parser`, on the lines the checksum used).
- Rule parser: Hindi 11 to 20 (romanised and Devanagari), more Devanagari spellings (छे, छः, पाँच), apostrophes join words ("Lay's" is "lays"), a number before rupaye/ka/wala is a price, a cancel only takes back an item said within three words.
- LLM prompt: number words and digits are quantities, with one example.
- Evals: rules / the app (combined) / model first on the same answers, plus the 5 Dec result kept as `capture_llm_before_34a.json`. UPI bills saved correct 203 / 207 / 184 / 141 of 224; saved wrong without warning 1 / 0 / 0 / 2; wrong without the checksum 53 / 51 / 66 / 101. Script text: 23 / 24 of 30.
- Tests: quantity cases, merge cases from both reviews, a Postgres counter test (model says 1, words say 5, Rs 50 saves 5 Lay's), eval replay test.
**Not done / next step:** NIM was slow this run (158 of 300 answers past the 2 s timeout), so the model added only 7 lines; worth checking the timeout on the S24. Re-test "5 lays ke packet" on the S24 after deploy.
**Decisions:** none new (no schema or API change; openapi unchanged).
**Gates:** backend ruff ✓, pytest 190 passed, 258 skipped, 17 errors (no Postgres on this Mac; the same 17 on main; CI runs them) · web lint, typecheck, test (60), build ✓ · android not touched · reviewed by codex ✓ and a reviewer subagent (Gemini gave no answer)
**Blockers / questions for Daivik:** none.

## 2026-12-12 17:30 · p33c Judge-first dashboard UX (D1 to D9, D10, D13) · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p33c-judge-ux · see PR #86 (the Android items S1 and S2 landed separately in #85)
**Done:** plan in `docs/reviews/2026-12-12-ux-simplify.md`, approved by Daivik ("yeah do it").
- D1: one "Demo data" note in the header (links to Settings, Simulated; `?view=simulated`); the per-page and sidebar Synthetic chips are gone.
- D2: the seed distributor is "Nandi Distributors"; the guard reads `is_synthetic`.
- D3, D4, D5: WhatsApp labelled once per table and feed; no tag on stamps, stops, the drafts list or "Not asked again". The "Approved to move" total keeps one tag and "Includes demo answers"; the open draft and its PDF keep their line; trace lines say "demo answer from the dashboard" and keep `simulated`.
- D6: the route book says what Stockbridge does and gives a state-aware "Start here" line whose main button is the real next step (Run agent, Answer for owners, See the van route). D7: "Say yes to all" in the owners sheet, sent one at a time through the same demo answer path.
- D8: recoveries no longer list WhatsApp escalations ("Recovered from to ."), backend filter plus a web guard. D9: Agent log, Stock by shop, What-if, Results (URLs unchanged). D10: main nav is Route book, Overview, Approvals, Documents, Delivery. D13: runs of 3+ log lines of one kind fold into one expandable line.
- ADR-042 added; AGENTS.md section 5 and the README follow it.
- Screens: `docs/screens/p33c/before/` and `after/` (1440 and 390 px; `counts.json` in each).
- Tags after one demo round, 11 pages: before 76 Simulated + 19 Synthetic in page content + 22 in the header and sidebar (117). After: 9 Simulated + 7 Synthetic (6 are the evals' number sources), plus one "Demo data" note per page. Codex review (`docs/reviews/2026-12-12-p33c-pr86-codex.md`): all six findings fixed (demo-neutral wording where a yes came from the demo panel, answer sheet stays mounted across a re-plan, Say yes to all keeps its alert, Start here waits for the cycle, timeouts counted apart, Settings view in the URL).
**Not done / next step:** the "should" and "could" items D11, D12, D14 to D20 wait for after 15 Dec. E2E specs updated for the new names but not run (they need a throwaway API).
**Decisions:** ADR-042 (Daivik, 12 Dec).
**Gates:** backend ruff ✓, pytest 430 passed ✓ (local disposable Postgres) · web lint, typecheck, test (60), build ✓ · android not touched · openapi unchanged · reviewed by codex: see PR
**Blockers / questions for Daivik:** none.

---

## 2026-12-12 · p33d App judge UX: real shop Home, fewer demo tags · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p33d-app-judge-ux · #85
**Done:**
- **S1 shop Home** (`android/app-shop/.../shop/home/`): replaces the placeholder. Offers waiting (opens Requests), today's bills with count and total and "N bills need your answer" (opens Bills), one big **Start counter** button (bills still sending are counted too), then "More tools" with Khata, Reorder, Weekly report, Manual mode and Settings. Reads the existing `InboxViewModel` and `BillsViewModel` (no new endpoints); per-card loading, error (with Try again) and empty states; four `@Preview`s; `HomeCardsTest` for the mapping. Tabs are switched with `navigateTopLevel`, never pushed.
- **S2 and the tag rule (ADR-042, added by the web agent on `p33c-judge-ux`):** dropped the Stock "Synthetic sales" chip, the delivery "Synthetic route" chip (R1) and the per-row Simulated chip on the Bills list (S3). The weekly report now has one data-driven footer line on the shared card (synthetic, simulated UPI, or both); `ReportWordsTest` rewritten for it. Delivery Settings gets one "Demo data" line, since the delivery app has no About. Kept: Counter demo tools and simulated payment, Manual payment panel, bill detail, offer detail and history, Khata reminder, sign-in code line, About and Settings lists.
**Not done / next step:**
- Screenshots need a device or emulator (none on this Mac): take Home (ready, empty, loading, error) and the report footer on the S24.
- Should/could items left: S4 "Fill demo code" chip, S5 short consent summary, S6 "Stock offers" naming, R2 plan-change banner wording. Broad string shortening not done beyond Home.
**Decisions:** none new (follows ADR-042).
**Gates:** android CI (spotless, lint, unit tests, assemble) ✓ on GitHub (run 48964260432) · backend and web not touched · reviewed by codex ✓ (`docs/reviews/2026-12-12-p33d-app-judge-ux-codex.md`): fixed ktlint, queued bills on Home, "Simulated UPI" source text on the Bills list, report footer wording, delivery demo line only for a synthetic route
**Blockers / questions for Daivik:** none.

---

## 2026-12-12 07:30 · p33a Submission pack: merge, live links, MSME answer, judge pass · Daivik's Mac (Claude Code, runner)
**Branch / PR:** p33a-submission-pack · see PR
**Done:**
- Merged main. The public-copy decision is now **ADR-041** (main has ADR-039 Glide and ADR-040 Render); references fixed in PUBLIC_REPO.md, CHECKLIST.md and the earlier PROGRESS entry. AUTOPILOT queue: 31 done (#82, #83), 32 done (#79, #80, #81), 33 running.
- Live links filled: dashboard https://stockbridge-three.vercel.app (Nanda Kumar, 9000000001, code 123456, Simulated) and API https://stockbridge-api-ur2b.azurewebsites.net (`/v1/readyz` answered ok with database and schema current; the Vercel `/api/v1` rewrite too). README links table, deck slides 7 and 12, CHECKLIST field 10, FOOTAGE, deck README.
- Form field 7 (MSME owners): honest "NA" plus desk-research sources (booklet, AICPDF as reported by KNN, Outlook Business, Madhyamam, South First; ONDC newsletter) and a plan to talk to kirana owners in Bengaluru before the finale. No interviews invented.
- SELF_SCORE: T1 raised to 2 (deploy linked; note: the rubric names a `.tech` domain, this is `vercel.app`); T3 stays 1 (needs the S24 run and the video). Now 20 at 2, 9 at 1.
- Codex judge pass (`docs/reviews/2026-12-12-p33a-judge-codex.md`), fixed: checksum overclaim (residual 1 or 2 of 224 now shown), onboarding payback maths (₹283 per active shop, about 4 months; MARKET.md section 9 corrected too), "most payments by UPI" (now PayNearby's 61% UPI + Aadhaar banking, cash 37%), "routes never wait on each other" (removed; the worker runs claimed cycles one after another), selling-rate window (14 full days), slide 4 S24 claim (now future tense), slide 5 picture labelled as an earlier run.
- Deck rebuilt: 12 pages, 1.6 MB; only the four allowed placeholders left in the PDF text.
**Not done / next step:**
- Codex findings not fixed (not cheap): a speech eval on real recorded clips (T2, C1); tie the backtest's ₹3,131 avoided expiry (40 shops, 90 days) to what the distributor pays; a route-level Punjab market count (distributors × routes × shops); re-capture slide 5's day book from the demo-story run so the picture matches the text.
- Humans: `<YOUTUBE_URL>` (footage and cut), `<SHOP_APK_URL>` and `<DELIVERY_APK_URL>` (release builds on a public link), `<PUBLIC_REPO_LINK>` (public copy, made last). Then rebuild the deck.
- The live dashboard is shared: a judge pressing Run agent changes the demo state. Reset before the video and the finale (not done here).
**Decisions:** ADR-041 renumbered from ADR-039 (content unchanged).
**Gates:** docs only: backend, web and android not touched, not run · deck PDF checked (12 pages, slides 5, 7, 10, 12 looked at) · reviewed by Codex ✓ (judge pass)
**Blockers / questions for Daivik:** HUMAN: the four placeholders above; confirm the field 7 answer reads right to you.

---

## 2026-12-12 · p31b Render free plan as the fallback API host · Daivik's Mac (Claude Code, autopilot runner)
**Branch / PR:** p31b-render · see PR
**Done:**
- `render.yaml`: one free web service in Singapore from `backend/Dockerfile`, health check `/v1/readyz`, auto-deploy off (deploy by hand outside the demo: the old and new instance overlap), every variable `sync: false` with no values. One Uvicorn worker (the image CMD); no migration on start.
- `app/config.py`: a blank variable takes the default when the default isn't blank, so an unfilled Render field can't crash the start or empty `DEMO_OTP`. Test `tests/test_settings_blank.py`.
- `docs/DEPLOY.md` §2b (Render, marked fallback): steps, variables and where each comes from, Vercel URLs, demo-day wake rule. `DEMO_OTP` is `123456` everywhere (matches the sign-in hint).
- ADR-040: Render free is the fallback if Azure is unavailable.
**Not done / next step:** follow-up from the Codex review: in demo mode the fixed code should sign in only synthetic tenants (pre-existing; ADR-040 consequences). Memory under 512 MB was not measured (the coordinator switched back to Azure first; skipped). Measure it in Render's Metrics tab if the fallback is ever used.
**Decisions:** ADR-040.
**Gates:** backend ruff ✓, pytest 429 ✓ (throwaway local Postgres 16) · no API change, openapi untouched · android, web: not touched · reviewed by codex (see PR).
**Blockers / questions for Daivik:** HUMAN (Daivik or Amogh): Azure subscription; only if it fails, create the Render Blueprint (DEPLOY.md §2b).

---

## 2026-12-12 04:30 · p32c Glide page changes (core cut) and see-through controls · Daivik's Mac (Claude Code, autopilot runner)
**Branch / PR:** p32c-glide · #81
**Done:**
- **Glide in the shop and delivery NavHosts:**
  - the new page slides in as a solid page; the page under moves left 28% under a 20% scrim;
  - back reverses it with the leaving page on top;
  - one critically damped spring (1.0, 270), settling to the pixel, in `design/tokens.json` `motion.glide`;
  - all six NavHost lambdas set, with predictive back linear.
  - The code is in `core/designsystem/.../Glide.kt`.
- **Tabs fade** instead of sliding. The tab bar lives in each tab page, so there is no layout jump.
- **Safety:** back acts only on the page on top, leaving pages take no taps, and deep links simply appear.
- **Shared elements no longer fly** (ADR-039).
- **Outlined buttons, fields, segmented choices, steppers and number tiles** are filled with `card`. "Share as image" was see-through.
**Not done / next step:**
- Follow-ups after selection: onboarding and sign-in Glide, the press scale, guarding a quick double tap, and onboarding back following the finger.
- Amogh's 10-line checklist is in #81.
**Decisions:** ADR-039 (Glide; no shared-element movement, by Daivik's choice).
**Gates:** android CI on #81 (see its checks; no SDK on this Mac) · web untouched (tokens only: generated web files unchanged, web CI green) · plan reviewed by a subagent (confirmed by the coordinator), diff reviewed by Codex (blockers fixed)
**Blockers / questions for Daivik:** HUMAN (Amogh, phone): the #81 checklist.

---

## 2026-12-12 00:50 · p32b Android fixes (review findings A1 to A6, phone findings B1 to B6) · Daivik's Mac (Claude Code, autopilot runner)
**Branch / PR:** p32b-android-fixes · #80
**Done:**
- **Money (A3, A4):**
  - Unanswered PhonePe, Paytm and BHIM alerts wait in a list until the owner answers each one. An alert overtaken by the next payment, or by words past its 30 s window, goes to Manual on Yes.
  - A hidden Manual takes no payment.
  - An offline bill refused with `payment_used` now fails for good. It keeps its items and amount and shows in Bills, with why and a Done button. The Counter tells the owner.
  - Offline, the next customer's payment no longer stays under a queued bill (found by the plan review).
- **Consent (A2):** Manual, sign-out, another shop, or a no landing in Manual or while Paused ends as Off or SignedOut. The mic never opens again without the owner's Start.
- **Crash (A1):** a dropped or closed speech socket hands over to the phone's recognizer.
- **A5:** hold to talk falls back on errors 12 and 13.
- **A6:** the phone's own question is not taken as heard words.
- **B1 to B6:** back arrows in sign-in, centred answer chips, ledger lines that scroll (`ledgerPaper(ScrollState)` and `ledgerPaper(LazyListState)`), the delivery menu anchor, the app's own ground behind both apps (the grey flash), and share `ClipData`.
- The new-day card says what a No does after ADR-038.
- No transition or animation changed.
**Not done / next step:**
- Glide page motion is task 32c, branch `p32c-glide`, stacked on this branch. The test apps are built from that branch, so one install covers both.
- Follow-up: hold several "nothing heard" payments on the counter (plan review point 2).
**Decisions:** none new.
**Gates:** android CI run 48854457434 ✓ (spotlessCheck, lint, testDebugUnitTest with 333 tests, assembleDebug; Text() grep clean; no SDK on this Mac) · backend and web: untouched · reviewed: Codex out of quota, Gemini empty, fresh reviewer subagent for the plan and the diff (`docs/reviews/2026-12-11-p32b-plan-decision.md`, `2026-12-12-p32b-pr-decision.md`). Unit-test tasks now have an 8 minute limit (the first run hung until GitHub cancelled it).
**Blockers / questions for Daivik:** HUMAN (Amogh, phone): the 14-line checklist in #80.

---

## 2026-12-12 04:30 · p33a Submission pack, the parts without footage (paused) · Daivik's Mac (Claude Code, autopilot runner)
**Branch / PR:** p33a-submission-pack · no PR yet (paused by Daivik: the pack waits until the main app is finished)
**Done (drafts):**
- **Deck, 12 slides:** `docs/submission/stockbridge-deck.pdf` and `.pptx` (image-based), source `docs/submission/deck/deck.html`, build `docs/submission/deck/build.mjs` and its README. Every number labelled (Verified, Our estimate, Industry estimate, Synthetic, Indicative, Local laptop, Pending) with a source line. Android stills are emulator captures, said so.
- `video/VOICEOVER.md` (3:00, six beats, word budget, number sources) and `video/FOOTAGE.md` (clips F01 to F10 for one session).
- README for judges: summary, links table, architecture, run steps, Simulated integrations table, AI tools; test count 427.
- `docs/round2_requirements.md` (the real form), `docs/submission/CHECKLIST.md` (answers per field; MSME answer left `<TBD>` for Daivik), `docs/submission/SELF_SCORE.md` (no 0s; 19 at 2, 10 at 1), `docs/submission/PUBLIC_REPO.md` and ADR-041 (clean public copy at the end).
**Not done / next step:** when resumed: rebase on main; refresh numbers and screenshots that changed (S24 stills if they exist); run the one Codex judge pass on the deck PDF text and README (`scripts/ask-codex.sh judge ...`), fix what's quick, write `docs/reviews/<date>-p33a-pr-decision.md`; open the PR. Then footage, the Remotion cut (33b), the placeholders and the public copy.
**Decisions:** ADR-041 (public copy, fresh history, made last).
**Gates:** docs only: backend, web and android not touched, not run · deck PDF checked page by page with pdftoppm, PPTX validated · relative links checked · design hook clean but one advisory (Kalam red is large text) · Codex judge pass: not run yet
**Blockers / questions for Daivik:** HUMAN: field 7 (MSME conversations) answer; the deploy (`<LIVE_DASHBOARD_URL>`); footage per `video/FOOTAGE.md`; public APK links; the public copy on the final day.

---

## 2026-12-12 01:30 · p32a QA and performance, backend and web · Daivik's Mac (Claude Code, autopilot runner)
**Branch / PR:** p32-qa-backend-web · #79
**Done:**
- **Reviews** of backend, web and android; every backend and web finding checked in the code: `docs/reviews/2026-12-10-qa-decision.md` (fixed, listed, and six Android findings for the A track).
- **Backend fixes, each with a test:** units reserved for an approved move are no longer "at risk" (a second Run agent asked again for them); a demo-panel bill takes the words it stands in for, so the 0:20 fallback no longer breaks the 0:38 question; offers are never born expired once the real clock passes the pinned van day (a default reset made on 11 Dec broke on 15 Dec); the accountant no longer reads selling rates in reorder lines; a retry of an owner's answer that waited on the lock gets its stored answer, not a 500; counter chatter is no longer shown as "the language model didn't answer"; `GET /v1/users` reads scopes once.
- **Web fixes:** the route book can't stick on "starting" after Run agent; the live bar falls back to the event stream in about 15 s when a firewall swallows the socket; a failed background read keeps the page and heals by itself; the first `ready` reads the pages again; focus returns when a sheet closes; smaller ones in the decision file. `web/e2e/p32.spec.ts`, screens `docs/screens/p32/`.
- **`docs/PERF.md`:** local timings of every endpoint, two runs; script `backend/evals/perf_local.py`.
- **Production build** with `BACKEND_URL` and `NEXT_PUBLIC_WS_URL` as in DEPLOY.md section 3: sign-in, live socket, SSE fallback and all Playwright specs but p26 ran against it.
- **CI:** new `e2e` workflow: the dashboard's agent run on a throwaway Postgres.
- **After the coordinator's review (ADR-038):** an approved move that never left (a No or no answer about its new van day, or no report) is cancelled by the worker's sweep once its van day is over, so its units are at risk again and a recovery run plans them. Goods in the van, open questions and today's unanswered counts are never touched; a real route frees stock between 8 am and 9 pm. A fresh reviewer's round on that fix: a refused yes is never reused, stock freed during an open run is planned when it ends, an old count holds nothing. `tests/test_never_left.py` (12 tests, each guard broken on purpose once). Also: delivery warns when the plan can't be re-read; a model "no items" with rule lines is not a fallback.
**Not done / next step:** task 32b (`p32b-android-fixes`, Daivik's Mac) takes Android findings A1 to A6; then the S24 checks, release builds and the freeze tag. Listed in ADR-038: a No to a new day is not remembered; the sweep has no index of its own. `p26.spec.ts` needs a day worked on by the delivery app, so it was not run.
**Decisions:** ADR-038. No migration, no contract change.
**Gates:** backend ruff ✓, pytest 427 ✓ (throwaway Postgres) · evals offline run ✓ · contract ✓ · web lint, typecheck, test 58, build ✓ · Playwright 26/26 on the production build ✓ · CI ✓ · android: not touched, not run · reviewed by agy ✓ and two fresh reviewer agents ✓ (codex out of quota until 12 Dec, 02:48): `docs/reviews/2026-12-11-p32a-pr-decision.md`
**Blockers / questions for Daivik:** HUMAN: choose `DEMO_OTP` for the deploy. The sign-in page prints 123456 (DEPLOY.md section 3).

---

## 2026-12-08 00:30 · p31a Integration, demo seed v2, failure drills (no outside logins) · Parv's Mac (Claude Code, autopilot runner)
**Branch / PR:** p31-integration · PR opened by this run
**Done:**
- **Deploy files, not deployed:** `backend/Dockerfile` (uv, non-root, one worker, health check, proxy headers) and `.dockerignore` (no `.env`, no service-account JSON); CI job `image` builds it, migrates an empty Postgres with it and checks `/v1/readyz`; `web/vercel.json` (bom1); `docs/DEPLOY.md` with the exact `az`, `alembic`, `vercel` and Gradle commands. Android release/demo builds already read `-Pstockbridge.azureUrl` (checked: BuildConfig carries it; empty = Local).
- **`GET /v1/readyz`:** 503 when the database is down or its migrations are behind the code (`schema_current`). `/healthz` stays liveness.
- **Demo seed v2:** demo line 2 is "ek surf ek good day de do" (asks about Surf). `tests/test_demo_story.py` pins every beat from a reset (₹5,018 at risk, bread refused + brand claim, Horlicks 9 = 6 Manjunatha + 3 New Hira, Manjunatha's ₹6,240 of ₹8,000, Good Day clearance, Only 3 → New Hira +3 with Sri Sai not asked again, Mahaveer's no remembered) and that reset twice is identical. DEMO_SCRIPT and PRD numbers corrected to the seed (6/3, not 7/2).
- **`scripts/demo-reset.sh`:** one command (API mode with readiness check; `--db` for a disposable database, refuses Supabase). Run twice on a throwaway T7 Postgres after an agent cycle: 29 tables identical, event cursor 26 → 27 → 28.
- **Failure drills:** `scripts/run-drills.sh` (skips fail), all 7 pass; `docs/FAILURE_DRILLS.md`. New recovery lines: a sale sent late from the outbox, a bill settled by one tap. New `GET /v1/routes/{id}/recoveries` (office only) and a **Recoveries** list on the Day book (screens `docs/screens/p31/`).
- **Simulated audit:** README list completed (khata reminder, demo lines, delivery OTP, demo reset); shop app's Simulated list gains Demo reset.
- **Demo-crash review** (`docs/reviews/2026-12-07-p31-demo-crash-decision.md`): readiness, consent (Auto paused until the customer agrees), fallback without a payment reference, no picker, per-move driver counts fixed in code or script.
- **Parent's round (4 P0 + 1 P1):** reset and seed refuse anything but a synthetic demo database (tenant check before any delete, first seed refuses a real tenant, `DEMO_RESET_ENABLED` second switch, seed CLI and `--db` need `DEMO_MODE=true`); recursive `.dockerignore` + CI decoy-credential check + build from `git archive`; Auto never starts the mic from Off (owner's Start only; a new sign-in is not a reopened gate), script starts in Manual with Start and Stop cues; seeded un-onboarded helper shop Sri Venkateshwara Provisions for F8. Backend 405 passed; Android gates passed.
**Not done / next step:** Manual's "Waiting to send" stamp after sync (Android); then part b on devices.
**Decisions:** none new (ADR-010 covers one worker).
**Gates:** backend ruff ✓, pytest 401 ✓ (throwaway Postgres; 392 before this task) · contract ✓ · android spotlessCheck lint testDebugUnitTest assembleDebug ✓, Text() grep clean · web lint, typecheck, test 53, build ✓ · Playwright p31 ✓ · drills 7/7 ✓ · reviewed by codex ✓, agy ✗ (empty answers)
**Blockers / questions for Daivik:** HUMAN: Azure deploy, Vercel deploy, the .tech domain, migrations 0006–0010 on shared Supabase (DEPLOY.md §1), the S24 DEMO_SCRIPT run with timings, the S24 parts of drills a, b, c, d, f, g.

---

## 2026-12-07 23:45 · p24c Shop polish round 3 (demo lines, polish pass, baseline profile) · Parv's Mac (Claude Code, autopilot runner)
**Branch / PR:** p24c-shop-polish · PR opened by this run
**Done:**
- **Demo panel on the server's demo lines** (ADR-037): `GET /v1/counter/demo-lines` (now with `paid_paise`), radio rows, amount pre-filled, sends `demo_line` with no words, no `typed`, no payment reference. Works with both consents off and in Manual mode (emulator: bill ₹38 Paid with mic and alerts consent withdrawn). Demo lines are parsed by the rules only (the LLM had read "do maggi" as one). Panel folds by default.
- **Money (review P0):** Simulated payments are refused outside demo mode on `/payments/notification` and `/sales`.
- **Polish:** M3 Expressive spring nav transitions (slide + fade from `motionScheme`, explicit predictive-back pop, none under reduced motion); `SharedTransitionLayout` with per-destination scope, shared papers bill row → bill, request card → offer, stock row → item (`sharedPaper`, no-op in previews/reduced motion); `StrikeRewrite` / `RewrittenAmount` (khata balance); stamps in title case, confirm haptic under reduced motion; `animateItem` on bills, stock, khata, history; item screen error state with Retry; steppers use the button shape (no circles); "1 bill" plural; motion-scheme specs for heard lines and the offer button.
- **Baseline profile** generated on the emulator (`app-shop/src/main/generated/baselineProfiles`, merged into main so `release` and `demo` ship it).
- **Jank (emulator, 60 Hz, host GPU):** debug 11.2% janky (p90 31 ms) → demo build with profile 8.5% janky (p90 19 ms, p99 32 ms). Cold start `am start -W`: 205–232 ms with the profile, 177–369 ms without (noisy).
- Screens: `docs/screens/android/shop/p24c/` (demo line picked/paid light+dark, bills, stock light/dark, shared-element recording).
**Not done / next step:** S24 at 120 Hz (HUMAN); reviewers' top 10 items 3, 4, 6, 7, 8, 9, 10 (see `docs/reviews/2026-12-07-p24c-top10-gemini.md`); demo send retry reuse of its key; fade-only tab switches; seed bill detail from the row; #75 leftovers all still open (khata read-back token, login id on outbox rows, answered state after restart, deep link through rotation, receipt only for the suggested van day, report image retention, CounterService test, delivery leftovers).
**Decisions:** ADR-037.
**Gates:** backend tests ✓ (391, ruff clean) · contract check ✓ · android build ✓ (spotless, lint, unit tests, assemble; Text() grep clean) · web lint/typecheck/test ✓ (53) · reviewed by codex/agy ✓ (docs/reviews/2026-12-07-p24c-pr-decision.md)
**Blockers / questions for Daivik:** none. HUMAN (S24): 120 Hz jank, haptics, predictive back feel, demo panel on stage.

---

## 2026-12-07 16:00 · p24b Shop polish round 2 (correctness first) · Parv's Mac (Claude Code, autopilot runner)
**Branch / PR:** p24b-shop-polish · #75
**Done (value order: consent and money first):**
- **Consent under the lock** (ADR-036): `/sales` with any consent, `/counter/{id}/heard` and `/payments/notification` return a stored response only after the consent guard under the route lock. `/heard` closes a waiting real payment only while the alerts consent is live. Test: mic consent withdrawn during the parse, replay refused.
- **Server-owned demo lines:** the exemption takes only a server demo line by number (`demo_line`, `GET /v1/counter/demo-lines`), in demo mode, as a Simulated bill with no payment reference; `typed` is ignored. A committed `/sales` retry returns its stored bill (the total is checked only for a new write). Stored `/answer` replies are masked on replay (parent's round: three P0s fixed).
- **No foreign lot ids to a shop:** `RequestOut.lot_id` and `DocumentOut.lot_id` become a stable stand-in for another shop's lot; `request.*` events carry `lot_id` only for a give. Office unchanged.
- **`/khata/heard` needs its read-back** (`read_back` equal to the parse, else 409 `read_back_required`).
- **Shop app:** heard words, payment posts, held-payment retries and their outbox rows go as the login that captured them (`enqueueFor`); a final result for a login that ended is dropped. Device (FCM) registration retried when the network returns (same login only). Daily expiry alert includes lots with no sales history that expire within the week.
- Device recognizer bound to the login: already covered by #74's `GuardedStart` (no new code).
**Not done / next step:** prompt 24's polish pass (motion and shared elements, baseline profile, Perfetto, reviewers' top 10); outbox rows bound to the login id (Room migration); answered state after restart; deep link through rotation; receipt only for the suggested van day; report image retention; CounterService Robolectric test; delivery leftovers (mixed-drop split, two phones at one stop, driver push and socket scope, code tied to the JWT secret).
**Decisions:** ADR-036.
**Gates:** see the PR body (backend 391 passed, ruff clean; contract check; android gates; web lint/typecheck/test 53).
**Blockers / questions for Daivik:** none new. HUMAN (S24) items from #74 stand.

---

## 2026-12-07 15:30 · p24 Shop polish + carried leftovers · Parv's Mac (Claude Code, autopilot runner)
**Branch / PR:** p24-shop-polish · PR opened by this run
**Done (leftovers first, in value order):**
- **EventStreamTest deterministic** (the CI flake): the snapshot test waits for the handler, not the `Syncing` state; tests on `Waiting` hold the backoff and end it themselves.
- **Reschedule Yes/No card** (c3, ADR-030/031/035): backend sends `reschedule` to the shop's stream, push and inbox; the app shows item, missed van, new van, Yes (all) or No. Partial answers refused on the phone too.
- **One login id per sign-in** (ADR-035): `sid` claim + `SessionOut.session_id`; `StoredSession.loginId`; consent reads, Manual parse and save sent as the captured login to its own server; Sarvam socket on the bound server; last mic check inside `MicAudioSource`; a late parse never lands in a later draft; notification tags carry the login; sign-out awaits the clear; stock refresh checks the login inside the state update.
- **Money and data:** `/sales` replays that reference a payment are decided after the consent guard; `ManualSaleIn.typed` (only typed demo words skip the mic consent); khata `client_key` (migration **0010**); sent-order lookup by van day; wrong code retried with the same key spends one try (server and app); dashboard line "N units in the van now".
- **#63 P1s:** claimed cash-close lines can't come back from a stale read; a failed close releases its claim; a late Simulated result keeps a queued bill.
- **Smaller:** no 2-minute grace on an open mic's re-check; no answer after an offer's deadline; zero-bill week shows savings; one line when nothing needed a tap.
- Screens: `docs/screens/android/shop/p24/` (previews rendered: light, dark, Hindi, 200%).
**Not done / next step (for task 31 or a follow-up):** the prompt's own polish pass (motion, baseline profile, Perfetto, reviewers' top 10) was not reached; CounterService Robolectric test; device registration retry on reconnect; deep link through rotation; answered state after a restart; expiry alert with no sales history; report image retention; receipt only for the suggested van day; mixed drop split; two phones counting one stop; push/socket scope for the assigned driver; code tied to the JWT secret; giver's `lot_id` in `RequestOut`; `/khata/heard` direct write (Codex plan P0 4). Merged counts at one door already fail safe (driver recounts).
**Decisions:** ADR-035.
**Gates:** backend tests ✓ (384, ruff clean) · contract check ✓ · android build ✓ (spotless, lint, unit tests, assemble; CI Text() grep clean) · web lint/typecheck/test ✓ (53) · reviewed by codex/agy: see PR
**Blockers / questions for Daivik:** migration 0010 must be applied to the shared database on merge. HUMAN (S24): the reschedule card with two real owners, the open-mic stop when the network drops, push tags after a re-sign-in.

---

## 2026-12-07 14:00 · p26 Delivery confirm and re-plan · Parv's Mac (Claude Code, autopilot runner)
**Branch / PR:** p26-delivery-confirm-replan · PR opened by this run
**Done:**
- **Backend** (`backend/app/agent/handoff.py`, `app/api/delivery.py`, migration `0009`):
  - `POST /stops/{id}/count` (the plan's driver only; admin 403): one line per move, batch checked, papers handed over; waits for the owner; recount supersedes; never above the agreed number.
  - `POST /stops/{id}/owner-answer`: the owner taps Confirm or Not right, or the driver sends the 4-digit code the owner read out. Every answer names its count (`submission_id`, a `handover` row) and is checked under the route lock; a stale one is 409 `count_changed`. The code (HMAC of the submission, never sent to the driver) lives 30 min, a door gets 5 tries per van day kept in the database, and the answer closes it.
  - `GET /shops/{id}/deliveries` (owner): the waiting count with the code; `delivery.updated` push to owners.
  - Confirm moves stock at both ends; a short pick-up releases budget and rebuilds the day; a short drop is a discrepancy; zero picked cancels the move.
  - Not right and failed drops of picked-up moves go through the c3 flow (`owner_refused` reason); `/fail` checks the plan's driver.
  - Delivery plan read in one repeatable-read snapshot, with `counted` per stop and `handed_over` per paper.
  - Tests: `tests/test_delivery_confirm.py` (13). Contract and clients regenerated.
- **Android `:feature:route`**: the stop screen counts (stepper, batch tick, papers), waits for the owner (code entry), shows the outcome stamp; Problem at this shop (closed, owner away, refused); outbox for the count when offline; re-plan notes in plain words; day end card; a reported stop is over for today and its drop is held. Task 25 leftovers: leg identity, co-located pin chooser, pre-event 404 dropped, staleness outside the refresh lock, empty day keeps the slip, same driver re-sign-in.
- **`app-delivery`**: route push bound to the signed-in driver and route (builds without google-services.json); notification permission asked after sign-in; placeholders removed.
- **`app-shop` + `:feature:requests`**: "Count to confirm" (inbox note, push, deep link `stockbridge://shop/{shop}/deliveries/{stop}`), the code to read out, Confirm with haptics, Not right with a check.
- Emulator run against a local API (throwaway Postgres, port 5436), both apps on one emulator: owner tap, code path (wrong code then right), shop closed, held drop, short pick-up re-plan note, short drop, day end. Screens: `docs/screens/android/delivery/p26/`, `docs/screens/android/shop/p26/`.
- Bugs found on the emulator and fixed: a failed stop came back as "Next"; its drop stayed "Next" with nothing in the van; the driver's own count showed as a re-plan note; the shop's count note did not refresh on return.
**Review round 2 (parent's Codex):** P0s 1 to 3 fixed (answer bound to its submission, code persisted with expiry and a per-door cap, admin can't count). P0 4 (giver debited at pick-up) kept by the parent's ruling: the giver's owner confirms the pick-up. Task 24: show in-van units on the dashboard.
**Not done / next step:** a mixed drop (one line picked, one pick-up failed) is not split yet; S24 checks (two phones at one door, haptics, sunlight). Shop-app reschedule Yes/No card (c3 leftover). Socket scope for the assigned driver.
**Decisions:** ADR-034 (the hand-over at a stop).
**Gates:** backend tests ✓ (378) · android build ✓ · web build ✓ · reviewed by codex/agy ✓ (docs/reviews/2026-12-07-p26-pr-decision.md)
**Blockers / questions for Daivik:** the c3 failed-stop flow gained `owner_refused` and handles failed drops of picked-up moves (additive; see ADR-034).

---

## 2026-12-07 01:35 · p23 Shop stock, khata, reorder, report · Parv's Mac (Claude Code, autopilot runner)
**Branch / PR:** p23-shop-stock-khata · #72
**Done:**
- **Backend** (`backend/app/api/shopview.py`, `shopbooks.py`, `bills.py`):
  - `GET /shops/{id}/stock`: the shop's own twin, fates as the agent, café helper count-only;
  - `GET /shops/{id}/weekly-report`;
  - `POST /shops/{id}/khata/parse`, a read-back that writes nothing and needs mic consent;
  - khata `?customer=` and `since`;
  - reorder send with an exact, locked over-budget override;
  - a bill edit on khata adds a linked adjustment.
  - Tests: `tests/test_shop_books.py`. Contract and clients regenerated.
- **Android `:feature:stock`:**
  - Stock tab by urgency with cover bars and fate tags, plus the Expiring and Running low filters;
  - item detail with batches and "what Stockbridge is doing about it";
  - the helper's stock check, which posts a StockCount or saves it in the outbox when offline;
  - the daily 9:00 expiry alert (WorkManager + Hilt). Its link opens Stock on Expiring.
- **Android `:feature:books`:**
  - Khata: list, customer page, new udhar by voice (read-back) or tap, Got paid with paise, a Simulated reminder;
  - Reorder: budget bar, one stepper per item, take-back marked, "Send anyway" for the exact overage, never queued offline;
  - Weekly report, labelled synthetic, with Listen and "Share as image".
- `app-shop` wiring: routes, deep link, alert schedule. English and Hindi strings, previews, unit tests.
- Emulator run against a local API (throwaway Postgres on the T7, port 5435):
  - Stock, item, the stock check, khata (live write), customer page, Reorder and the report, in light and dark;
  - the alert worker ran and posted "1 item needs you this week: Bread", and tapping it opened Stock on Expiring.
  - Screens are in `docs/screens/android/shop/p23/`.
- Bugs found on the emulator and fixed:
  - owner checks compared `shop_owner` with the stored `SHOP_OWNER`;
  - the alert link reopened a saved item screen;
  - the alert worker had no Hilt module.
- Parent's review round: at most one sent order per shop and van day (server, under the shop lock), and reopening Reorder shows the receipt. A shelf read is bound to its session, so an owner's late read never reaches a café helper. The weekly report and its shared card say "Simulated" when any bill was simulated UPI.
**Not done / next step:** task 24. First: khata replay after the 7-day idempotency expiry (a durable mutation id on the khata entry, with a per-shop unique constraint). Open P1s are in `docs/reviews/2026-12-07-p23-pr-decision.md`:
- an alert for shops with no sales history;
- a report week with zero bills;
- a retryable receipt lookup after `already_sent`;
- a retention window for shared report images;
- a stale-token check in the stock refresh.
**Decisions:** ADR-033 (shop stock view, weekly report, exact budget override, khata read-back, khata adjustment on bill edit).
**Gates:** backend tests ✓ (365) · contract check ✓ · CI Text() grep ✓ · android build ✓ (280 unit tests, lint, spotless) · web build ✓ (52 tests) · reviewed by codex/agy ✓ (2 rounds)
**Blockers / questions for Daivik:** HUMAN: S24 checks (voice khata in shop noise, the 9:00 alert on a locked phone, sharing the report image to WhatsApp, haptics). Hindi strings need a native read.

## 2026-12-06 23:10 · p25 Delivery route · Parv's Mac (Claude Code, autopilot runner)
**Branch / PR:** p25-delivery-route · #71
**Done:**
- Backend: `GET /v1/routes/{id}/delivery-plan` (`backend/app/api/delivery.py`, `schemas_delivery.py`). It returns the driver's day: stops in order with shop name, place, batches, use-by dates and papers, and no prices. The driver of the route and office roles may read it; anyone else gets 404. 4 tests. Contract and clients regenerated.
- Android: new `:feature:route` module wired into `:app-delivery`.
  - Sign-in (Simulated OTP) and Today: summary, stops in order, Start.
  - Map (MapLibre, OpenFreeMap tiles): numbered pins, a line in order, the current location after an explainer, and a bottom sheet synced with the pins. Navigate hands off to Google Maps.
  - Read-only stop detail: counts, batch, use-by date, papers.
  - Live `/ws/route/{id}` with resume: any route event re-reads the plan, and the "Route vN is in" slip plus Changed tags show what moved.
  - Room start-up cache, dark theme, Hindi strings, previews.
  - Tests: `RouteOrderTest` (7), `RouteRepositoryTest` (7), `RouteViewModelTest` (2), and a route reconnect test in `EventStreamTest`.
- Emulator run against a local API with seeded data (throwaway Postgres on the T7): empty day, then the plan arriving live after the agent cycle and Simulated answers, map, pin selection, location, the Navigate hand-off opening Google Maps, stop detail, dark theme, and offline then Live on reconnect. Screens in `docs/screens/android/delivery/`.
- Backend test fix: `conftest.py` clears the in-process OTP limiter before each test, so run order can't lock a phone.
- Parent's review round: the delivery plan is now readable only by the admin or the plan's own driver (accountant 403, another driver on the route 404). A `route.updated` marks the day out of date at once and holds Navigate and Start until the new day is read, with Try again if that read fails.
**Not done / next step:** task 26 (confirm, failed stop, re-plan screens, delivery push). Open items for 26 are in `docs/reviews/2026-12-06-p25-pr-decision.md`:
- stable leg identity;
- co-located pins;
- reading the plan and papers in one snapshot;
- marking the day stale without waiting on the lock;
- dropping pre-event 404s;
- the same driver signing back in with a read in flight.
**Decisions:** ADR-032 (driver's day read, re-read on events, visit keys, OpenFreeMap).
**Gates:** backend tests ✓ (349) · android build ✓ · web build ✓ (52 tests) · reviewed by codex/agy ✓ (2 rounds)
**Blockers / questions for Daivik:** the biscuit item reads "Good Day ₹20 pack" (the pack variant from the catalogue, not a price). Keep it, or rename the variant? HUMAN: S24 checks (GPS in the van, sunlight contrast, map at 120 Hz).

## 2026-12-06 20:30 · c4 c3 follow-ups · Daivik's Mac (Claude Code, autopilot W)
**Branch / PR:** c4-c3-followups · #70
**Done:**
- **One van day per move** (`backend/app/agent/service.py`, ADR-031):
  - `fail_stop` rebuilds the failed day when a move was cancelled (would expire first), so its other stop leaves the list.
  - Both yeses rebuild the old day and the new day. A No rebuilds the old day only if an earlier rebuild left the move off it. No date moves without both yeses; the pair check is strict (giver and receiver, both accepted, move still on the asked day).
  - `rebuild_route_plans` keeps each failed leg's state (per move and action, from every earlier version of that day): a failed pick-up stays `retry` with its reason, never pending again.
- **/delivery second leg:** the `stop.failed` audit row adds `waiting`; the move gets a `move.updated` so the page refreshes; `StopFailOut.pending_move_ids` and `awaiting_owners` include those moves. The page shows "Waiting for owners" instead of "Nothing to move" (`web/src/lib/delivery.ts`, `delivery-page.tsx`).
- **One list of shop-app kinds:** the default inbox filter uses `SHOP_APP_REQUEST_KINDS` (`backend/app/api/agent.py`).
- **Move events per shop** (`backend/app/realtime/projection.py` `_shop_move`, `move_payload` `by_shop`): the giver never gets the receiver's id, the receiver never the giver's id or lot; each shop gets only its own draft ids; old events give none. Office and accountant unchanged. The Android shop app does not read `move.*` events (grep in `android/`).
- **Tests:** backend 5 new in `test_failed_stop_approval.py` (second leg, expiring move, failed leg through rebuilds in both answer orders, per-shop events from the DB) and `test_projection.py`; web `src/lib/delivery.test.ts`; Playwright `web/e2e/c4.spec.ts`, `c3.spec.ts` updated for the rebuilt old day.
- **Screens:** `docs/screens/c4/` (second leg, 1440 and 390, light and dark); `docs/screens/c3/delivery-decided-*` refreshed.
- `playbook/AUTOPILOT.md`: c3 done (#69), c4 row added.

**Not done / next step:**
- The take offer's `lot_id` to the receiver (`RequestOut`, read by the shop app: A track), REST `MoveOut`/`RouteChangeOut` if shops ever read them.
- A day picker on /delivery when the old day's plan is emptied by a rebuild (same as before c3).
- An office action after a No (ADR-030).

**Decisions:** ADR-031.
**Gates:** backend ruff ✓, pytest 343 ✓ (local throwaway Postgres) · contract --check ✓ · web lint, typecheck, vitest 52, build ✓ · Playwright c3 and c4 ✓ (local API, throwaway DB) · android: models regenerated only (CI builds) · reviewed by codex ✓, reviewer subagent ✓, agy ✗ (empty answer)
**Blockers / questions for Daivik:** none. No migration.

---

## 2026-12-06 19:40 · c3 failed stop needs owner approval · Daivik's Mac (Claude Code, autopilot W)
**Branch / PR:** c3-failed-stop-approval · #69
**Done:**
- **A failed stop now waits for both owners** (AGENTS.md §5; ADR-030):
  - `POST /v1/stops/{id}/fail` records the failure at once: the stop goes to `retry`, and the `stop.failed` audit keeps shop, route and van day and adds `staged`. A trace line is written. No route plan is rebuilt and the plan version stays.
  - Each move gets `move.pending_run_on` (migration **0008**), and both its owners get a `reschedule` request (`request.reschedule` in en and hi). It carries the same words for both owners: no shop, no price.
  - Both yes: `run_on` moves, and only the new day's route is rebuilt and published. A No or no answer keeps the old day, withdraws the other question, and says "the office decides". A partial answer is 422.
  - Moves that would expire before the new day are still cancelled at once.
  - `backend/app/agent/service.py` (`fail_stop`, `ask_reschedule`, `settle_reschedule`, `route_changes`), `backend/app/api/agent.py`.
- **API (additive):**
  - `RequestOut.kind` gains `reschedule`; `MoveOut.pending_run_on`;
  - `StopOut.change`; `RoutePlanOut.changes` and `awaiting_owners`;
  - `StopFailOut.pending_move_ids` and `awaiting_owners` (`rescheduled_move_ids` is now always empty);
  - `GET /shops/{id}/requests?kind=` (the default stays offers only).
  - The push dispatcher skips `reschedule` until the shop app can show it.
  - Contract and clients regenerated.
- **Dashboard /delivery:**
  - Exceptions say "Waiting for owners: it goes on the 10 Dec van only after both say yes", with each move and each owner's answer. They also show "said no. It stays on the 8 Dec list", "No answer in time", and "Moved to the 10 Dec van" on the stop.
  - In demo mode there are Simulated Yes/No buttons.
  - Reschedule questions stay out of the round book.
  - Strings are in en and hi.
- **Tests:**
  - `backend/tests/test_failed_stop_approval.py` (8): recorded at once, route unchanged until both yeses, committed after both, one No keeps the day, idempotent repeats and the sibling stop, expiry, yes-or-no only, Simulated commit.
  - The updated A5 test, a push gate test, and web unit tests.
  - `web/e2e/c3.spec.ts` (writes, throwaway DB only); `p30.spec.ts` follows the new rule.
- **Screens:** `docs/screens/c3/` (waiting, one yes, decided; 1440 and 390, light and dark).

**Not done / next step:**
- **A track:**
  - a Yes/No card for `reschedule` in the shop app (inbox and push), then `kind=all` and `PUSHED_REQUEST_KINDS`;
  - task 26 reads `StopOut.change` and `RoutePlanOut.changes`, and its confirm refuses moves that are staged or on another day.
- **Office:** an office action after a No (ask again or cancel).
- **Privacy cleanup (predates c3):** `move.*` events give a receiving shop the giver's shop id (Codex P0-1 in `docs/reviews/2026-12-06-c3-pr-decision.md`).

**Decisions:** ADR-030.
**Gates:** backend ruff ✓, pytest 336 ✓ (local throwaway Postgres; migration 0008 up, down, up) · contract `--check` ✓ · web lint, typecheck, vitest 48, build ✓ · Playwright c3 1/1 and p30 6/6 ✓ (local API on throwaway Postgres) · android: models regenerated only, no SDK on this Mac (CI builds) · reviewed by codex ✓, agy ✗ (headless permission), reviewer subagent ✓
**Blockers / questions for Daivik:** migration 0008 is not applied to the shared Supabase.

---

## 2026-12-06 18:10 · p22 shop approvals inbox · Parv's Mac (Claude Code, autopilot A)
**Branch / PR:** p22-shop-approvals-inbox · #68 (open, not merged)
**Done:**
- **Requests tab** (`android/feature/requests`): the inbox (waiting offers, "Answered just now", a "plan changed" line when the agent withdraws or cuts an offer, offline and saved-at states, a notification card asked in context), the **stock chit** per `design/v2/final/boards/shop-offer.png` (pack photo, lot code, fate tag, From/To with "A nearby shop on your route", You pay / You get / credit note, the red-hand line "All 13 sell by Thu 31 Dec at your pace", van day, Simulated tag), the big stepper (Only N) with a button that rewrites itself, Decline with optional reason chips, the rubber stamp, Listen (TTS of the server's own words), **Recent offers** with answers, reasons and drafts, and the **draft PDF** drawn on the phone.
- **Answers go through the outbox first** under the login that saw the offer, one per offer, idempotent; offline they wait as "Saved on this phone. Sending." and survive a restart; a closed or cut-down offer is refused as "This offer changed".
- **Push** (`app-shop/.../push`): FCM data messages, the summary in the owner's language read from the server (5 s cap, plain note otherwise), Approve and Decline from the shade on Android 12+ bound to the exact login (server, user, token digest, shop) and owner role, with unlock required; helpers get tap-only notifications; deep links `stockbridge://shop/{shop}/requests/{id}` and `/sales/{id}` open only for the signed-in shop. Firebase starts by hand from a **git-ignored** `google-services.json` (no plugin; CI builds with push off). Device registration on sign-in and token change, deleted with the old login on sign-out.
- **API (additive, migration 0007):** `GET /v1/requests/{id}`, `status=all`, decline `reason`, `RequestOut.decline_reason` and `document_ids`, giver fields dropped from take offers, 409 after the deadline; `POST /v1/devices` turns a concurrent duplicate into a refresh (found live on the emulator). Contract and clients regenerated.
- **p18 notes:** outbox pending count per account, sign-out clears only the refused token, stream backoff kept after a failing handler.
- **Live check on the emulator** against a local API and throwaway Postgres: sign-in, inbox, Only 8 saved as `partial`, a real FCM push with actions, Approve from the shade saved as `accepted`, offline Decline (No space) sent on reconnect, the invoice draft opened. Screens: `docs/screens/android/shop/p22/` (light and dark).

- **Review round 2 (parent):** each push now carries its recipient `user_id` and the app drops pushes for any other login; sign-out clears notifications at once; a shade result shows only for the login the button was issued to; action identity includes server, shop, user and login digest.

**Not done / next step:** a mixed drop (one line picked, one pick-up failed) is not split yet; S24 checks (HUMAN): two-device run and recording, One UI lock-screen actions, haptics. For task 24: retry device registration on reconnect, keep a cold-start deep link across rotation during onboarding, the delivery app's push (task 25).
**Decisions:** ADR-029 (Firebase without the plugin, outbox-first answers, actions bound to the login, privacy by whitelist).
**Gates:** backend ruff ✓, pytest 323 ✓ (local throwaway Postgres) · android spotlessCheck lint testDebugUnitTest assembleDebug ✓ (also built without the Firebase file) · web lint, typecheck, vitest 46, build ✓ · reviewed by agy ✓, codex ✓ (3 P0 fixed; parent round 2: items 1 and 2 fixed, 3 and 4 with the parent on #56) (decision in docs/reviews/2026-12-06-p22-pr-decision.md)
**Blockers / questions for Daivik:** migration 0007 is not applied to the shared Supabase (the parent coordinates it on #56). The S24 build needs `google-services.json` on the building machine (secrets folder).

---

## 2026-12-06 13:42 · p30 dashboard polish, shell, sign-in, delivery and Settings · Daivik's Mac (Claude Code, autopilot W)
**Branch / PR:** p30-dashboard-polish · #67
**Done:**
- **Weekly figure, honest:** the overview counted moves in a Monday-to-Sunday week, so after a Sunday run it showed ₹0 while the book showed ₹4,655 (the van is Tuesday). Now "Agreed to move, next 7 days" over the route's today + 6 days, with the dates in words, "at what the receiving shops pay", and the part resting on Simulated yeses shown apart (`lib/twin.ts` `kpis`, `nextSevenDays`).
- **API (additive):** `MoveOut.simulated` from the write-time `move.approved` audit row (ADR-025), the same on `/moves` and cycle detail (`moves_out()`); the `stop.failed` audit detail also carries shop, route and van day. Contract, web types and Android models regenerated.
- **Delivery** (`/delivery`, under More): next van day and plan version, the assigned driver (admin only), stops in order with Pick up / Drop, items, a status word and icon, related drafts linking to Documents, and an Exceptions panel from `stop.failed` (shop closed, owner away). Live on route, delivery, stop and move events. No "{done} of {n}": nothing on main marks a stop done yet (p26).
- **Settings** (`/settings`, gear menu and command palette): Policy (read-only: a PATCH replaces the whole policy on the shared demo DB and nothing re-runs the agent), Consent records per shop, People (names and roles, no phones), the Simulated list. The accountant sees Policy and Simulated only.
- **Shell and sign-in in v2:** sign-in on ruled paper with the margin rule and the slip; search button no longer a pill; sidebar footer with route and Synthetic tag; filter rows scroll sideways at 390 px; translated close labels with 48 px targets; the phone menu scrolls.
- **Share image and icons:** `opengraph-image.png` / `twitter-image.png` from `design/brand/web/og.png`, manifest, apple icon and PWA icons rendered from the st-bridge favicon, theme-color from tokens (`web/src/styles/chrome.ts`, generated by `scripts/gen-tokens.mjs`). `metadataBase`: `NEXT_PUBLIC_SITE_URL`, else the Vercel production domain.
- **Docs:** README lists Sarvam Saaras v4 and says the team clips are still to be recorded (no date); BRAND.md and og.html leftovers fixed; no model identifier in HUMAN_NEEDED.
- **Tests:** backend assertions in `test_documents_simulated.py` and `test_agent_cycle.py`; web `twin.test.ts` and `invalidate.test.ts`; `web/e2e/p30.spec.ts` (6, writes, throwaway DB only).
- **Screens:** `docs/screens/p30/` (1440, 1280, 390, light and dark; before shots in `before/`).

**Not done / next step:** Page redesigns the design critique raised (overview down to two totals, book title, carton panel widths, day book cards, twin column widths) are listed for p31/p32 in the PR decision. Lighthouse was not run (no Lighthouse install on this machine). Policy editing waits for a tested full-object save with an approval step. Stop progress ("{done} of {n}") appears once p26 records confirmations.
**Decisions:** none new; `MoveOut.simulated` follows ADR-025.
**Gates:** backend ruff ✓, pytest 300 ✓ (local throwaway Postgres) · web lint, typecheck, vitest 46, build ✓ · Playwright p30 6/6 ✓ (local API, throwaway DB) · android: models regenerated only, CI builds · reviewed by codex ✓ (8 points, decision in docs/reviews/2026-12-06-p30-pr-decision.md), design critique by a reviewer subagent ✓, agy ✗ (headless permission)
**Blockers / questions for Daivik:** none.

---

## 2026-12-06 15:00 · p21 shop Manual mode, one-tap, cash, bills · Parv's Mac (Claude Code, autopilot A)
**Branch / PR:** p21-shop-manual-bills · #66 (open, not merged)
**Done:**
- **Backend (additive; migration 0006, not applied to Supabase):**
  - `GET /v1/shops/{id}/top-items`: the 12 most-sold items over the 30 days before today (IST), so the tiles stay put for the day; padded from the catalogue.
  - `POST /v1/counter/{shop}/parse`: spoken items read back as lines; writes nothing; microphone consent.
  - `POST /v1/sales/{id}/edit`: version check; saved and cash bills for 10 minutes from `settled_at`, flagged bills any time; a saved UPI bill must still add up (422 `does_not_add_up`); old units go back to their lots, FEFO retakes; `sale_edit` trail (shop data) plus a `sale.edited` audit row with statuses only; refuses khata total changes and lots counted since.
  - `POST /v1/sales`: server consent for captured data (mic for `text`, alerts for `payment_id`/`notification_hash`), checked before a replay and under the route lock; `confirmed_total_paise` for cash; `khata_label` makes the cash bill and its linked khata entry in one transaction; empty `items` refused.
  - `SaleAnswer.version`, `sale.taps`, `sale.settled_at`; `SaleOut` + version, created/settled times, captured_by, upi_app, taps, editable(_until), edits; `GET /sales?since=`.
  - `SaleOut.on_khata`; `route_write` takes a `guard` run under the lock before a stored response.
  - Tests: `backend/tests/test_bills.py` (14). 314 pass on a throwaway local Postgres.
- **Android:**
  - Manual mode in the Counter tab (Auto/Manual segmented switch) and as its own screen for one bill: 12 most-sold tiles (tap adds, long-press removes, morph and count), hold-to-talk through `MicGate` (server's yes first; on-device recognizer, one-shot), All items sheet, steppers, payment panel (UPI amount from the alert, typed amount with keypad, cash). Two items with the payment on the counter is three taps (checked on the emulator).
  - Late alert hand-off: a late alert's Yes is never posted; Manual saves it with its own bill, online only, under its ticket (ADR-028). Closes the #65 matching risk.
  - Shared one-tap answer (`OneTapQuestion`): pack photos, spoken question (TTS), squarer morph, 5 s undo with countdown; used in Auto, Manual and Bills.
  - Cash: "Paid in cash?" with the big total read aloud, Yes, or On khata (name and existing names).
  - New `feature:bills`: Today / Yesterday / This week by IST day, settled totals, statuses in words (incl. outbox Waiting/Couldn't send, Simulated tag), detail (source, how captured, heard, Listen, history), one-tap for needs-answer bills, 10-minute editor with refusals in words.
  - Mode hint (Auto to Manual when many taps today; the reverse when recent Auto bills were clean).
  - `Speaker` moved to `core:ui`. 185 Android unit tests (159 on main).
- **Live check (emulator API 37, local API on throwaway Postgres `sblive` port 5434, nothing on Supabase):** Manual tiles, an adb-posted alert through the real listener prefilled the payment, saved in 3 taps (row checked in the DB); cash on khata (linked entry checked); Bills list, detail, an edit refused for not adding up, then a valid edit with history; dark and Hindi. Screens: `docs/screens/android/shop/p21/`.

**Not done / next step:**
- Parent: merge once CI is green.
- S24 (HUMAN): hold-to-talk on One UI, TTS voices (en-IN, hi-IN), a real UPI alert into Manual, haptics, the 3-tap sale on the device.
- Parent round (08f21d4): synthetic-only demo exemption with payment provenance checked under the route lock; alert identity reserved before the consent check (`admitAlert`); late alert bound to one draft and dropped when it is abandoned. Backend 316, Android 189 tests.
- Known issues for task 24 (parent re-check, `docs/reviews/2026-12-06-p21-pr-decision.md`): an early replay lookup for a hash-only real payment; the synthetic exemption can't tell typed demo words from speech; the alert claim is taken off the callback thread and expires after 2 minutes; a late alert's Yes can bind to a later draft if the draft is left during the consent re-check; Manual sends with the current session, not the ticket's endpoint and credentials.
- Earlier known issues for task 24 (PR review): a repost of a held alert can win the dedupe with a quick yes; the Manual request isn't bound to the ticket's endpoint and credentials (same as the 20b leftover); admin `sale.*` events carry one bill's item quantities (pre-existing projection).
- Follow-ups (ADR-028): server claim on a waiting payment while Manual is open; khata adjustment on edit; Sarvam transcribe-only for Manual; Room cache for tiles; Hindi strings need native review.

**Decisions:** ADR-028.
**Gates:** see the PR body · backend ✓ (314) · android ✓ (185) · web ✓ (regenerated schema) · reviewed by codex ✓ / agy ✓ (`docs/reviews/2026-12-06-p21-pr-decision.md`)
**Blockers / questions for Daivik:** none.

---

## 2026-12-06 12:30 · p20b consent and alert fixes (from #63) · Parv's Mac (Claude Code, autopilot A)
**Branch / PR:** p20b-consent-fixes · #65 (open, not merged)
**Done:**
- **(P0) No cached consent on the alert path.** Every alert asks the server now before its text is read (`confirmNow` over the new `ConsentRepository.confirmLive`: the GET's own answer, never the state held on the phone; no 30 s cache, no 2-minute grace). No answer: the notification is held unread, under the session it arrived in, asking again every 5 s for at most 30 s (at most 8 held; cancelled if Android unbinds the listener). A yes in time becomes the owner's one-tap question (the server matches on arrival). Past the window it is dropped unread and the counter says "add this bill in Manual" (`CounterProblem.AlertUnchecked`, English and Hindi). ADR-027.
- **(P0) Mic only after the server's yes, by construction.** New `MicGate`: Start and every Resume run the server check (bound to the same session and shop) and then the engine in one job; Pause and Stop cancel it. Resume after the owner's Stop does nothing.
- **(P0) Tickets kept.** Held-payment retries, offline pairing and the owner's Yes run only under the ticket the alert was read under (the ticket now travels on `UnverifiedPayment`). A withdrawal seen on the phone stops retries.
- **(P1) Parser.** The text is cut at the fragment holding the first balance word (back to the last comma or clause break) instead of dropping the whole clause: "₹75 received, details available" is ₹75; "received, ₹1,240 closing balance" and similar stay null. The captured Google Pay shape and its empty group summary are covered by an explicit test.
- **Tests:** `feature:counter` 75 (58 on main: 17 new, 1 rewritten from the grace rule to the new rule), `core:data` +1; all 156 Android unit tests pass (138 on main). The failing-before runs are in `docs/reviews/2026-12-06-p20b-plan-decision.md`.
- **Preview:** `CounterAlertUncheckedPreview`, rendered to `docs/screens/android/shop/p20b/` (light, dark, Hindi, 200% font).

**Not done / next step:**
- Parent: merge once CI is green.
- No emulator live check: the local API and the throwaway Postgres were not running. The listener path (wifi off, adb notification, problem line after 30 s) is worth a run when they are.
- Prompt 21: a late alert confirmed by the owner is matched on arrival; Manual with the payment prefilled is the real fix (PR decision).
- Task 24 keeps: the other three P1s from #63, the EventStreamTest flake, and now also the 2-minute grace on an already-open mic's 30 s re-check, plus the backend `/sales` replay consent check.
- S24 (HUMAN): as in #63.

- **Parent round (6 Dec):** tickets carry a login digest (a new sign-in by the same owner is a different ticket); the listener reads extras only via `readUnder` (session checked with no suspension before the read); the Sarvam engine is bound to the login of the mic's yes and re-checks it before the socket, before Ready and right before the recorder; conflicting credit amounts across fragments are null. 159 Android unit tests pass. Left for task 24: a server-issued login id (same-second JWTs can match), the Sarvam URL from the bound session, the last check inside `MicAudioSource`.

**Decisions:** ADR-027 (server confirms consent for every alert read and every mic start; held alerts; tickets).
**Gates:** android spotlessCheck lint testDebugUnitTest assembleDebug ✓ (159 tests) · CI string grep ✓ · backend/web untouched · reviewed by codex ✓ / agy ✓
**Blockers / questions for Daivik:** none.

---

## 2026-12-06 01:00 · p29 dashboard documents, what-if, impact and evals · Daivik's Mac (Claude Code, autopilot W)
**Branch / PR:** p29-dashboard-docs-whatif · #64
**Done:**
- **Issue #60:** a draft resting on a Simulated answer now says so.
  - The flag comes from the write-time `move.approved` audit row (`simulated_moves`), with no new column (ADR-025).
  - It shows in `DocumentOut.simulated`, in the `document.drafted` events (the accountant's projection too), in the PDF's disclaimer box, and in the Tally CSV's `simulated_approval` column.
  - `approve_move` now works out the flag before drafting.
- **Documents** (`/documents`, under More; the accountant's landing page):
  - the ledger of drafts with an All / Moves / Brand claims filter;
  - the selected draft as a paper slip (carbon for a brand claim) with its stamp (Draft, Exported, Void);
  - the Simulated tag and a red-hand line;
  - Open PDF;
  - the accountant's "Approve and export", then "Download for Tally": the Simulated CSV, `GET /v1/documents/{id}/tally`, format in `docs/TALLY_EXPORT.md`.
- **Without and with** (`/whatif`, admin only):
  - the v2 Without / With toggle, a day stepper and a double-ruled ledger total;
  - a what-if row: demand ±50% in steps of 10, the van late by 0 to 7 days, one shop closed;
  - `POST /v1/routes/{id}/what-if` is a read-only dry run of the agent's own twin and CP-SAT planner, with the shops' remembered noes and caps. It is labelled "Indicative: assumes every owner says yes".
- **Impact and evals** (`/evals`): `GET /v1/evals` serves the committed `evals.json` exactly. The page shows the backtest's two expired-stock bars, then every section with its own label, source and N; speech shows "Not measured yet". The LLM p95 (2,538.8 ms, already measured) was added via `python -m evals.report --json-only`, which re-runs nothing.
- **Tests:**
  - `backend/tests/test_documents_simulated.py` (4, Postgres) and `test_whatif.py` (6 pure, 1 Postgres);
  - `web/src/lib/insights.test.ts` (7);
  - `web/e2e/p29.spec.ts` (3; it writes, so only with `E2E_THROWAWAY_DB=1`).
- **Screens:** `docs/screens/p29/` (documents, what-if and evals at 1440 and 390, light and dark, plus the exported slip and a what-if scenario).

**Not done / next step:**
- **Deferred from the prompt file** (not in the queue line): the dashboard delivery view (live stop progress, exceptions, documents handed over) and Settings (policy, users, consent records, Simulated integrations list). Queue them as a cleanup task or fold them into p30.
- Android models were regenerated (`DocumentOut.simulated` and the new shapes) but not built here: there is no SDK on this machine, so CI builds them.
- If documents must ever outlive their audit rows, add a `document.simulated` column with a backfill (ADR-025).

**Decisions:** ADR-025 (the Simulated flag from the audit row; Tally CSV; what-if dry run; evals endpoint).
- **Parent review round (6 Dec):**
  - **Blocking, fixed:** the what-if no longer counts Simulated approvals as unlabelled savings. `WhatIfLot` gains `approved_qty` and `simulated_approved_qty` (additive), read from the `approved` moves behind each lot's reservation through `simulated_moves`. The ledger line and the "Kept from expiry" total carry a Simulated tag and say how many rupees rest on Simulated yeses.
  - An exported draft whose move was later cancelled now shows a Reversal stamp and note, with no Download. `DocumentOut.reversal_needed` is additive; the 409 maps to the same note; move events refresh the documents.
  - Also fixed: the what-if's no-route empty state; the red hand back at its 24 px minimum; ADR-025's citation.
  - Tests are 300 now; new screen `docs/screens/p29/documents-reversal-1440-light.png`.

**Gates:** see the PR body (backend ruff + 300 passed on a local throwaway Postgres; contract `--check`; web lint, typecheck, vitest 43, build; Playwright p29 3/3 on a local API and throwaway DB, never Supabase).
**Blockers / questions for Daivik:** none. No migration needed.

---

## 2026-12-06 00:30 · p20 shop Auto counter · Parv's Mac (Claude Code, autopilot A)
**Branch / PR:** p20-shop-auto-counter · #63 (open, not merged)
**Done:**
- **Carried fix (#62 review):** the local-network rationale keeps its open state across rotation and sets the once-per-process guard only on the owner's answer (`core/ui` `LocalNetworkRationale`, Robolectric test with `StateRestorationTester`; checked by rotating the emulator).
- **New `feature:counter`:**
  - `UpiParser`: Google Pay's captured S24 shape (title "<name> paid you ₹1.00", group summary skipped), verified; PhonePe, Paytm and BHIM tolerant and unverified (the owner confirms with one tap). Fixtures in `src/test/resources/upi_fixtures.json` (redacted S24 shape with a made-up name, plus labelled synthetic rows). `notificationHash` from app, amount, key and time, never the text.
  - `CounterRepository` + pure reducer: online the server matches; offline the phone pairs a payment with the words before it into one outbox `POST /sales` (ADR-026). Undo window of 4 s for basket taps; the PAID stamp lands only on the server's saved.
  - `CounterService` (foreground, type microphone, not sticky), started only from the visible Counter screen; stops on consent off, Manual, sign-out or a lost permission. Pause and Stop in the screen and the notification.
  - Engines: `DeviceSpeechEngine` (on-device SpeechRecognizer when present) and `SarvamSpeechEngine` (AudioRecord, energy VAD, our `/v1/ws/speech` proxy, falls back to the device engine).
  - Counter screen to `shop-counter.png`: listening line, UPI amount, what the phone heard, two basket chits with the differing lines highlighted, PAID stamp, mismatch (Fix it in Bills, Switch to Manual), paid-nothing-heard (30 s, then Manual), confirm-an-unverified-app, offline "Will send when online", shelf counts, demo tools (Simulated payment and typed words).
- **App shell:** `PaymentAlertListener` filled in (UPI package, then session and live consent, then the text). Counter tab wired. Home copy updated. Speech engine choice in Shop Settings.
- **Outbox:** caller-supplied idempotency key; 409 `not_waiting`/`payment_used` count as sent; `route_changed` retries; sent bodies blanked.
- **Live check (emulator API 37, local API on the throwaway Postgres `sblive` on port 5433, nothing on Supabase):** signed in as Sri Sai's owner; foreground service type 0x80 running; an `adb shell cmd notification post` with the captured Google Pay shape went through the real listener and posted a payment (Simulated); typed words plus a Simulated ₹303 gave two baskets, a tap saved Basket B with the PAID stamp; mismatch (₹250 heard, ₹300 paid); cash close; offline (wifi and data off) words plus payment queued "Will send when online" and were delivered as a saved bill on reconnect. Light, dark and 200% font. Screens: `docs/screens/android/shop/30` to `43`.
- **Tests:** 125 Android unit tests pass. `feature:counter` 45 (parser 8, reducer 14, baskets 5, VAD 4, repository 9 with MockEngine on the test scheduler, Compose outcomes 5), `core:ui` 2, `core:data` outbox tests for done codes and blanked bodies.
- **PR review:** Codex plus a reviewer subagent; fixes in `docs/reviews/2026-12-05-p20-pr-decision.md` (offline pairing window, cash close replay, held payment retry, Sarvam close codes, shared Stop, undo lock, retention).

**Not done / next step:**
- Parent: merge once CI is green.
- S24 (HUMAN): a real spoken sale plus a real ₹1 UPI payment under 3 s, recorded; screen-off listening on One UI; the recognizer's start chime; capture PhonePe, Paytm and BHIM "received" alerts and add them to the fixtures as verified; haptics; 120 Hz on the demo build.
- Prompt 21: Manual mode and Bills (editing a flagged bill; Manual with a waiting `payment_id`).
- Follow-ups: Hindi strings for the counter (English only now; Hindi optional per ADR-020); the board's three-tab bar (Counter, Offers, Stock) is a shell change for the parent to decide; segmented SpeechRecognizer sessions if the chime bothers the counter; Silero VAD if the counter is noisy.

**Known issues (fix in task 24; merged by Parv's decision, option b, 6 Dec):** Codex round 3 items, listed in the #63 PR body under "Known issues".
**Decisions:** ADR-026 (the Auto counter on the phone; renumbered from 025 at the rebase, since main's ADR-025 is p29's).
**Gates:** see the PR body · reviewed by codex ✓, agy ✗ (headless permission), reviewer subagent ✓
**Blockers / questions for Daivik:** the three-tab nav on the board vs the five tabs in the app.

---

## 2026-12-05 22:00 · p19 shop onboarding, consent, helper mode · Parv's Mac (Claude Code, autopilot A)
**Branch / PR:** p19-shop-onboarding · #62 (open, not merged)
**Done:**
- **Backend (additive, no migration):**
  - `POST /v1/shops/{id}/setup` sets the weekly budget. The owner can call it any time. A JanAI Café helper can call it once, before the shop is onboarded. Both need a live `data_use` consent. The call locks the row, marks the shop onboarded and records the assisting helper.
  - Only café helpers can record assisted consent.
  - Contract and clients regenerated.
  - Tests: `backend/tests/test_shop_setup.py` (5, Postgres).
- **Android, new `feature:onboarding`:**
  - Language page: English and Hindi tiles, read out by the phone's TTS, with a shared element into the next header; the locale is applied after the transition.
  - Phone + OTP sign-in (Simulated OTP tag).
  - Three consent chits. The Yes stamp lands only after the server saves the grant; only then does Android's mic dialog or notification-access list open. Decline pages: Manual mode, and planning stays off.
  - "Check what was agreed": the owner's review after a helper hand-off.
  - Helper flow: shop, owner present, assisted consent, Simulated bill photo into the Simulated Tally import, weekly budget, hand-off.
  - Error and dead-end states: no shop, wrong role, needs owner, offline.
  - Shop Settings: counter mode (Auto needs mic consent), consent status with Turn off, and Turn on via the full consent page; helper hand-off; About with the Simulated list; sign out.
- **Android, data and design system:**
  - `core:data`: `ConsentRepository` (server truth, in memory, cleared on any sign-out, refreshed on `consent.changed`), `OnboardingStore`, `ShopSetupRepository`, `Sessions`.
  - `core:network`: `ShopApi`.
  - `core:designsystem`: `ledgerPaper` (rules and one munim margin), `PaperChit`, 8 Material Symbols.
- **Android 17 fix (affects every live check):** apps targeting API 37 can't reach a LAN or emulator-host API without `ACCESS_LOCAL_NETWORK`. Debug and demo builds of both apps declare it and ask once; release doesn't. ADR-024.
- **App shell:**
  - a stub `PaymentAlertListener`, so Stockbridge shows in the notification-access list (prompt 20 fills it in);
  - `RECORD_AUDIO` declared;
  - the onboarding gate sits in front of the main shell.
- **Tests:** 34 in `feature:onboarding` (26 onboarding VM, 3 settings VM, 5 Robolectric Compose consent-gating tests: no mic dialog and no notification settings before the grant is saved; Auto stays Manual without mic consent).
- **Live check:**
  - Emulator against a local API on a **throwaway local Postgres** with the demo seed; nothing was written to Supabase.
  - A helper onboarded "A-test Vinayaka Stores" end to end (consents, 8-line Simulated import 201, budget ₹3,500 200, hand-off). The owner reviewed and turned off alerts (revoke 200), turned the mic off and on from Settings, and checked dark, Hindi and 200% font.
  - Screens: `docs/screens/android/shop/` (00 to 29).
- **README:** bill-photo reading added to the Simulated list.
- **Reviews:**
  - plan: `docs/reviews/2026-12-05-p19-plan*.md`;
  - PR: `docs/reviews/2026-12-05-p19-pr-*.md` (Codex plus a fresh reviewer subagent; agy headless has no tool permission).

**Not done / next step:**
- Parent: merge once CI is green.
- Prompt 20:
  - fill `PaymentAlertListener`;
  - gate capture on `ConsentRepository.micAllowed` / `alertsAllowed` plus Android's permission and listener access.
- Prompt 23: the owner sets the weekly budget from Reorder (a helper visit where the owner refused data use leaves it unset).
- Follow-ups:
  - a live event for `/setup`;
  - localised import row errors;
  - `ksp.incremental` flakes locally after an upstream classpath change (clean, or `-Pksp.incremental=false`).

**Decisions:** ADR-024 (setup endpoint, consent truth, local network on Android 17).
**Gates:** see the PR body (backend ruff + pytest on throwaway Postgres; android spotlessCheck lint testDebugUnitTest assembleDebug; web lint/typecheck/test/build for the regenerated schema) · reviewed by codex ✓, agy ✗ (headless permission), reviewer subagent ✓
**S24 results (Amogh, 5 Dec night, Galaxy S24, Android 17, debug build, local API over adb reverse):**
- A first-time user finished the helper onboarding in about 1 min 45 s (target: under 2).
- The mic and notification-access consents were saved on the server before Android's mic permission and Samsung's notification-access page were granted.
- Sign-in, the Simulated OTP, the sample bill and setup all worked.
- Fixed after the run:
  - sign-in showed "Check the number" before anything was typed;
  - the local-network prompt appeared with no explanation.
- Review rounds 2 and 3 (consent binding, withdrawals, the once-per-shop sample bill, the setup retry) are in `docs/reviews/2026-12-05-p19-pr-decision.md`.

**Blockers / questions for Daivik:**
- HUMAN (Amogh/Parv): still pending on the S24:
  - 120 Hz (the phone was on Motion smoothness Standard, 60 Hz; the debug build showed 8% janky frames, so measure with the demo build);
  - haptics confirmation;
  - the launcher icon on the Samsung mask.

---

## 2026-12-05 20:45 · c3 repo audit (design v2 everywhere) · Daivik's Mac (Claude Code)
**Branch / PR:** c3-repo-audit · PR (see below), not merged
**Done:**
- **README:**
  - the header now names Tech4Bharat GAVS 2026 and problem 5.1 (it still said Homingo Hack Days) and shows the st-bridge wordmark;
  - a new **Design** section with three v2 boards and a pointer to the live export;
  - the repo-layout rows for `web/`, `android/` and `design/` are current.
- **`design/README.md`** rewritten for v2. It had no v2 pointer and listed `references/` and `specs/`, which don't exist.
- **"Old look" notices (ADR-021)** added to `design/COMPONENTS.md`, `design/FIGMA.md`, `design/brand/CONTRAST.md` and the six `design/screens/*/DESIGN.md` and `STRINGS.md` files. Each says what still holds and what to ignore.
- **Share image:** `design/brand/web/og.png` redrawn in v2 (paper rules, munim-red margin, st-bridge wordmark, Anek and Kalam). The source is `design/brand/og.html`. The v1 `og.svg` (ink blue, Fraunces, Gurmukhi) is removed.
- **Already current (checked):**
  - AGENTS.md section 6;
  - ADR-020 to ADR-023;
  - the tokens (`gen-tokens --check` passes);
  - the web and Android fonts and logo;
  - every open playbook prompt, 18 to 34 (each carries the v2 notice).
**Not done / next step:**
- Daivik reviews and merges the PR.
- **Optional:** wire `og.png` into the dashboard's Open Graph metadata (prompt 30 polish).
**Decisions:** none new.
**Gates:** docs and images only, no code touched. `node scripts/gen-tokens.mjs --check` ✓.
**Blockers / questions for Daivik:** none.

---

## 2026-12-05 20:30 · p28 dashboard agent trace · Daivik's Mac (Claude Code, autopilot W)
**Branch / PR:** p28-dashboard-agent-trace · #59
**Done:**
- **Route book** (`/agent`, the admin's landing page): one Run agent button; the stage line; double-ruled totals (approved to move, going to brand claims); the lots in this run with fate tags; the selected lot as a kraft carton that unfolds per receiver, with rubber stamps (YES, ONLY N, REFUSED, WAITING, SAID YES) that land when an answer arrives live, and strike-and-rewrite when a re-plan cuts a quantity; a refused lot shows why it won't move and its brand-claim slip; "How the plan changed" lists each round with its CP-SAT solve time, plus "Not asked again".
- **At-risk lots** (`/lots`): the twin's lots with risk, a filter, the agent's treatment and why, and a drawer with the planned moves. Phones get a stacked list.
- **Approvals** (`/approvals`): who was asked, channel, reminders, the stamp, asked and answered times, round by round. Phones get a stacked list.
- **Day book** (`/daybook`): the trace grouped by round with a family filter (Saw, Refused, Planned, Asked, Heard, Remembered, Re-planned, Committed, Routed) and readable facts.
- **Answer for owners (Simulated, demo mode, demo admin only):** `POST /v1/demo/requests/{id}/answer`. The answer is recorded as the admin's, never the owner's: audit `demo.answer_simulated`, trace lines and commit lines say "Simulated", the agent does not learn habits from it. `RequestOut` gains `accepted_qty`, `answered_at`, `simulated`, `reminded_at`, `whatsapp_at`.
- **Paper components:** `web/src/components/paper/` (stamp, strike, carton, fate tag, hand, segmented). Pure derivations in `web/src/lib/agent.ts` with tests on real captured cycles.
- **Shell:** ruled ledger paper with one munim margin rule; four main pages (book, lots, approvals, day book) with the overview and twin under "More"; the phone menu closes on navigation; the overview links to the book. Lot rows show the approved pack pictures; the book has Unfold again and Replay v1 to vN, and names today's driver.
- **Review fixes:** the owner's message after a demo answer says Simulated; simulated noes are not kept as memory; carried yeses keep the label; see `docs/reviews/2026-12-05-p28-pr-decision.md`.
- **Tests:** `backend/tests/test_demo_answer.py` (3 Postgres); `web/src/lib/agent.test.ts` (11); `web/e2e/agent.spec.ts` runs a full cycle with simulated answers and checks every family (only with `E2E_THROWAWAY_DB=1`; it writes).
- **Screens:** `docs/screens/p28/` (4 pages at 1440 and 390, light and dark, plus the answer sheet, a refused lot and the lots drawer).
- README lists the new simulation; HUMAN_NEEDED: the Supabase demo reset is Done.

**Not done / next step:**
- Documents and the delivery app do not yet label moves that came from simulated answers (prompt 29 and the A track).
- Android models were regenerated but not built here (no SDK); CI builds them.
- Follow-up: persist an answer's source at write time (needs a migration; see the PR decision).

**Decisions:** no new ADR. The simulate endpoint is additive and demo-only; the admin lands on the route book.
**Gates:**
- backend: ruff ✓ · pytest (no DB) passes; with a local throwaway Postgres all 273 passed
- contract: `gen-api-clients.sh --check` up to date
- web: lint ✓ · typecheck ✓ · vitest 33 ✓ · build ✓ · Playwright smoke 5 ✓ and agent 2 ✓ (local API on a throwaway Postgres, never Supabase)
- android: no SDK here, so CI only
- review: codex and agy on the plan and the PR; see `docs/reviews/2026-12-05-p28-*`

**Blockers / questions for Daivik:** none.

---

## 2026-12-05 17:30 · p18 Android foundation · Parv's Mac (Claude Code, autopilot A)
**Branch / PR:** p18-android-foundation · #58 (open, not merged)
**Done:**
- **Build:**
  - AGP 9.5.3 with Kotlin 2.4.21, Gradle 9.9.2, `build-logic/` convention plugins, version catalog, Spotless + ktlint, `lint.xml`;
  - build types `debug`, `demo` (R8, debug-signed, has the debug menu) and `release`;
  - `:baselineprofile` scaffold.
- **`core:network`:**
  - Ktor client and `safeApiCall`;
  - Keystore-encrypted `TokenStore` and `AuthPlugin` (bearer only to the issuing server);
  - `EventStream` (ARCHITECTURE section 5.4): resume, `ready`/`resync` snapshots, cursor commits after apply, close codes, backoff, 35 s watchdog, snapshot timeout, undecodable events snapshot;
  - 24 MockWebServer and unit tests.
- **`core:data`:**
  - Room outbox, bound to its session, with in-process flush and a WorkManager backstop;
  - `EventApplier` and `SnapshotLoader` Hilt sets for later screens;
  - `RealtimeRepository` (process lifecycle, network wake, sign-out handling);
  - `SettingsRepository`, `NetworkMonitor`, `SessionRepository`;
  - 8 outbox tests.
- **`core:designsystem`:**
  - Anek Latin and Devanagari variable fonts and Kalam, wired through `scripts/gen-tokens.mjs`;
  - button, rubber stamp, tags, red hand, lot code, amounts, answer chips, states, wordmark;
  - `ComponentCatalogue` and the `@StockbridgePreviews` multipreview.
- **`core:ui`:** theme, top bar, connection status, settings (language and theme), the `SbNavigationBar` with no pill, and `StockbridgeActivity`.
- **Apps:** shop and delivery shells with type-safe routes, placeholders, splash, launcher icons and per-app locales (en, hi).
- **`feature:debug`:** server switch, Simulated demo mode, demo OTP sign-in, stream status, outbox count, event log.
- **CI:** `spotlessCheck` plus a grep that blocks string literals in `Text(`.
- **Screens:** `docs/screens/android/` (emulator shots: shop home, counter, settings, catalogue and debug in light and dark; Hindi; delivery today and stop in light and dark; launcher icons; and preview renders of the catalogue at 200% font and in Hindi).
- **Reviews:**
  - plan: `docs/reviews/2026-12-05-p18-plan*.md`;
  - PR: `-pr-codex.md` and `-pr-decision.md` (Codex plus a fresh reviewer subagent, because agy headless is denied tool permission).

**Not done / next step:**
- Parent: merge the PR once CI is green.
- Prompt 20 or 22 registers the first `EventApplier`/`SnapshotLoader`.
- Update `design/brand/app-icons/*.svg` to the 0.30 mark scale.

**Decisions:** ADR-023 (Android foundation choices).
**Gates:** android `spotlessCheck lint testDebugUnitTest assembleDebug` ✓ (33 tests, lint 0 errors) · `assembleDemo` ✓ · tokens `--check` ✓ · backend and web not touched · reviewed by codex ✓, agy ✗ (headless permission denied; a reviewer subagent was used instead)
**Blockers / questions for Daivik:**
- HUMAN (Parv): `backend/.env` lines (or a reachable backend URL). The live WebSocket check against a real server has not run; the stream is proven only with MockWebServer tests.
- HUMAN (Amogh/Parv): S24 time for:
  - install of the `demo` build;
  - 120 Hz;
  - haptics on the stamp and confirm;
  - predictive back;
  - the launcher icon re-check;
  - `./gradlew :app-shop:generateReleaseBaselineProfile`.

---

## 2026-12-05 16:20 · c2 Bengaluru demo (ADR-021) + eval re-run · Daivik's Mac (Claude Code, autopilot W)
**Branch / PR:** c2-bengaluru-demo · #55
**Done:**
- **Seed:** the demo route is "Route 4, Jayanagar to JP Nagar" of Nandi Distributors (synthetic), with the depot in JP Nagar 6th Phase. Shop names come from the design v2 boards:
  - Sri Sai Super Mart (the S24 counter);
  - Manjunatha Provisions and New Hira Provisions (phone 2);
  - Sri Lakshmi Stores, Mahaveer Kirana, Basava General Stores, Ganesh Kirana, Raghavendra Stores, Balaji Kirana and Brindavan Super Mart.
  - Owners and staff have Bengaluru names; the driver is Imran Pasha. GST place of supply is Karnataka (29).
- **Unchanged on purpose:** shop keys (`sharma` …), the distributor and route id slugs, positions, budgets, lots, products and MRPs. The story and numbers hold; a reset renames the old rows in place.
- **Tests:**
  - New pure `tests/test_seed_bengaluru.py`.
  - New Postgres test: a reset moves an old Patiala seed to Bengaluru in place.
  - Privacy assertions now look for "Sri Sai" (the giver's new name).
  - Fixtures moved off Patiala.
- **Evals:**
  - The fillers "veerji"/"te" became "boss"/"and" (the rule results are identical).
  - The run used the NIM key. Both LLM columns are re-measured: capture LLM 141/224 auto-correct, 2/224 silently wrong; script text LLM 22/30. Speech is still pending. README, PRD and DEMO_SCRIPT quote the new `REPORT.md`.
- **Docs:** AGENTS.md §6, PRD, DEMO_SCRIPT (no projector, no mirroring; English lines; claims matched to evidence), README, ARCHITECTURE, DATA_MODEL, CRITERIA, MASTER_WORKFLOW, open prompts 22, 26 and 31, `design/v2/README.md`, and an ADR-021 "done in c2" note. `.env.example`'s pooler hint is generic (aws-0 or aws-1).
- **Web:** the sign-in demo hint and the test fixtures. Screens: `docs/screens/c2/`.
- **Android:** the kitchen-sink preview titles (English and Hindi).
- **Explainer guard:** shop-name words of 3 letters now count ("Sri Sai" was slipping through after the rename).
- **HUMAN_NEEDED:** the eval item and the 0005 item are done. New open item: reset the demo on Supabase after merge.

**Not done / next step:**
- After merge: reset the demo on Supabase (HUMAN_NEEDED), then sign in again on the dashboard.
- Then prompt 28.
- For prompt 31: the plan review found that the live re-plan may stall while round-one answers are pending, and that the ₹30 sample asks about Good Day. Both are recorded in `docs/reviews/2026-12-05-c2-plan-decision.md`.

**Decisions:** no new ADR (this carries out ADR-021's Bengaluru decision). Keys and slugs are kept: see the plan decision.
**Gates:**
- backend: ruff ✓ · pytest 131 passed, 137 Postgres tests skipped locally (CI runs them)
- contract regenerated
- web: lint ✓ · typecheck ✓ · vitest 22 ✓ · build ✓ · login screenshots 1440/390, light and dark
- android: no SDK here, so CI only
- review: codex ✓ and agy ✓ on the plan; PR review in `docs/reviews/2026-12-05-c2-pr-decision.md`

**Blockers / questions for Daivik:** none. The demo reset on Supabase needs your OK (HUMAN_NEEDED).

## 2026-12-05 15:30 · c1 remove Punjabi (ADR-020) · Daivik's Mac (Claude Code, autopilot W)
**Branch / PR:** c1-remove-punjabi · #54
**Done:**
- **Backend:**
  - `Locale` is en/hi.
  - Migration **0005** moves `pa` rows (users and consents to `en`; shop languages lose `pa`; catalogue `local_names` lose the `pa` key) and narrows both locale CHECKs. A populated migration test covers it.
  - Templates, speech, TTS, explain, the parser's number and cancel words, khata words and seed names have no Punjabi.
  - The WS speech auth maps an old `pa` to `hi`. REST gives 422 for `pa`.
- **Evals:**
  - The clip script's 8 Punjabi lines are now English, with the same items and totals.
  - `REPORT.md` was re-run without a key: script-text rules are 21/30 with 0 silently wrong; the LLM capture column is kept and labelled as pre-c1.
  - README Results follow it.
- **Web:**
  - `pa.json`, Anek Gurmukhi and `:lang(pa)` are gone. The picker offers English and Hindi.
  - A stale saved `pa` falls back to English (store validator plus vitest).
  - `pnpm test` now runs in web CI.
  - Screens: `docs/screens/c1/`.
- **Android:** `values-pa` is deleted. `IndicLanguages` is `hi` only. The kitchen sink's Punjabi preview became "Dark, Hindi". The contract was regenerated.
- **Docs:** PRD, CRITERIA C1, DEMO_SCRIPT F5, README, MASTER_WORKFLOW, DATA_MODEL, ARCHITECTURE, BUDGET, the open prompts 18–30, and an ADR-020 "done in c1" note.

**Not done / next step:**
- c2 (Bengaluru seed) can start.
- After merge: stop the old API and demo resets, run `alembic upgrade head` on Supabase (0005), then start the new build.
- HUMAN: re-run the evals with `NVIDIA_API_KEY` (see HUMAN_NEEDED).

**Decisions:** no new ADR (this carries out ADR-020). Kept on purpose:
- the Gurmukhi words in the UPI notification filter;
- the Gurmukhi digits in the answer number check;
- the synthetic generator's "veerji"/"te", until the key re-run.

Reasons: `docs/reviews/2026-12-05-c1-plan-decision.md`.
**Gates:**
- backend: ruff ✓ · pytest 128 passed, 136 DB tests skipped locally (no Postgres; CI runs them)
- web: lint ✓ · typecheck ✓ · vitest 22 ✓ · build ✓ · Playwright language menu 1440/390, light and dark ✓
- tokens `--check` ✓ · contract regenerated
- android: not run locally (no SDK on this Mac), so CI only
- review: codex ✓, agy ✓ on the plan and the PR; PR fixes in `docs/reviews/2026-12-05-c1-pr-decision.md`

**Blockers / questions for Daivik:** none.

## 2026-12-05 06:00 · p00 autopilot setup · Daivik (Claude Code)
**Branch / PR:** p00-autopilot · PR link in the PR list
**Done:**
- **Autopilot (ADR-022).**
  - `playbook/AUTOPILOT.md`: the rules and a queue of every remaining task with its dependencies and status.
  - `.claude/skills/autopilot/`: the parent loop (`/loop /autopilot`).
  - `.claude/agents/prompt-runner.md`: one task end to end, up to an open PR.
  - `playbook/HUMAN_NEEDED.md`: the only things a person must do.
- **AGENTS.md §2:** the autopilot override (second-opinion plan approval; the parent merges once CI is green and the review is clean).
- PR #50 (design v2) merged. CI on main is green.
- **LAPTOP_SETUP:** the command-line Android SDK route (no Android Studio needed); autopilot section.

**Not done / next step:**
- Start autopilot in a fresh session: `claude` → `/model opus` → `/loop /autopilot`.
- First tasks: c1 (remove Punjabi), then c2 (Bengaluru seed), then 28–30.
- The Android track waits for disk space (HUMAN_NEEDED).

**Decisions:** ADR-022 (autopilot; decided by Daivik on 5 Dec).
**Gates:** docs and config only. The PR's CI runs.
**Blockers / questions for Daivik:** see `playbook/HUMAN_NEEDED.md`: disk space for Android, secrets from Parv, the S24.

---

## 2026-12-05 05:00 · p11b design v2 final + tokens · Daivik (Claude Code)
**Branch / PR:** p11b-design-v2 · #50
**Done:**
- **The design is final** (ADR-021): the "paper world".
  - Live export: `design/v2/final/canvas-export.html`; stills in `design/v2/final/boards/`; start at `design/v2/README.md`.
- **The logo is final:** the st-bridge wordmark, with the "st" app icon on haldi. Files in `design/brand/logo/`, `app-icons/` and `web/favicon.svg`. The old arch logo and icons were removed.
- **Tokens v2.0.0** (`design/tokens.json`):
  - the v2 palette mapped to M3 (primary ink, secondary stamp green, tertiary carbon, error a deeper red that passes 4.5:1);
  - extended paper-world roles and the four fates;
  - Anek and Kalam families, widths, code figures and paper motion;
  - no pills.
  - The generator emits all of this; the Compose theme and web tokens were regenerated.
- **Web:** Anek Latin (with the width axis), Anek Devanagari and Kalam via next/font; the st-bridge wordmark in the header; `icon.svg` favicon. The sign-in page was checked light, dark and at 390 px.
- **Cleanup:** the exploration (19 directions, panels, logo rounds, first render) is out of the tree and kept under tag `design-v2-exploration`.
- **Docs:**
  - Superseded notes on `design/DESIGN.md` and `design/brand/BRAND.md`.
  - A v2 pointer at the top of prompts 18–34; prompts 06, 07 and 11 marked superseded.
  - AGENTS.md §5 is English-first (ADR-020); §6 points to v2.
  - `playbook/LAPTOP_SETUP.md` added.

**Not done / next step:**
- **Prompt 18 (Android foundation).** Install Android Studio first (see LAPTOP_SETUP).
  - Bundle the variable Anek Latin and Kalam fonts and swap `StockbridgeFonts`.
  - Build the launcher icons from `design/brand/app-icons/`.
- **Prompts 28–30:** give the dashboard pages the v2 objects (master book, carton unfold, stamps).
- **Punjabi removal in code** (`values-pa`, `pa.json`, the Gurmukhi indic rules): a separate cleanup PR (ADR-020).

**Decisions:** ADR-021, decided by Daivik on 5 Dec, with a Bengaluru demo and a white delivery icon tile.
**Gates:**
- web: lint ✓ · typecheck ✓ · vitest 20 ✓ · build ✓; sign-in screenshot light, dark and 390 ✓
- tokens: `--check` ✓, all contrast pairs ✓
- android: not run locally (no SDK on this Mac); CI lint, unit tests and assembleDebug ✓ on PR #50
- review: codex ✓, 4 fixed and 1 noted (`docs/reviews/2026-12-05-p11b-pr-decision.md`)
- backend: untouched

**Blockers / questions for Daivik:** none (answered on 5 Dec).

---

## 2026-12-04 15:30 · p11b design v2 (open prompt finalised) · Daivik (Claude Code)
**Branch / PR:** p11b-design-v2 · no PR yet
**Done:**
- Directions A to E rejected ("very trash", over-constrained). The reasons are in `design/v2/directions/README.md`.
- Final Claude Design prompt in `design/v2/OPEN_PROMPT.md`. It was researched by Claude (Anthropic docs and the frontend-design skill), Codex (highest effort, web search) and Gemini (agy, highest effort). How they were reconciled: `docs/reviews/2026-12-04-design-prompt-decision.md`.
- No attachments and no scripted numbers. The prompt asks for four or five directions, English UI, a new logo for each, and no ranking.
- ADR-020 rewritten: English is the main language, Punjabi is removed, Hindi maybe, Kannada if there is time.
**Not done / next step:**
- Daivik runs the prompt in Claude Design (the newest Opus, highest effort, attach nothing).
- Then collect the directions into `design/v2/directions/`, use the follow-ups if needed, run Step 5 (blind panel), and stop for the team vote.
**Decisions:**
- AI packshots are approved for the app (`assets/packs/SOURCES.md`).
- ADR-020 as above. AGENTS.md section 5 needs its own PR, approved by Daivik.
**Gates:** docs only · reviewed by codex/agy ✓ (the prompt)
**Blockers / questions for Daivik:** whether the demo stays on the Patiala route or moves to Bengaluru (ADR-020).

## 2026-12-03 02:30 · p11b design v2 (steps 3 and 4, paused at the usage limit) · Daivik (Claude Code)
**Branch / PR:** p11b-design-v2 · no PR yet
**Done:**
- **Pack images:** 8 AI-generated pack shots, made with Figma image generation and cut out with macOS Vision, in `design/v2/assets/packs/` (`SOURCES.md` says how).
- **Tooling:** a canvas renderer (`design/v2/tools/render.mjs`), a strings dumper (`tools/strings.cjs`) and the A to C output contract (`directions/CONTRACT.md`).
- **Canvases:** three Claude Design canvases, listed in `directions/CANVASES.md`. Nothing is published to them yet.
- **Directions A, B and C:** partial drafts in `directions/A|B|C/canvas/project/` and PNGs. All three designer agents stopped at the 5-hour limit, mid-follow-up. The team then judged the results over-constrained.
- **Wildcard D (Stitch):** the "Mitti" design system and an F4 draft. The Stitch MCP failed twice (empty screen list, timeouts), so the rest is handed to the web app in `directions/D/HANDOFF.md`.
- **Wildcard E (Codex image generation, "Akhbaar"):** complete, with F1, F2, F4, F3 light and dark, and the style sheet. Hindi checked word by word against HERO; the issues are in `directions/E/CHECK.md`.
- **New approach (Daivik):** one open, low-restriction prompt for Claude Design in `design/v2/OPEN_PROMPT.md`, asking for several named directions to choose from.

**Not done / next step:**
1. Daivik runs `design/v2/OPEN_PROMPT.md` in Claude Design (newest Opus, highest effort) with the listed attachments.
2. Optionally, finish D in Stitch web.
3. Then Step 5: put the chosen candidates in blind folders, run the AI panel (Codex and agy) and the team vote. Claude never picks the winner.
4. Don't resume the A, B and C agents unless Daivik asks.

**Decisions:**
- English is the default language.
- Kannada replaces Punjabi: **ADR-020, Proposed**, needs Daivik's approval and a choice on the Patiala story, option (a) or (b).

**Gates:** docs and design files only, no app code changed · reviewed by codex/agy ✗
**Blockers / questions for Daivik:**
- Approve or change ADR-020.
- Run the open prompt.
- Allow the `gh pr` permission rules before Step 7's PR.

---

## 2026-12-03 01:40 · p11b design v2 (steps 0 to 2, step 3 starting) · Daivik (Claude Code)
**Branch / PR:** p11b-design-v2 · no PR yet (Step 7 opens it)
**Done:**
- Design v2 workflow in `design/v2/WORKFLOW.md`. The step-by-step log is `design/v2/PROGRESS-DESIGN.md`; read that first.
- Tools set up: agy (Daivik's work Google account), pnpm 12.23.0, adb, Stitch MCP (user scope), Motion MCP in `.mcp.json`, and skills (impeccable, motion, imagegen-*, m3-expressive-compose). Installed skills are git-ignored; install commands are in PROGRESS-DESIGN.md.
- Step 1 context pack: `design/v2/BRIEF.md`, `HERO.md`, `DISLIKES.md`, `anti-refs/`.
- Step 2: `design/v2/MASTER_BRIEF.md`, the paste-ready brief reconciled with HERO.md.

**Not done / next step:** Step 3 (directions A, B, C in Claude Design) and Step 4 (D in Stitch, E by Parv). Then Step 5: the AI panel and the team vote at 18:00. Claude never picks the winner.
**Decisions:** none yet. The winner and its ADR come in Steps 5 and 7.
**Gates:** docs only, no code changed · reviewed by codex/agy ✗ (not yet)
**Blockers / questions for Daivik:**
- Allow the `gh pr` permission rules, needed for Step 7's PR.
- Confirm the Stitch API key was made on Daivik's personal Google account.

---

## 2026-11-30 · p27 dashboard shell + live twin · Parv (Claude Code)
**Branch / PR:** p27-dashboard-shell · PR link in the PR list
**Done:**
- **Dashboard app** in `web/` on the generated tokens and API client: phone + **simulated OTP** sign-in for the distributor admin and accountant (owners and drivers are turned away), sidebar at 1280 px, rail from 768 px, top bar + menu sheet on phones, route switcher, command palette (⌘K / Ctrl K: pages, shops, routes, theme, language), light/dark/system theme, English/Hindi/Punjabi (`web/messages/*.json`; hi/pa **need native review**).
- **Live:** `web/src/lib/live/use-route-live.ts`: WebSocket `/v1/ws/route/{id}` with the token in the first message, resume from the last `seq`, `resync`, close codes, SSE fallback after two failed sockets; events invalidate TanStack Query caches. Verified: a cash sale saved as Sharma's owner showed in the open twin drawer (Tata Salt 10 → 8) and the live line within a second.
- **Overview:** refusal card (Bread 0712 at Sharma, brand claim), KPI strip with count-up (₹5,018 at risk, 5 lots; moving; expiry avoided; waiting; stock-outs 3), MapLibre map on OSM tiles with the OSM credit and pins by worst lot, Run agent (POST, then follows `agent.*` events; disabled while a cycle is open), what the agent did. 390 px: KPIs 2×2, Run agent pinned.
- **Route twin:** shops × items grid (row-virtualised, sticky shop column and header, items that need attention first), cells with state icon, units, expiry, batch, rate, days of stock or what happens to it; shop drawer with lots by batch and a 14-day sales chart (today live). Loading skeletons, empty, error with Try again, paused-live states.
- **Backend:** `GET /v1/routes/{id}/twin` (**ADR-019**, additive): the agent's own twin (rates, cover, at-risk lots, item totals per day). The admin can't read bill lines, so this was the only honest source of rates; the accountant gets stock only. Clients regenerated. Test: `backend/tests/test_twin_api.py`.
- Tests: vitest 20 (twin maths, live invalidations, message key/placeholder parity, formats); Playwright smoke 5 (`pnpm e2e`, needs API + web): login → overview → twin → drawer, dark via palette, 390 px, Hindi, owner refused. Screenshots: `docs/screens/web/`.

**Not done / next step:**
- **Vercel deploy skipped** (Amogh's account). Steps in `web/README.md` (root `web/`, `BACKEND_URL`, `NEXT_PUBLIC_WS_URL`).
- **Daivik:** approve ADR-019 (new read-only endpoint).
- Native review of hi/pa strings (`web/messages/`).
- Next dashboard prompts add their pages to `web/src/components/shell/nav.ts` (at-risk lots, agent run, approvals, documents, delivery, what-if, impact, settings).
- OSM's public tiles are fine for a demo, not for real traffic; pick a tile host before launch.

**Decisions:** ADR-019 (route twin endpoint). Session token in `localStorage` for the prototype. REST through a Next rewrite (no CORS on the API); the socket connects straight to the API.
**Gates:** web lint ✓ · typecheck ✓ · vitest 20 ✓ · build ✓ · Playwright 5/5 ✓ (local, against Supabase seed) · backend ruff ✓ · pytest 126 passed, 135 skipped locally (Postgres; CI runs them) · plan: codex ✗ (quota) / agy ✗ (headless permission) → own check (`docs/reviews/2026-11-30-p27-plan-decision.md`) · PR: fresh reviewer subagent, 12 findings, 11 fixed (`docs/reviews/2026-11-30-p27-pr-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** ADR-019 approval.

---

## 2026-11-28 · p17 evals v2 · Parv (Claude Code)
**Branch / PR:** p17-evals · PR link in the PR list
**Done:**
- **One command:** `uv run python -m evals.report` (from `backend/`) writes `backend/evals/results/REPORT.md` and `evals.json` (for the dashboard's Impact and Evals page, prompt 29); every metric carries `source` (synthetic, team_script_text, measured_team_clips) and `n`. How-to: `backend/evals/README.md`.
- **Real-speech eval** `backend/evals/eval_speech.py`: clips from `SPEECH_CLIPS_DIR` + `docs/field/clips_truth.csv` + the script; on-device text (optional `device_text.csv`), Sarvam with keyterms, without keyterms (2 calls per clip, cached); item-word error rate, parser-only and end-to-end F1, silent wrong with/without checksum, taps per saved sale, latency p50/p95; quiet/noisy and language splits. Tested on a generated-tone fixture with a fake transcriber. **No clips yet: REPORT says "real-clip results pending: no team clips recorded yet".**
- **Parser ceiling on the 30 script lines (team-written text):** rules 18/30 saved correct, LLM 23/30, **0 saved wrong** for both. The catalogue's Devanagari/Gurmukhi names miss word orders the script uses; not tuned to the script (leakage).
- **Synthetic capture (300 conversations):** LLM column added. Rules: 203/224 UPI auto-correct, 1 silently wrong, 53 wrong without checksum, F1 0.941. LLM: 135/224, 1 silently wrong, 106 without checksum, F1 0.77 (drops quantities); p50 1.07 s.
- **Backtest (synthetic, 40 shops, 90 days, 5 seeds):** fresh cycle per route day, 14-day decline/cap memory, unanswered requests expire, common random numbers. Expired stock ₹3,247 → ₹116 (−96%), stock-out days −8%, lost sales −5%, 0.48 owner requests per shop per week.
- CI runs the report as a smoke test (`--no-llm --offline`, temp folder). README Results rewritten from REPORT.md.

**Not done / next step:**
- **Parv, after recording (by 4 Dec):** set `SPEECH_CLIPS_DIR` in `backend/.env`, run `uv run python -m evals.report --only speech` (60 Sarvam calls, ~5–10 min), commit `backend/evals/results/`, update the README Results speech section.
- Backtest through the database agent service (deferred; see `docs/reviews/2026-11-28-p17-decision.md`).
- Capture: the LLM parser drops quantities; rule parser needs more local-name word orders from field notes (not from the clip script).

**Decisions:** none new (no stack or contract change; `SPEECH_CLIPS_DIR` setting added).
**Gates:** backend ruff ✓ · pytest 126 passed, 132 skipped locally (Postgres) · plan: codex ✓ / agy ✗ (empty) · PR: codex ✓ / agy ✓ (`docs/reviews/2026-11-28-p17-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** none.

---

## 2026-11-27 · p10 distributor dashboard screens · Parv (Claude Code)
**Branch / PR:** p10-dashboard-screens · PR link in the PR list
**Done:**
- **All 10 prompt screens plus a States and motion page** in `design/screens/dashboard/`, as full web pages: every page at **1440 px light and dark** and **1280 px**; Overview and Agent run at **390 px** light and dark; Overview at **200 % zoom**; Overview in Hindi and Agent run in Punjabi (43 PNGs, about 3 MB). Overview `design/screens/dashboard/index.html`.
- Screens: Overview (refusal card, ruled KPI strip, drawn route map by risk, Needs you, trace), Route twin (shops × lots by batch and expiry, selling rate, live sale line, shop drawer with a 14-day chart), At-risk lots (take back / clearance / refused / too far out, why, value, total ₹5,018), **Agent run** live and done (plan as a flow, two approval gates per move, trace detect → refuse → plan → ask → remember → re-plan → commit → route), Approvals (WhatsApp fallback, Simulated), Documents (9 drafts, CN-0412 preview, Tally export Simulated), Delivery (5 → 9 and 2 → 6 live change, owner-confirmed stops, live map), What-if, Impact and evals (numbers from `backend/evals/results/*.json` with their files; real speech and latency "Pending, no claim made"), Settings (policy from `twin.Policy`, consent records, who can sign in).
- Same family as the phone apps: built on `design/system/sheet.css` and the generated tokens; one story with the shop and delivery boards (PRD journeys e, f, g). Responsive CSS: sidebar 1440, rail 1280, glance 390.
- **Copy in en, hi and pa for every string** (434) in `src/strings.js`; `STRINGS.md` generated; `src/check.mjs` blocks missing languages, unknown keys, raw hex and em dashes before each render.
- `design/screens/dashboard/DESIGN.md` (story, layout rules, per-screen notes, motion table with reduced-motion fallbacks); linked from `design/DESIGN.md` §6.

**Not done / next step:**
- **Native review of Hindi and Punjabi** (`design/screens/dashboard/STRINGS.md`).
- Prompt 19 builds these pages: what-if needs an endpoint that reruns the planner, Remind needs a reminder endpoint (both are contract changes through `docs/DECISIONS.md`). Use shadcn Button/Link (the mock-ups use spans) and Tailwind type/spacing tokens.
- Dark-mode surface steps are close together (also seen in prompt 08): a design-system pass on tokens.
- Headless Chrome lays out at 500 px minimum; `render.sh` renders 390 px views through a 390 px iframe. The shop/delivery boards are not affected (phone frames are drawn inside wide pages).

**Decisions:** none new (no stack or contract change). Output folder `design/screens/dashboard/` per the lead's brief (the prompt file says `web/`).
**Gates:** design files only, no app code · `check.mjs` ✓ (434 strings ×3, no raw hex, no em dashes) · plan: codex ✓ / agy ✓ after piping context (`docs/reviews/2026-11-27-p10-plan-decision.md`) · design critique: fresh reviewer (12) + codex (8) + design hook (1): 15 fixed, 7 kept with reasons (`docs/reviews/2026-11-27-p10-design-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** none.

---

## 2026-11-27 · p09 delivery app screens · Parv (Claude Code)
**Branch / PR:** p09-delivery-screens · PR link in the PR list
**Done:**
- **10 boards, light and dark (20 PNGs, each under 0.5 MB)** in `design/screens/delivery/`, covering all 7 prompt screens: Today (route summary, location consent, loading, no route, saved route when offline), Route (drawn route map with numbered stops, current stop expanded, Google Maps hand-off), Stop pick-up at Sharma (count, batch check, owner confirms on their phone, papers) and drop at Bansal (count, code fallback, delivered), Live change (journey g re-plan: Bansal only 3, School Road +4, Sharma 5 → 9, with a timed motion strip for the re-order; a stop removed), Exceptions (shop closed, owner away, count mismatch, owner says no; each sends a report), Day end (summary, what goes back to the godown, sync), Offline (queued count, waiting to send, back online, change after reconnect, couldn't send), plus English and Punjabi versions of Today, Route and Count. Overview: `design/screens/delivery/index.html`.
- Same product family as the shop app: `src/delivery.css` imports the shop mock-up CSS and adds only the route pieces and outdoor sizes. Copy single-sourced in `src/strings.js` (198 strings); `STRINGS.md` generated. `design/screens/delivery/DESIGN.md` has a section per screen; linked from `design/DESIGN.md` §6.
- The driver never sees prices or other shops' sales; papers are marked "Draft for the accountant".

**Not done / next step:**
- **Native review of Hindi and Punjabi** (`design/screens/delivery/STRINGS.md`); Punjabi for screens outside the 3 variants in prompt 18.
- Two small contract questions for later prompts (DESIGN.md Open): an endpoint for confirm-by-code when the owner's phone is away, and an `owner_refused` reason in `StopFail`. Neither is drawn as working until it exists.
- Prompt 18/20s: build these in Compose; check 200 % font scale and sunlight on the S24.
- agy (Antigravity CLI) fails headless because a "command" tool permission is auto-denied; it needs an allow-rule in its settings.

**Decisions:** none new (no stack or contract change). Batch scanning not drawn (would add ML Kit).
**Gates:** design files only, no app code · no raw hex or em dashes in the mock-ups · plan: codex ✓ (9 points, 6 accepted) / agy ✗ (`docs/reviews/2026-11-27-p09-plan-decision.md`) · design critique by a fresh reviewer: 12 points, 10 fixed, 2 partly, kept parts with reasons (`docs/reviews/2026-11-27-p09-design-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** none.

---

## 2026-11-27 · p08 shop app screens · Parv (Claude Code)
**Branch / PR:** p08-shop-screens · PR link in the PR list
**Done:**
- **17 boards, light and dark (34 PNGs, 8 MB total, each under 0.5 MB)** in `design/screens/shop/`, covering all 12 prompt screens: onboarding (language read out loud, mic, payment-alert and data consent, JanAI Café helper setup, catalogue from a bill photo tagged Simulated, mic refused → Manual), Home, Counter Auto (listening, live items, UPI arriving, saved), the one-tap question / doesn't add up / mic and alert failures, Manual (tiles, say items, keypad), Bills (list, detail, cash confirm), Requests (return, clearance, refused move, detail with what you get and why, Only some, approved, receiving shop), Stock (list, lot detail, helper stock check), Khata, Reorder within budget (Bansal), Weekly report, Settings (withdraw consent, demo tools), Network lost and back, plus a States board and English and Punjabi versions of Home, the one-tap question and Requests. Each board has motion notes (enter, select, success) and state rules. Overview: `design/screens/shop/index.html`.
- **Copy single-sourced** in `design/screens/shop/src/strings.js` (317 strings, en/hi, pa for the shared strings and the 3 variant screens); `STRINGS.md` is generated per screen. Prompt 18 turns it into Android resources.
- `design/screens/shop/DESIGN.md`: a section per screen (layout, components, states, strings), plus how the screens were made. Linked from `design/DESIGN.md` §6.
- Google Stitch was skipped (no access), and Claude Design was not available. The screens are HTML mock-ups at 412 × 915 dp built only from the generated tokens, rendered with `design/screens/shop/render.sh`.

**Not done / next step:**
- **Native review of Hindi and Punjabi** (`design/screens/shop/STRINGS.md`). Punjabi is still missing for the screens outside the 3 variants (shown as "–"); add it in prompt 18.
- Prompt 18: build these screens in Compose with `StockbridgeTheme`. Check 200 % font scale on the S24 (the mock-ups are at 100 %).
- Dark-mode status containers are quite saturated on large cards (mismatch, home error). Consider re-tuning the tokens in a design-system pass.

**Decisions:** none new (no stack or contract change). Horlicks expiry follows the PRD (17 Jan).
**Gates:** design files only, no app code · no raw hex or em dashes in the mock-ups · plan: codex ✗ / agy ✗ (empty answers), checked by hand (`docs/reviews/2026-11-27-p08-plan-decision.md`) · design critique by a fresh reviewer: 15 points, 13 fixed, 2 kept with reasons (`docs/reviews/2026-11-27-p08-design-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** none.

---

## 2026-11-27 · p07 design system · Parv (Claude Code)
**Branch / PR:** p07-design-system · PR link in the PR list
**Done:**
- **`design/tokens.json`**, the single source, direction Bahi: every M3 colour role for light and dark (surface containers, inverse and fixed roles), extended brand/success/warning/info with containers, 6 chart colours; M3 type scale with emphasized weights, a shop override (body 16) and an Indic override (min 14, line height 1.5×, 1.3× for headings, no tracking); shape scale incl. the Expressive steps and a selection morph; spacing; elevation; expressive and standard springs (equal to material3 1.5.0 `MotionTokens`), web durations and easing.
- **`node scripts/gen-tokens.mjs`** (no dependencies) writes the Android theme (`android/core/designsystem/.../theme/`: `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Motion.kt`, `Theme.kt` with `MaterialExpressiveTheme`) and the web tokens (`web/src/styles/tokens.css`: CSS variables, Tailwind v4 theme, shadcn variables; `web/src/styles/motion.ts`). `--check` runs in the web CI job; generation stops if any listed colour pair fails AA.
- **Fonts:** UI type is now Noto Sans + Noto Sans Devanagari + Noto Sans Gurmukhi in every language, headings SemiBold; Inter dropped, Fraunces kept for the wordmark and deck only. Reasons in `design/brand/BRAND.md` §6 (amended). Web loads them with `next/font`.
- Compose added to `core/designsystem` only (BOM 2026.11.01, material3 1.5.0 pinned, Compose compiler plugin 2.2.10). Compose 1.13 needs compileSdk **37.1**, so every module now sets `compileSdkMinor = 1` (version catalog). `@Preview` kitchen sink: light, dark, Hindi, Punjabi, 200 % font.
- `design/COMPONENTS.md` (every component in the prompt: purpose, states, Android API, web primitive, motion), `design/DESIGN.md`, component sheet and kitchen sinks (`design/system/`, rendered to `design/screens/system-*.png`, light and dark), Figma file **Stockbridge – Hand-off** (`design/FIGMA.md`).

**Not done / next step:**
- **The Kotlin is verified only by the CI android job** (no JDK on this Mac). Look at the PR's android check first.
- Prompt 18: bundle the Noto font files (400/600, subset) in `core/designsystem/src/main/res/font/` and change `StockbridgeFonts.text`; copy the app icons into the app modules; apply `StockbridgeTheme` in both apps.
- Prompt 27: add shadcn/ui; its components pick up the generated variables.
- Outline the wordmark (BRAND §12). Check the paper surface in sunlight on the S24.
- Figma holds images only (View seat). Turn tokens into Figma variables if an editor seat appears.

**Decisions:** UI fonts changed to the Noto family (BRAND §6; no stack change). Compose in `core/designsystem` is in the fixed stack.
**Gates:** tokens generator + AA check ✓ · web lint/typecheck/build ✓ · android: CI ✓ (first run failed on compileSdk 37.0, fixed) · backend CI ✓ · plan: agy no answer, codex out of usage, checked against material3 1.5.0 sources · diff reviewed by a fresh subagent: no compile errors, 10 points all fixed (`docs/reviews/2026-11-27-p07-pr-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** none.

## 2026-11-27 · p06 brand · Parv (Claude Code)
**Branch / PR:** p06-brand · PR link in the PR list
**Done:**
- **Three brand directions** in `design/brand/` (Claude Design `/design` was not available in this session, so they are files: Markdown, JSON, SVG, HTML previews rendered to PNG): **Bahi** (paper, ink blue, bahi-khata red), **Dhoop** (white, black, signboard green; sunlight first), **Tijori** (steel and brass). Each has a moodboard, light and dark palette with roles, a Latin + Devanagari + Gurmukhi type pairing, an icon style and the Shop home with a pending approval in en/hi/pa (`previews/direction-*.png`).
- **Chosen: Bahi** (approval waived by Parv). Why: it says "ledger", it is local without being a costume, the team liked this palette in the deck, ink blue is a safe colour for one-tap approvals, and contrast holds. Reasons and trade-offs in `BRAND.md` §2. Switch with one line: `"chosen"` in `design/brand/directions.json`, then `python3 design/brand/tools/build.py`.
- Logo mark, wordmark and lockup (`logo/`), Android adaptive icons for Shop and Delivery as SVG and vector drawables with monochrome layers (`app-icons/`), favicon and OG image (`web/`).
- `BRAND.md`: colour roles, type rules (14 sp minimum in hi/pa, Latin digits, serif for Latin only), icons, **voice and tone** (principles, words to use and avoid, 12 example strings in en/hi/pa, notes for re-toning the prompt 16 templates), **motion** (what moves and why; M3 Expressive spring tokens mapped to Motion web springs), and the slop check.
- `CONTRAST.md` (generated): 174 pairs across all three directions, light and dark, **0 AA failures**.

**Not done / next step:**
- **Native review** of the Hindi and Punjabi in `BRAND.md` §8 and the previews (same reviewer as the prompt 16 templates).
- Test the paper surface in direct sun on the S24 and a cheap phone before prompt 07 freezes tokens.
- Prompt 07: `design/tokens.json` from `directions.json` (`bahi`), confirm the spring values against `MotionTokens`, outline the wordmark, copy the icon layers into the app modules.
- Apply the §8 re-toning to `backend/messaging/templates.json` and clear the `brand` review flags.

**Decisions:** brand direction Bahi (no stack change, no ADR needed).
**Gates:** no app code changed (design files only) · contrast script 0 failures · vector drawables pass `xmllint` · reviewed: codex ✗ (out of usage), agy ✗ (no output), fresh subagent ✓, 9 points accepted (`docs/reviews/2026-11-27-p06-brand-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** none. Parv can switch direction with a one-line request.

---

## 2026-11-27 · p16 owner messaging, vernacular messages, voice replies · Parv (Claude Code)
**Branch / PR:** p16-messaging · PR link in the PR list
**Done:**
- **Templates** (`backend/messaging/templates.json`, `templates.py`): 22 keys in en/hi/pa: the four agent asks, reminder, changed, expired, answered, declined, bill outcomes (`sale.saved`, `cash_confirmed`, `needs_answer`, `flagged`, `voided`) and the template answers for questions. Each key lists its params; filling is one regex pass over `{name}` with cleaned values (no braces, control, bidi or zero-width characters; grapheme-safe cut). Rupees with Indian grouping, dates and weekdays per language, catalogue local names for items. **Privacy rule:** receiver keys list only the receiver's own numbers; a test renders them with poisoned params (giver's name, sales, stock). **Every Hindi and Punjabi string is marked "needs native review", and all wording "needs brand review"** (no `BRAND.md` yet).
- **Owner messaging agent** (`messaging/explain.py`, `POST /v1/requests/{id}/ask`): Lyzr if `LYZR_API_KEY` + `LYZR_AGENT_ID`, else the NIM model with the same prompt, else a template. Grounded on that one request and a fixed policy; earlier questions only (answers never sent back); output checks (no number outside the grounding, Devanagari/Gurmukhi digits included; no other shop's name; length). The trace (`explain` step) and the audit log say who answered and why the others were skipped; the question text is not stored. 10 questions a minute per user. **The live Lyzr path is untested** (no key): mocked tests only.
- **Voice** (`speech/tts.py`): `GET /v1/requests/{id}/audio`, `GET /v1/sales/{id}/audio` (and `/message` for both) via Sarvam Bulbul `bulbul:v3`, cached on disk per (model, speaker, locale, text), one live call per message under concurrent taps, 503 `tts_unavailable` when off. Live check: 3 calls (en, hi, pa) for one take-back ask, 3.1 to 4.8 s each, valid WAV of 12 to 14 s. One NIM explain call each in Hindi and Punjabi, under 1 s.
- **WhatsApp fallback** (`messaging/whatsapp.py`): `MessageSender` seam; the agent's two fallback points now render the owner's message in the owner's language and send it through the **simulated** sender (logs key, locale, length; audit row keeps the text and "Simulated WhatsApp").
- ADR-018 (Proposed); ARCHITECTURE §8.4 and the components table; README and backend README; `.env.example` (`LYZR_API_KEY`, `LYZR_AGENT_ID`, optional TTS settings). Contract and clients regenerated. No migration.

**Not done / next step:**
- **Parv: get a native speaker to check the Hindi and Punjabi in `backend/messaging/templates.json`**, then clear the `review` flags per language. Brand review once prompt 06 writes `BRAND.md`.
- **When Lyzr credits arrive:** create the agent in Lyzr Agent Studio, set `LYZR_API_KEY` and `LYZR_AGENT_ID`, ask one question through `/v1/requests/{id}/ask` and check the trace says Lyzr.
- The apps (prompts 18, 25) add the Listen button (hide it when `tts_available` is false) and the "Ask" box on a request card.
- The TTS cache is per-process disk: move it to object storage before running more than one instance.

**Decisions:** ADR-018 (new, needs Daivik).
**Gates:** backend ruff ✓ · 245 passed on local Postgres 16 ✓ (42 new) · eval runs ✓ · contract + clients regenerated ✓ · web lint/typecheck/build ✓ · android: CI · plan reviewed by agy ✓ and a fresh subagent ✓ (codex out of usage until 26 Dec; `docs/reviews/2026-11-27-p16-plan-decision.md`) · diff reviewed by agy ✓ and a fresh subagent ✓, 18 points: 11 fixed, 6 rejected with reasons (`docs/reviews/2026-11-27-p16-pr-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** approve ADR-018. Native review of hi/pa templates.

---

## 2026-11-27 · p15 agent v2 · Parv (Claude Code)
**Branch / PR:** p15-agent-v2 · #41
**Done:**
- **The agent runs on rows** (`backend/app/agent/`, ADR-017). A worker in the API process claims `agent_cycle` rows with a 60 s lease. Each step is one transaction under the route lock; CP-SAT runs off the event loop and outside the lock. A crashed step is reclaimed after a restart (tested). Every trace line is stored on the cycle and emitted as `agent.step` (office only). The seeded route plays the DEMO_SCRIPT story: ₹5,018 at risk → bread refused (brand claim) → Bansal "only 3" → Arora says no → round 2 asks Kaur, holders not re-asked → 6 moves, ₹3,959.
- **Memory** (`shop_memory`, migration **0004, additive**): declines and caps for 14 days, usual answer time, preferred channel. Used in planning, shown in the trace, and forgettable by the owner or the admin.
- **Recovery:** reminder (4 h, or sooner in a short window), WhatsApp fallback (8 h, **Simulated**), expiry → re-plan, re-ask a receiver cut short, at most 4 rounds, `POST /v1/stops/{id}/fail` (next visit day, or cancel and re-plan).
- **Approvals:** both owners' yes before anything commits; conditional reservation and budget updates; accountant-only export (**Simulated** Tally); `GET /v1/audit-events`.
- **Documents:** PDF drafts (`docs_gen/`, `fpdf2`) with HSN, taxable value, CGST/SGST and place of supply; a bill of supply when the selling shop has no GSTIN; a draft disclaimer; GSTINs never invented.
- **Reorder** (`agent/reorder.py`): within the weekly budget, take-back before fresh; the owner edits and sends; the office lists sent orders. **Khata** (`agent/khata.py`): ledger plus voice lines ("Sharma ji 120 udhaar"), never shown to the distributor.
- **Planner:** 40 shops × 200 lots went from 2.06 s to 1.26 s on the dev Mac (benchmark test, < 2 s).
- Tests: 203 pass on local Postgres 16 (29 new: A1–A6 scenarios, documents, reorder, khata, rules, benchmark). Contract and clients regenerated.

**Not done / next step:**
- **Apply migration 0004 to Supabase after merge** (`cd backend && uv run alembic upgrade head`, session pooler URL). The seed does not need re-running.
- **Parv: check the GST fields with our CA parent before the demo**: `backend/docs_gen/gst.py` (HSN and rate per category, marked indicative), the credit-note wording, and the bill of supply for kirana-to-kirana clearance.
- Prompts 25/26: build route plans from `approved` + `picked_up` moves, and handle a failed drop with the stock on the van (`docs/reviews/2026-11-27-p15-pr-decision.md`, deferred #4).
- Clients render `request.*` message keys (`request.give.take_back`, `request.take.clearance`…) with their params in en/hi/pa; the trace text is English for the dashboard.
- Follow-ups: weekly reset of `spent_this_week`; cross-cycle memory of a holder's "no"; turn take-back lines of a sent reorder into agent requests.

**Decisions:** ADR-017 (new, needs Daivik). `fpdf2` added (pure Python library, not a stack change). No LLM in money decisions.
**Gates:** backend ruff ✓ · 203 passed on local Postgres 16 ✓ · contract + clients regenerated ✓ · web lint/typecheck/build ✓ · android: CI · plan reviewed by a fresh subagent ✓ (codex out of usage, agy no output) · diff reviewed by a fresh subagent ✓, 15 findings: 12 fixed, rest deferred with reasons (`docs/reviews/2026-11-27-p15-pr-decision.md`) · CI: see PR #41
**Blockers / questions for Daivik:** approve ADR-017.

---

## 2026-11-27 · p14 speech and capture service · Parv (Claude Code)
**Branch / PR:** p14-speech · PR link in the PR list
**Done:**
- **Two speech paths, one flow.** On-device text: `POST /v1/counter/{shop_id}/heard`. Sarvam: `WS /v1/ws/speech/{shop_id}` streams 16 kHz PCM to Sarvam's realtime socket (`saaras:v4`, codemix, ≤ 50 keyterms from the shop's best sellers, cached per day) and returns partials, finals and parsed items. **Audio is never stored** (forwarded in memory; transcripts not logged; lines keep matched words only, digit runs scrubbed). Client: `speech/sarvam.py`.
- **Parsing.** Capture now works on the distributor's DB catalogue (`capture/catalogue.py`, paise) with local names in Devanagari/Gurmukhi, Hindi/Punjabi number words, and cancellations ("nahi, rehne do"). LLM parse uses constrained JSON (`response_format` json_schema, ids as an enum), guardrails (unknown ids dropped, qty 1–50), 2 s timeout, rules behind it. The capture eval still runs and its numbers are unchanged (it keeps the 18-item seed catalogue).
- **Model choice.** The old `.env.example` default isn't on our key. Measured candidates on 5 real parse calls: the chosen default (in `app/config.py` and `.env.example`) had p50 0.95 s and 5/5 correct; numbers in the PR. `STOCKBRIDGE_MODEL` added to the main checkout's `backend/.env`.
- **Auto mode matching** (ADR-016, migration **0003, additive**: `counter_session`, `counter_line`). A payment (`POST /v1/payments/notification`) takes unconsumed lines of the last 120 s: fits → saved (FEFO stock, `sale.saved` + `stock.changed`); two packs → `needs_answer` (one question, FCM); fits only by leaving lines out (TV, next customer) → `needs_answer` confirm, never saved alone; nothing fits → flagged, lines kept. Payment before words waits 30 s. Duplicate notification → the first result. Cash in Auto mode: `POST /v1/counter/{id}/close`. One tap: `POST /v1/sales/{id}/answer`. Manual mode: `POST /v1/sales` (tiles or text).
- **UPI parser** `capture/upi.py`: PhonePe, Google Pay, Paytm, BHIM credits in English and Hindi; debits, requests, refunds, cashback ignored. **Fixtures are synthetic.**
- **Fallbacks** (Sarvam → device text, LLM → rules, nothing heard → Manual prompt) each write an `agent.step` event. **Latency**: `timings_ms` on every response and a `capture.latency` log line.
- **Live check** with a synthetic Hindi clip (macOS TTS) through real Sarvam and the real LLM: saved ₹50 bill, ~1.7 s after the final transcript (`docs/reviews/2026-11-27-p14-live-check.md`).
- Tests: 174 (58 new) pass on local Postgres 16. A fresh reviewer found 11 issues in the diff; all fixed (`docs/reviews/2026-11-27-p14-pr-decision.md`).

**Not done / next step:**
- **Real-clip check pending**: record the team clips (`docs/field/clip_script.md`) and stream one through the socket (prompt 17 runs the speech eval).
- Apply migration 0003 to Supabase after merge (`uv run alembic upgrade head` with the session pooler URL), then `POST /v1/demo/reset` so the seed's new local names (नमक) load.
- Real UPI notification samples are needed to replace the synthetic fixtures (prompt 20).
- `PATCH /v1/sales/{id}` (owner fixes a flagged bill) is not built yet.

**Decisions:** ADR-016 (new, needs Daivik). Raw notification text is accepted only in demo mode (§8.2: the phone drops the payer).
**Gates:** backend ruff ✓ · 174 passed on local Postgres 16 ✓ · eval runs ✓ · contract + clients regenerated ✓ · web lint/typecheck/build ✓ · android: CI · plan reviewed by a fresh subagent ✓ (codex out of usage, agy empty) · diff reviewed by a fresh subagent ✓, 11 findings fixed · CI: see the PR
**Blockers / questions for Daivik:** approve ADR-016.

---

## 2026-11-27 · p13 real-time layer · Parv (Claude Code)
**Branch / PR:** p13-realtime · PR link in the PR list
**Done:**
- **Settled the prompt-vs-architecture conflict** (ADR-015): the prompt's paths and event names, the architecture's security (first-message auth, scope from the database, per-audience projection), replay from the `event` table plus `resync`, idempotency keys kept 7 days. ARCHITECTURE §5 rewritten; DATA_MODEL, READMEs updated.
- **Events** (`backend/app/realtime/`): `EventType` registry (prompt 13's 13 names + `sale.updated`, `request.updated`, `move.updated`, `delivery.updated`, `consent.changed`, `demo.reset`); an unknown type can't be written. p12's `twin.changed` is now `stock.changed`. Projection per audience (admin, accountant, driver, shop) is allow-list and fail-closed: drivers get allow-listed fields only, the dashboard gets sale item totals only, a shop only events about itself. In-process `LocalBroker` behind a `Broker` interface; `publish` only enqueues.
- **WebSocket** `/v1/ws/route/{id}` (office → `route:`, assigned driver → `delivery:`) and `/v1/ws/shop/{id}` (owner, counter helpers). `{"type":"auth","token","last_seq","route_id"}` first; replay → `ready`/`resync` → live; ping every 15 s with a scope re-check; an admin's change to a user evicts their streams at once; a cursor or event from another route can't move a shop's cursor. **SSE** fallback and a JSON catch-up page on the same code. `scripts/tail-events.sh` prints a stream live.
- **FCM**: `POST /v1/devices`, `DELETE /v1/devices/{id}`, `device_token` table (migration **0002, additive**; applied to Supabase and checked through the MCP: head 0002, 29 tables all RLS, no anon grants). Data-only pushes (ids + deep link) for `request.created`, `route.updated`, `sale.needs_answer`; recipients read at send time. Off until `FCM_CREDENTIALS_FILE` is set.
- **Idempotency-Key on every write endpoint** (a test walks the contract). Non-route writes store the record in the same transaction; a concurrent duplicate rolls back and returns the stored response. Hourly purge: keys 7 days, events 30 days.
- **Tests**: 116 (30 pure + 86 on Postgres): role filtering live and replayed, resume without gaps, `resync` cases, a shop moving route, seq order under 20 concurrent writes, a real queue overflow and resume, eviction, heartbeat backstop, SSE resume, projection per type, push recipients (café helpers and disabled users excluded), idempotent retries of all 14 write endpoints and concurrent duplicates (including creates with a natural key).
- Checked by hand on a local server: dashboard and Sharma's app got `stock.changed`, Bansal's app got nothing, `tail-events.sh` printed it.

**Not done / next step:**
- **No Firebase project yet**, so "a phone receives the push" is proven only with a fake sender. To finish: create the Firebase project, put the service-account JSON outside the repo, set `FCM_CREDENTIALS_FILE`, and register a token from the shop app (prompt 18) — steps in `backend/README.md`, "Live updates".
- Snapshot endpoints with `as_of_seq` (plan, inbox) belong to the prompts that build those entities (rule in ARCHITECTURE §5.4).
- Clients (prompts 18, 25, 27) follow ARCHITECTURE §5.4: keep the last `seq`, reconnect with it, handle `resync`.
- More than one API process needs a shared broker (LISTEN/NOTIFY or Redis); replay already reads Postgres.
- `app_user.fcm_token` is unused; drop it in a later migration once nothing on `main` reads it.

**Decisions:** ADR-015 (new, needs Daivik). Keys 7 days rather than 48 h. Migration 0002 kept additive so `main` keeps working on the shared database before merge.
**Gates:** backend ruff ✓ · 116 passed on local Postgres 16 ✓ · web lint/typecheck/build ✓ with the regenerated types · contract regenerated ✓ · plan reviewed by codex ✓ / agy ✗ (empty answers; `docs/reviews/2026-11-27-p13-plan-decision.md`) · PR diff reviewed by a fresh subagent ✓, codex ✗ (usage limit), agy ✗ (empty); 8 findings and 5 test gaps fixed (`docs/reviews/2026-11-27-p13-pr-decision.md`) · CI: see the PR
**Blockers / questions for Daivik:** approve ADR-015. Someone needs to create the Firebase project for push. Codex is out of usage until 26 Dec on this account, and `agy -p` returns empty answers in plan mode: second opinions need another route until then.

---

## 2026-11-27 · p12 backend core · Parv (Claude Code)
**Branch / PR:** p12-backend-core · PR link in the PR list
**Done:**
- **Database.** SQLModel tables for every entity in `docs/DATA_MODEL.md` (28 tables with `alembic_version`) and one Alembic migration (`backend/migrations/versions/0001_core_schema.py`). Tenant safety is in the schema:
  - `distributor_id` is on every tenant table, with composite foreign keys;
  - same-shop keys tie sale lines, stock counts and moves to their lot;
  - RLS is on for every table, and `anon`/`authenticated` are revoked, which closes Supabase's Data API.

  **Applied to Supabase** (the shared project, session pooler) and checked through the Supabase MCP: head `0001`, 28 tables, all RLS, 0 anon grants.
- **Auth.** Simulated phone + OTP (demo mode, fixed code, "Simulated OTP"), JWT with `sub`/`distributor_id`/`role` for 12 h. Role, disabled status and scope are read from the database on every request (`backend/app/authz.py`). A tenant guard adds the distributor filter to every ORM query in a signed-in request (`backend/app/db.py`). Outside the tenant or scope → 404.
- **Endpoints** (`/v1`, problem+json errors):
  - me; distributor; routes; shops; users with scope;
  - catalogue (shop view without cost; office view with cost; aliases; en/hi/pa local names); batches; lots;
  - consents (grant, revoke, history; status-only view for the distributor); stock counts (applied or flagged);
  - simulated Tally/Busy CSV import (all or nothing; never rewrites a known batch's expiry);
  - sales (read; bills only for the shop's own owner and counter helpers);
  - demo reset; health.

  Stock writes go through `backend/app/writes.py:route_write`: per-route lock, route row lock, outbox `event` rows with `route.event_seq`, and idempotent replays (`Idempotency-Key`).
- **Seed.** `uv run python -m app.seed.load` (also `POST /v1/demo/reset`) loads the Patiala route: 1 distributor, 10 shops (8 prototype + Dhillon, Goyal), 44 real SKUs with indicative MRPs, aliases and hi/pa names, 24 lots dated from the reset day, consents, users for every role (`backend/README.md`), and synthetic sales history. All of it is marked synthetic. **Loaded on Supabase.**
- **Twin on the database.** `backend/twin/store.py` loads the twin (rolling-window rates from sale lines, lat/lng → km, expiry → day offsets) and writes lots back. `twin.py` stays pure and gained an item map and `reserved_qty`. The DB twin gives the same at-risk lots, agent requests and **₹5,018** as the prototype (tested; also checked on Supabase).
- **Contract and clients.** `backend/openapi.json` (25 paths) is generated; `scripts/gen-api-clients.sh` writes `web/src/lib/api/schema.d.ts` (openapi-typescript 7.13.0) and `android/core/model/.../api/ApiModels.kt` (`scripts/gen_kotlin_models.py`, no Java needed). `core:model` now applies the kotlinx-serialization plugin (Kotlin 2.2.10, the version AGP 9.5.3 bundles) with serialization-json 1.9.0.
- **CI.** The backend job runs on a Postgres 17 service container, the same major version as Supabase (migrations + 80 tests). A new `contract` job fails if `openapi.json` or the generated clients are stale.
- **Docs.** `backend/README.md` (setup, local Postgres via Homebrew/Docker/Supabase CLI, seeded users, CSV format), README, DATA_MODEL "As built", ADR-014 (Proposed).
- The NIM model name is now env only (`STOCKBRIDGE_MODEL`, no default in code; p03 follow-up).

**Not done / next step:**
- **Prompt 13 must settle a conflict first.** `playbook/prompts/13_realtime_layer.md` asks for `/ws/route/{id}` and `/ws/shop/{id}`, different event names and a 48 h idempotency TTL. `docs/ARCHITECTURE.md` §5 and DATA_MODEL say one `/v1/ws` with first-message auth, 12 event types and 7 days. The recommendation is to keep the architecture. p12 leaves `event.type` free text, so either works. Snapshots with `as_of_seq` (`/routes/{id}/snapshot`, `/plan/today`, `/shops/{id}/inbox`) are p13's: `event_seq` and `event` already exist. Plug the hub into `app.state.publish`: it is called under the route lock after commit, so it must only enqueue. Socket handlers must open their own short DB sessions. Shop updates don't emit events yet.
- `openapi.draft.yaml` stays as the design for the paths later prompts build; delete it when `openapi.json` covers them.
- The capture evals still use the 18-item in-code catalogue (their published numbers stay valid). Prompt 14 decides when capture reads the 44-item DB catalogue.
- The Android `core:model` build with the serialization plugin is verified only by the CI `android` job (no JDK on this Mac).
- The demo's "today" is pinned to the reset day (`route.twin_today`). Run `POST /v1/demo/reset` (or the seed) on the demo morning so expiry dates match DEMO_SCRIPT.

**Decisions:**
- ADR-014 (Proposed, needs Daivik): async SQLAlchemy; tenant isolation by composite keys plus a query guard; RLS only closes the Data API.
- The demo distributor's selling-rate window is 28 days, not 14. With whole units it reproduces the prototype's rates exactly, and slow movers need it.
- Phone numbers are unique across distributors.

**Gates:** backend ruff ✓ · 80 passed (17 pure + 63 on local Postgres 16; CI on Postgres 17) ✓ · both evals ✓ (same numbers) · web lint/typecheck ✓ with the generated types · contract check ✓ · CI green on PR #38: backend test ✓, contract ✓, web build ✓, android build ✓ (core:model compiles with kotlinx-serialization) · plan reviewed by codex ✓ / agy ✓ (`docs/reviews/2026-11-27-p12-plan-decision.md`) · PR diff reviewed by codex ✓ / agy ✓ / fresh subagent ✓ (`docs/reviews/2026-11-27-p12-pr-decision.md`), fixes applied
**Blockers / questions for Daivik:** approve or amend ADR-014. Seeded phone numbers are `+91 90000 00xxx` placeholders; OTPs are simulated and never sent.

---

## 2026-11-26 · p03 monorepo, CI, backlog · Parv (Claude Code)
**Branch / PR:** p03-monorepo · PR link in the PR list
**Done:**
- Python prototype moved into `backend/` with `git mv` (history kept), as a uv project on Python 3.12: `app/` (`main.py` server, `static/index.html` demo UI, `seed/` catalogue and demo data), `agent/`, `planner/`, `twin/`, `capture/` (parser + checksum), `speech/llm.py`, `evals/`, `tests/`. Only imports changed; layout follows `docs/ARCHITECTURE.md` §11. `requirements.txt` replaced by `backend/pyproject.toml` + `uv.lock`.
- Skeletons: `web/` (create-next-app 16, pnpm, placeholder page with strings in `messages/en|hi|pa.json`), `android/` (Gradle 9.9.2 wrapper committed and checksum-verified, AGP 9.5.3, compileSdk 37, minSdk 29; modules `app-shop`, `app-delivery`, `core/{designsystem,model,network,data,testing}`; app names in en/hi/pa), `video/README.md`, `design/README.md`.
- CI in `.github/workflows/`, each filtered to its folder: backend (ruff, pytest, capture-eval smoke run), web (lint, typecheck, build), android (lint, testDebugUnitTest, assembleDebug).
- `scripts/dev-backend.sh`, `dev-web.sh`, `gen-api-clients.sh` (stub until prompt 12). `scripts/ask-codex.sh` takes `CODEX_MODEL` (noted in TOOLS_SETUP).
- `.gitignore`: local AI tool files (`.agents/`, `.claude/skills/*` except `second-opinion`, `.claude/agents/`, `.claude/settings.local.json`, `.claude/worktrees/`, `.codex/`, `skills-lock.json`, `.DS_Store`). The main checkout shows none of them as untracked.
- README run steps, Repository layout and code map; stale paths fixed in AGENTS §3, TOOLS_SETUP, PRD, DEMO_SCRIPT, DATA_MODEL, ARCHITECTURE §7 and clip_script.
- GitHub: labels `backend`, `android-shop`, `android-delivery`, `web`, `design`, `research`, `field`, `blocked`; milestones A–F (phases in MASTER_WORKFLOW §5); issues #6–#36 for prompts 04–34. 04 (#6) and 05 (#7) were created closed, linking PRs #1, #3 and #4. No issues for 01–03.
**Not done / next step:**
- Android was **not built locally** (no Java or SDK on this Mac). Its sync and build are verified only by the CI `android` job; see the PR checks.
- Gate gaps until their prompts: web `pnpm test` (prompt 27, issue #29) and Android `spotlessCheck` (prompt 18, issue #20).
- Path-filtered checks don't report when their folder is untouched. Before making checks required in branch protection, add an always-run summary job.
- `backend/speech/llm.py` and `.env.example` still name the default NIM model (carried over from the prototype). Prompt 12/14 should move it to env only (AGENTS.md §8).
**Decisions:** none new for DECISIONS.md. Ruff E741 (`l` names) is ignored so the move stays a pure move; prompts 12 and 15 rewrite those modules.
**Gates:** backend ruff ✓ · 15 passed ✓ · both evals ✓ (same numbers as README) · demo UI on :8000 ✓ · web lint/typecheck/build ✓ · all of these also passed on a fresh clone · android: CI only, lint + testDebugUnitTest + assembleDebug ✓ (both APKs built, Gradle 9.9.2) · CI green on all three jobs · plan reviewed by codex ✓ / agy ✓ (`docs/reviews/2026-11-26-p03-plan-decision.md`) · diff reviewed by a fresh subagent ✓
**Blockers / questions for Daivik:** `gh` needed the `workflow` scope to push CI files (`gh auth refresh -s workflow`). Anyone pushing workflow changes needs it too.

---

## 2026-11-26 · p02 architecture and contract · Parv (Claude Code)
**Branch / PR:** p02-architecture · PR link in the PR list
**Done:**
- `docs/ARCHITECTURE.md`: system diagram, components, per-route concurrency, agent cycle states, real-time design (3 channels, 12 event types, per-audience projection table, snapshot + `as_of_seq` reconcile), move lifecycle, outbox + idempotency, privacy table and consent, simulated OTP auth, request/event flow for every PRD journey a–j, code migration map, hosting and indicative cost per shop, 1,000-route scaling, on-stage failure modes.
- `docs/DATA_MODEL.md`: all 23 entities from the prompt plus RoutePlan, Event, IdempotencyRecord and user_scope; twin inputs marked; `core` vs `deferred` tags; ER diagram; seed dates relative to the reset day.
- `backend/openapi.draft.yaml`: OpenAPI 3.1 design draft (REST, errors, cursor pagination, idempotency, WebSocket and speech-stream messages). Redocly lint: 0 errors, 48 style warnings. Design input only; prompt 12 generates `openapi.json` and deletes it.
- `docs/DECISIONS.md`: ADR-001 to 013, including the 26 Nov no-interviews decision (013).
- Plan reviewed by Codex and Gemini; reconciliation in `docs/reviews/2026-11-26-p02-plan-decision.md`.
**Not done / next step:** prompt 03 (monorepo, CI, backlog) builds from these docs. Prompt 12 builds `core` entities first; it must change the current agent's commit step (approval reserves stock; see ADR-012).
**Decisions:** ADR-010 to 013 are new. Approval reserves stock and only confirmed counts move it; one API process with an event outbox and a per-route lock; speech proxied through the API with no audio or transcript stored; drivers get their own `delivery:` channel with no prices.
**Gates:** docs only, no code changed · backend tests ✓ (15 passed) · OpenAPI lint ✓ · mermaid render ✓ · reviewed by codex ✓ / agy ✓
**Blockers / questions for Daivik:**
- Cost per shop is indicative: about ₹80 a month for speech at 40 bills a day. Prompt 14 should confirm Sarvam's price; on-device STT may need to move up if it holds.
- `scripts/ask-codex.sh` still fails with the configured default model; pass `-m` until the script takes a model option.

---

## 2026-11-26 · p05 voice-clip kit · Parv (Claude Code)
**Branch / PR:** p05-voice-clips · PR link in the PR list
**Done:**
- `docs/field/clip_script.md`: 30 counter orders (12 Hindi, 8 Punjabi, 10 Hindi-English), 1 to 4 items each, Devanagari/Gurmukhi plus a romanised reading line. Only catalogue items and aliases. Two corrections (c04, c16). Four clips name no pack size (c01, c15, c19, c23) so the checksum has to resolve them.
- `docs/field/clips_truth.csv`: `clip_id,items,total_amount` for prompt 17. Every total was checked by script against `stockbridge/catalogue.py`.
- `docs/field/recording_protocol.md`: P c01–c10, D c11–c20, A c21–c30; odd ids noisy, even quiet; names like `c01_P_noisy.m4a`; private drive, `SPEECH_CLIPS_DIR` in `.env`.
- `docs/field/notes_template.md` for chance conversations (one conversation, not a study).
- `.env.example`: `SPEECH_CLIPS_DIR=`. `.gitignore`: audio formats blocked outside `video/`.
**Not done / next step:** each of us records 10 clips by 4 Dec and uploads them to the private folder (see the protocol checklist). Someone must create the shared folder and share it with the team.
**Decisions:** none new. Note for prompt 17: the rule parser gets both correction clips wrong (it adds the first quantity too: c04 gives 3 Good Day, c16 gives an extra Maggi line). That is a real finding to report, not a bug in the truth.
**Gates:** docs only, no code changed · truth totals and alias matches checked by script · reviewed by agy ✓ / codex ✗ (model refused on ChatGPT account), see `docs/reviews/2026-11-26-p05-clip-script-decision.md`
**Blockers / questions for Daivik:** none.

---

## 2026-11-26 · p05 drop field interviews · Parv (Claude Code)
**Branch / PR:** p05-no-field-interviews
**Done:** Removed field interviews from the plan (no time to visit shops). Prompt 05 is now a voice-clip kit: the three of us record 30 counter orders for the speech eval. Updated MASTER_WORKFLOW (roles, calendar, index, definition of done), CRITERIA E1/E3 notes, PRD (T2 clips, E1/E3/E5 evidence, §7 renamed to open gaps), DEMO_SCRIPT F10 line, prompts 17, 33 and 34.
**Not done / next step:** run the new prompt 05 to write `docs/field/clip_script.md` and `clips_truth.csv`; record 10 clips each by 4 Dec.
**Decisions:** no field interviews. E1 and E3 rest on desk research (`docs/research/MARKET.md`) and are expected to score lower; speech results are labelled "team-recorded, not real shop counters". Add to `docs/DECISIONS.md` in prompt 02.
**Gates:** docs only, no code changed.
**Blockers / questions for Daivik:** none; Parv is leading week one.

---

## 2026-11-26 · p01 plan master · Parv (Claude Code, Parv's session)
**Branch / PR:** p01-plan-master · PR link in the PR list
**Done:**
- `docs/PRD.md`: personas, MUST/SHOULD/COULD/OUT for the 4 surfaces, journeys a–j (numbers from running the seed), criteria map for every CRITERIA line, non-functional targets, simulated vs real, open questions.
- New **release gate (PRD §0):** one vertical slice must pass 5 rehearsals before any SHOULD work starts. Target 9 Dec.
- `docs/DEMO_SCRIPT.md`: 3-minute demo in 3 acts and 5-minute finale (F1–F10), with devices, lines, screens, criteria and fallbacks.
- Plan reviewed by Codex and Gemini; reconciliation in `docs/reviews/2026-11-26-p01-plan-decision.md`.
**Not done / next step:**
- Daivik: read PRD §0 and §2 (MUST) and say if they are achievable; then prompt 02.
- Daivik: copy the PRD cut order (adds "reorder UI" and "clearance-specific UI") into `playbook/MASTER_WORKFLOW.md` §7.
- Parv (prompt 05): record 20–30 consented counter clips at the 27–28 Nov interviews, so evals v2 (prompt 17) has them before 5 Dec. Use the PRD §7 questions.
- Prompt 31: the demo sale should say "ek surf ek good day" (Surf first), so the one-tap question is about Surf; `SAMPLE_SALES` currently asks about Good Day.
**Decisions:**
- Single STT path in MUST (Sarvam with keyterms); on-device SpeechRecognizer is SHOULD.
- FCM, MapLibre, clearance UI, Tally export and dashboard languages are SHOULD.
- MUST adds a one-screen helper stock check (C4) and a refusal card on the dashboard.
- Pricing: ₹150 per active shop for distributors above ~₹10 Cr turnover is primary; outcome fee and brand co-pay are tested in interviews.
**Gates:** docs only, no code changed · backend tests ✓ · reviewed by codex ✓ / agy ✓
**Blockers / questions for Daivik:**
- `docs/round2_requirements.md` is still missing; booklet questions are PRD §7, items 13–18.
- How many Android phones can we use for the demo? The script needs 3 plus a laptop.
- `scripts/ask-codex.sh`: the default model in `~/.codex/config.toml` is refused on a ChatGPT account. Pass a supported model with `-m` (or change the config) until the script takes a model option.

---

## 2026-11-26 · p04 market research · Parv
**Branch / PR:** p04-market-research
**Done:** `docs/research/MARKET.md`: the raw deep-research report (`docs/research/raw/research_brief.md`) fact-checked source by source. Contents: 10 deck numbers with labels (VERIFIED / VENDOR CLAIM / ESTIMATE), competitor table, rebuilt market size (₹702 Cr India / ~₹15 Cr Punjab, counting each shop once), ROI check at ₹150/shop/month, and a corrections log. Major fixes: VoiceKhata is now free; Punjab counts use the 2.19% population share; the ₹3,645 Cr figure (counts shops several times) moved to the appendix.
**Not done / next step:** a second deep-research report was not run (optional). Replace the vendor-only expiry numbers with real distributor answers from interviews (05).
**Decisions:** price ₹150/active shop/month throughout.
**Gates:** docs only, no code changed.
**Blockers / questions for Daivik:** at ₹150/shop/month the ROI only works for distributors above ~₹10 Cr turnover. Consider outcome-based pricing, or brands as a payer (ONDC says brands spend ₹200–250 per kirana per month). Are interviews (05) happening?

---

## 2026-11-26 · repo move · Claude (lead session)
**Done:** Development moved to this private repo (`DaivikChawla/stockbridge-app`), with full history. Repo links in the playbook point here now.
The public `DaivikChawla/stockbridge` is the frozen Homingo submission; the playbook files were removed from it. A `homingo-v1` tag or release still needs to be created on GitHub by Daivik.
**Next step:** add Parv (ParvIsGood) and Amogh as collaborators here; everyone runs prompt 00; Daivik runs prompt 01.
**Decisions:** GAVS work stays private until submission (prompt 33 decides public vs clean copy).
**Gates:** backend tests ✓ (15 passed).

---

## 2026-11-25 · playbook · Claude (lead session)
**Done:**
- Added the build playbook: `playbook/` (master workflow, criteria, tools setup, budget, prompts 00–34).
- Added the agent rules (`AGENTS.md`, `CLAUDE.md`), the committed MCP config (`.mcp.json`), helper scripts (`scripts/`) and the `second-opinion` skill.

The code is unchanged: the Python agent still runs from the root, as in the README.

**Next step:** everyone runs `playbook/prompts/00_setup.md`. Then Daivik runs `01_plan_master.md`.
**Decisions:** stack fixed as in AGENTS.md section 4 (native Kotlin + Compose, Next.js, FastAPI); online-first with an outbox.
**Gates:** backend tests ✓ (15 passed).
