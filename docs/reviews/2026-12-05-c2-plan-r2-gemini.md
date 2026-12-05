# Gemini review: c2-plan-r2 (2026-12-05 15:25)

**Question:** Do NOT run any commands or tools; everything you need is in the context below (the plan, then the current seed files and the generator constants). Review the plan for task c2. Find, ranked, max 10 points: (1) correctness risks in changing seed display data while keeping keys and id slugs, (2) anything that would break tests or the demo, (3) honesty risks in the eval re-run, (4) gaps. Be concise.

Ranked review of the **c2** plan (no files edited, no tools run):

### 1. [Critical — Eval correctness & honesty] `eval_capture.py` already has `"boss "` and `" and "`; §4 step 1 is a no-op and §4 step 3 risks benchmark gaming
- **Where:** `eval_capture.py constants` (`PREFIX = ["", "bhaiya ", "boss ", ...]`, `JOIN = [" ", " aur ", " and ", ...]`) vs Plan §4 steps 1 & 3.
- **Problem:** `"veerji "` and `" te "` are already gone from `eval_capture.py`. Step 1 has nothing to swap, and step 3's "commit the generator change first / diff only the swapped filler tokens" will be empty. More importantly, step 3's instruction to *"prefer filler words the rule parser already ignores"* is test-set overfitting—tuning the eval inputs to flatter the rule parser undermines the Technical judging criterion (quality of AI).
- **Change:** Drop §4 step 1 (confirm in git history that c1 already swapped them), remove the "prefer filler words the rule parser already ignores" rule, and run `evals.report` on the existing committed generator as-is.

### 2. [Critical — Eval honesty] Removing `"pending re-run"` / `"28 Nov"` carry-over labels while `SPEECH_CLIPS_DIR` is unset risks misrepresenting stale speech numbers
- **Where:** Plan §4 steps 3–4; AGENTS.md §5 (*"Never invent numbers... must be cited, measured by our evals"*).
- **Problem:** Running `evals.report` with `SPEECH_CLIPS_DIR` unset will not re-measure the speech eval. Stripping all carry-over/pending lines from `README` and `REPORT.md` risks either dropping the speech results or stamping stale 28 Nov speech metrics under the new commit/date. Additionally, step 3 checks only whether the NIM model is completely gone, not *partial* fallbacks (e.g., intermittent 429s/timeouts silently mixing rule-parser outputs into the "LLM column").
- **Change:** Keep explicit carry-over/pending labels on the un-rerun speech section (remove labels only for metrics actually re-measured). Add an explicit fallback-rate check (fail or refuse to publish as a clean LLM re-measurement if fallback count > threshold, and print exact fallback count in `REPORT.md`).

### 3. [High — Correctness / Privacy eval risk] Leaving privacy/poison fixtures on Patiala names while changing seed names can cause silent false-passes
- **Where:** Plan §3 (*"privacy suite sentence"*, *"messaging poison fixtures are not seed data: left"*); AGENTS.md §5 (*"A receiving shop never sees another shop's sales"*).
- **Problem:** If any privacy test runs against the seeded twin (now Sri Sai, Manjunatha, etc.) while asserting that `"Sharma"` or `"Bansal"` does not appear in messages to another shop, it will pass trivially even if cross-shop data leaks. Conversely, if it asserts against old names on seeded rows, CI will fail.
- **Change:** Audit every privacy eval and poison fixture before finalizing c2: confirm they either construct their own isolated shop inputs or derive forbidden-name checks dynamically from the current seed.

### 4. [High — Correctness / Demo & test breakage] Changing GST place of supply (`03` → `29`) without checking GSTIN prefixes, invoice headers, and `docs_gen` tests
- **Where:** Plan §1 (`docs_gen/gst.py`: Punjab `03` → Karnataka `29`), Plan §2 (no `docs_gen` tests listed).
- **Problem:** Indian GSTINs start with the 2-digit state code (`03` Punjab, `29` Karnataka). Updating only place of supply to `29` while distributor/shop synthetic GSTINs still start with `03` produces invalid GST drafts—and if `gst.py` compares supplier state vs place of supply, every intra-state CGST+SGST bill will silently flip to inter-state IGST and break unit tests. Hardcoded `"Gupta Distributors"` / `"Patiala"` text in document templates would also surface in demo PDFs/drafts.
- **Change:** Check and update synthetic GSTIN prefixes (`03` → `29`), distributor header/address strings in `docs_gen/`, and `docs_gen` unit tests alongside `gst.py`.

### 5. [High — Key leakage in live demo] Keeping Patiala surname keys (`sharma`, `gill`, `kaur`, `dhillon`) can leak into the Agent Trace and API payloads
- **Where:** Plan §1 (*"Keep the internal shop keys... Users never see the keys"*); `demo_data.py` (`SHOPS = [Shop("sharma", ...), ...]`); AGENTS.md §1 (dashboard shows *"the agent trace"*).
- **Problem:** `DISTRIBUTOR_ID` / `ROUTE_ID` slugs (`gupta-patiala`, `patiala-4`) are hidden behind UUIDv5 hashes, *but* `demo_data.py` `Shop.id` values (`sharma`, `gill`, `kaur`, `dhillon`) are plain strings. If the planner, LLM tool calls, agent trace logs, or legacy API serialize `shop.id`, judges inspecting the live Agent Trace during the Bengaluru demo will see Punjab surnames next to Bengaluru shop names.
- **Change:** Grep `agent/`, `planner/`, and `app/` for serialized `shop_id`/key strings. Ensure user-facing API/trace outputs resolve display names, and add a test asserting no Patiala surname keys leak into trace or API responses.

### 6. [High — Test breakage] `test_seed_bengaluru.py` bounding box rejects both `DEPOT` and `dhillon` (and risks a Patiala latitude-cosine bug)
- **Where:** Plan §1 (`DEPOT = (12.8985, 77.5700)`, *"12.90 to 12.94 N, 77.57 to 77.61 E"*); Plan §2 (`test_seed_bengaluru.py`); `load.py` (`EXTRA_SHOPS`: `dhillon` at `x=4.6, y=2.6`).
- **Problem:** (a) `DEPOT` latitude `12.8985` is outside `12.90–12.94 N`. (b) `dhillon` at `x = 4.6 km` lands at `77.5700 + 4.6 / (111.32 * cos(12.9°)) = 77.6124 E`, outside `77.57–77.61 E`. (c) If the km-to-degree converter in `load.py` hardcodes Patiala's `cos(30.34°)` (~96 km/deg instead of `cos(DEPOT[0])` ~108.5 km/deg), all Bengaluru longitudes will be stretched east by ~13% (`dhillon` → `77.618 E`).
- **Change:** Verify `load.py` computes longitude degrees using `cos(radians(DEPOT[0]))`, and set the bounding box in `test_seed_bengaluru.py` to include both `DEPOT` and `dhillon` (e.g., `12.895–12.945 N`, `77.565–77.620 E`).

### 7. [Medium — Demo gap] No check for hardcoded Patiala default map viewport in Web/Android, and no tracked Supabase reset handoff
- **Where:** Plan §2, §6 (*"No demo reset and no seed write against Supabase"*); AGENTS.md §4 (MapLibre GL & MapLibre Android).
- **Problem:** (a) If the web or delivery MapLibre view defaults its initial/fallback camera to Patiala `(30.34, 76.39)`, the map will open in Punjab before data loads (or stay there in empty states). (b) Deferring Supabase reset until migration `0005` is applied is fine, but without a tracked item in `HUMAN_NEEDED.md` (and confirming `/v1/demo/reset` cleanly replaces old rows under the kept `DISTRIBUTOR_ID`), the hosted demo will keep showing Patiala data after c2 merges.
- **Change:** Grep `web/` and `android/` for `30.3` / `76.3` / `Patiala` map defaults and recenter to Bengaluru (`~12.918, 77.588`). Add a `HUMAN_NEEDED.md` follow-up to run `/v1/demo/reset` on Supabase after `0005`.

### 8. [Medium — Plan contradiction & CI test risk] Contradictory `shop_type` statement, budget inversion, and unexamined `languages` changes
- **Where:** Plan §1 (bullet 1 *"Shop types... are unchanged"* vs bullet 5 *"Shop types change..."*); `load.py` `SHOP_INFO` (`bansal`/`verma` `["hi", "en"]`, `sethi` `["en", "hi"]`); `demo_data.py` (`sharma` budget `6000`, `verma` `9000`).
- **Problem:** (a) §1 contradicts itself on whether `shop_type` changes. Renaming `sharma` to `"Sri Sai Super Mart"` (`mart`) while keeping its ₹6,000 budget and 0 Horlicks sales—and turning `verma` (₹9,000 budget) into a `kirana`—inverts the relative shop sizes; verify no PRD/demo narrative or test assumes `verma` is the large mart. (b) Changing `languages[0]` on `bansal`/`verma` (`hi` → `en`) and dropping `"hi"` from `sethi` can break CI DB tests or change default owner-messaging locale if `languages[0]` selects the shop's primary language.
- **Change:** Resolve the §1 contradiction and grep for tests/code reading `languages[0]` or `shop_type` before altering them (since the 136 DB tests only run in CI).

### 9. [Medium — Copy drift] Android preview title `"Lakshmi Provision Store"` does not exist in the new seed
- **Where:** Plan §2 (*`"Kaur Provision Store" → "Lakshmi Provision Store"`*) vs Plan §1 table (`kaur` → `Raghavendra Stores`, `gill` → `Sri Lakshmi Stores`).
- **Problem:** `"Lakshmi Provision Store"` conflates `kaur` and `gill`, creating drift between Android previews and the seed/boards.
- **Change:** Use `"Raghavendra Stores"` (for `kaur`) or `"Sri Lakshmi Stores"` (for `gill`).

### 10. [Low — Accuracy & CI hygiene] Hinglish eval labelling, unexecuted `smoke.spec.ts` selector, and `ApiModels.kt` formatting
- **Where:** Plan §1 (`gen-api-clients.sh`), §2 (`e2e/smoke.spec.ts`), §4 (`eval_capture.py constants`), §6 (local gate limits).
- **Problem:** (a) `eval_capture.py` still uses Hindi/Hinglish `NUM_WORDS`, `SUFFIX`, and `NOISE` (`"ek"`, `"dena"`, `"haan ji haan"`), so removing "Punjabi" in `report.py` must still describe the synthetic set accurately as English/Hinglish (not Bengaluru-accented field speech). (b) Because `e2e/smoke.spec.ts` is not run against a seeded backend locally and Android `spotlessCheck` cannot run locally, a mismatched accessible button label or unformatted generated `ApiModels.kt` will only surface in CI.
- **Change:** Keep `report.py` / `REPORT.md` explicitly labelled as synthetic English/Hinglish, double-check the exact rendered accessible label for `e2e/smoke.spec.ts`, and inspect `git diff android/` after `gen-api-clients.sh` for Kotlin formatting compliance before pushing.
