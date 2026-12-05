# Gemini review: c1-plan (2026-12-05 14:43)

**Question:** Do NOT run any shell commands; use only file-read tools, or answer from the context below. Review this plan to remove Punjabi (ADR-020). Find gaps: places in code or tests it misses, migration risks (shared DB, CHECK constraints, old clients sending 'pa', JSON columns keyed by locale), eval honesty problems (AGENTS.md section 5: never invent numbers), and anything that would break CI (generated files from scripts/gen-tokens.mjs and scripts/gen-api-clients.sh). Rank by severity.

Here is a review of the c1 plan against the repository and [`playbook/CRITERIA.md`](file:///Users/daivikchawla/stockbridge-app/playbook/CRITERIA.md), ranked by severity.

*(Note: Several backend files and a draft `0005_drop_punjabi_locale.py` are already modified in the working tree; findings below flag gaps in the **plan** and where the plan and current tree still have risks or misses.)*

---

### Critical

#### 1. Plan omits `catalogue_item.local_names` from migration `0005` → 500 on shared Supabase DB
- **Where:** [`backend/app/schemas.py:19`](file:///Users/daivikchawla/stockbridge-app/backend/app/schemas.py#L19), [`backend/app/schemas.py:208`](file:///Users/daivikchawla/stockbridge-app/backend/app/schemas.py#L208), [`backend/app/api/stock.py:49-66`](file:///Users/daivikchawla/stockbridge-app/backend/app/api/stock.py#L49-L66), [`backend/migrations/versions/0005_drop_punjabi_locale.py:29-31`](file:///Users/daivikchawla/stockbridge-app/backend/migrations/versions/0005_drop_punjabi_locale.py#L29-L31)
- **Why it matters:** `LocalNames = dict[LocaleEnum, list[str]]` is used on `CatalogueItemOut` and `CatalogueItemAdmin`. The plan's migration section only updates `app_user.locale`, `consent.locale`, and `shop.languages`. On the existing Supabase DB (already seeded with `"pa"` keys in `catalogue_item.local_names`), `GET /v1/catalogue` and `GET /v1/catalogue/items` will fail Pydantic response validation with HTTP 500 on every item until reset—and permanently for any non-demo tenant.
- **Change:**
  1. Add `catalogue_item.local_names` stripping to the plan. In [`0005_drop_punjabi_locale.py:31`](file:///Users/daivikchawla/stockbridge-app/backend/migrations/versions/0005_drop_punjabi_locale.py#L31) (which already includes this update), prefer `WHERE jsonb_exists(local_names, 'pa')` over `WHERE local_names -> 'pa' IS NOT NULL` so even a `'{"pa": null}'::jsonb` key is stripped.
  2. Reconcile the plan (`{en}`) with [`0005_drop_punjabi_locale.py:29-30`](file:///Users/daivikchawla/stockbridge-app/backend/migrations/versions/0005_drop_punjabi_locale.py#L29-L30) (`ARRAY['en', 'hi']::text[]`) so both agree on the fallback for Punjabi-only shops.
  3. Consider adding `sa.CheckConstraint("languages <@ ARRAY['en', 'hi']::text[]", name="languages_valid")` on `Shop` ([`backend/app/models/tables.py:73-96`](file:///Users/daivikchawla/stockbridge-app/backend/app/models/tables.py#L73-L96)), since `ShopOut.languages: list[LocaleEnum]` ([`backend/app/schemas.py:138`](file:///Users/daivikchawla/stockbridge-app/backend/app/schemas.py#L138)) crashes with 500 if any DB row contains an invalid locale, yet `shop.languages` currently has no CHECK constraint.

#### 2. Shared-DB rollout order & untested data migration in `0005`
- **Where:** [`backend/migrations/versions/0005_drop_punjabi_locale.py:26-40`](file:///Users/daivikchawla/stockbridge-app/backend/migrations/versions/0005_drop_punjabi_locale.py#L26-L40), [`backend/tests/test_migrations.py:13-28`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_migrations.py#L13-L28), [`playbook/HUMAN_NEEDED.md:13-16`](file:///Users/daivikchawla/stockbridge-app/playbook/HUMAN_NEEDED.md#L13-L16)
- **Why it matters:** Because `0005` narrows `Locale` and CHECK constraints simultaneously, deploying new backend code against the shared Supabase DB **before** `alembic upgrade head` runs will 500 on `/v1/me`, `/v1/users`, `/v1/shops`, `/v1/shops/{id}/consents`, and `/v1/catalogue` for any existing `'pa'` rows. Meanwhile, `test_upgrade_check_downgrade_upgrade` only tests `0005` on an **empty** database—the 4 `UPDATE` statements are never exercised by CI.
- **Change:**
  1. Add a DB test in [`backend/tests/test_migrations.py`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_migrations.py) that runs `alembic downgrade 0004`, inserts `'pa'` rows into `app_user`, `consent`, `shop` (both `ARRAY['pa']` and `ARRAY['pa', 'hi']`), and `catalogue_item.local_names`, upgrades to `0005`, asserts every migrated value, and asserts that inserting `'pa'` into `app_user` / `consent` now fails `ck_*_locale_valid`.
  2. Call out the required rollout order in the PR (and `HUMAN_NEEDED.md` if Supabase is live): run `alembic upgrade head` on Supabase before starting the new API build. *(Verified safe: `audit_event.detail` and `agent_cycle.trace` are untyped `dict[str, Any]`/`JsonObject`, so historical `"locale": "pa"` entries will not break reads.)*

---

### High

#### 3. Eval honesty gaps: hardcoded Gurmukhi prose and unflagged stale `capture_llm` in `REPORT.md` (`AGENTS.md` §5, `CRITERIA.md` T2)
- **Where:** [`backend/evals/report.py:60-63`](file:///Users/daivikchawla/stockbridge-app/backend/evals/report.py#L60-L63), [`backend/evals/report.py:187-189`](file:///Users/daivikchawla/stockbridge-app/backend/evals/report.py#L187-L189), [`backend/evals/report.py:196`](file:///Users/daivikchawla/stockbridge-app/backend/evals/report.py#L196), [`backend/capture/capture.py:121-129`](file:///Users/daivikchawla/stockbridge-app/backend/capture/capture.py#L121-L129), [`backend/evals/eval_capture.py:91`](file:///Users/daivikchawla/stockbridge-app/backend/evals/eval_capture.py#L91), [`README.md:97-107`](file:///Users/daivikchawla/stockbridge-app/README.md#L97-L107)
- **Why it matters:**
  1. `report.py:187` hardcodes `"on Devanagari and Gurmukhi lines the rule parser misses names..."`. Running `evals.report --only speech` after replacing the 8 Punjabi lines with English will emit a `REPORT.md` that **falsely describes Gurmukhi lines that no longer exist**.
  2. c1 modifies `capture.SYSTEM_PROMPT` (`capture.py:123`), which is hashed into `eval_capture.py`'s cache key (`eval_capture.py:91`). Yet in `report.py:60-63`, `--only speech` loads the old `capture_llm.json` **without** setting `kept_from_last_run = True` (unlike lines 76–77), and stamps the new commit SHA and timestamp onto `REPORT.md` (`report.py:276-277`). Judges checking T2 would see pre-c1 LLM numbers presented as freshly measured on the current commit.
  3. `report.py:82-86` and `:336-338` drop the `llm` column from `script_text.json`, `REPORT.md`, and `evals.json` (`script_saved_correct_llm`) when `NVIDIA_API_KEY` is absent. [`README.md:99-107`](file:///Users/daivikchawla/stockbridge-app/README.md#L99-L107) currently publishes `23 / 30` for the LLM on the old script—keeping `23 / 30` next to new English-script rule numbers would mix two different test sets.
- **Change:**
  1. Update [`backend/evals/report.py:187-189`](file:///Users/daivikchawla/stockbridge-app/backend/evals/report.py#L187-L189) to match the actual Hindi / English / Hindi-English script (remove "and Gurmukhi"). Also fix the stale `"due on 4 Dec 2026"` date at [`report.py:196`](file:///Users/daivikchawla/stockbridge-app/backend/evals/report.py#L196).
  2. In [`report.py:60-63`](file:///Users/daivikchawla/stockbridge-app/backend/evals/report.py#L60-L63), mark `res["capture_llm"]["kept_from_last_run"] = True` (and note the pre-c1 `SYSTEM_PROMPT` / `eval_capture.py` Punjabi fillers) so `REPORT.md` and `evals.json` honestly disclose that `capture_llm` was not re-measured on this commit. Add the NIM re-run to [`playbook/HUMAN_NEEDED.md`](file:///Users/daivikchawla/stockbridge-app/playbook/HUMAN_NEEDED.md).
  3. Update [`README.md:97-107`](file:///Users/daivikchawla/stockbridge-app/README.md#L97-L107) to remove the old `23 / 30` script-text LLM figure and Gurmukhi explanation, matching the newly generated `REPORT.md`.

#### 4. Silent test-weakening bug in `test_migrations.py` plus missed DB/unit tests that will break CI
- **Where:**
  - **Silent bug:** [`backend/tests/test_migrations.py:80-89`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_migrations.py#L80-L89) (`test_one_live_consent_per_kind`) inserts `locale = 'pa'` expecting `IntegrityError` from `uq_consent_live`. After `0005`, `'pa'` triggers `ck_consent_locale_valid` instead, so the test passes even if the unique consent index is broken.
  - **Same false-422 trap:** [`backend/tests/test_api.py:221-223`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_api.py#L221-L223) tests bad `kind="camera"` with `"locale": "pa"`—change to `"hi"` so it still tests `kind`.
  - **Tests that will fail CI if missed:**
    - [`backend/tests/test_api.py:112, 139, 145, 211, 215, 222, 235`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_api.py#L112)
    - [`backend/tests/test_idempotency.py:112, 117`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_idempotency.py#L112-L117)
    - [`backend/tests/test_realtime.py:290`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_realtime.py#L290) (change `"pa"` to `"en"`, since Bansal's owner is seeded `"hi"`)
    - [`backend/tests/test_seed_twin.py:36`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_seed_twin.py#L36) (asserts `i.local_names.get("pa")`)
    - [`backend/tests/test_messaging.py:58, 79-80, 83-87, 187-189, 197-198, 293, 325, 327`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_messaging.py#L58)
    - [`backend/tests/test_messages_api.py:42, 142-148, 170`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_messages_api.py#L42)
    - [`backend/tests/test_capture_parse.py:42, 56-57`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_capture_parse.py#L42-L57)
- **Change:** Update all locations above, assert the specific constraint name (`uq_consent_live`) in `test_migrations.py:85`, and add a WS test in [`backend/tests/test_counter.py`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_counter.py) verifying `{"type": "auth", ..., "locale": "pa"}` falls back to `"hi"` cleanly.

#### 5. Web CI does not run `pnpm test` yet; `gen-api-clients.sh` and `gen-tokens.mjs` contract misses
- **Where:**
  - [`.github/workflows/web.yml:46-49`](file:///Users/daivikchawla/stockbridge-app/.github/workflows/web.yml#L46-L49): `# pnpm test joins here when prompt 27 adds the web test runner.` Vitest (`messages.test.ts` and the new `localeStore` validator test) is **not running in CI**.
  - [`backend/app/api/stock.py:52`](file:///Users/daivikchawla/stockbridge-app/backend/app/api/stock.py#L52): docstring still reads `local names (en/hi/pa)`, which FastAPI emits directly into `backend/openapi.json`!
  - [`scripts/gen-api-clients.sh:18-20`](file:///Users/daivikchawla/stockbridge-app/scripts/gen-api-clients.sh#L18-L20): if run without `web/node_modules` installed, `schema.d.ts` is silently skipped locally and then fails the CI `contract` job ([`.github/workflows/backend.yml:90-93`](file:///Users/daivikchawla/stockbridge-app/.github/workflows/backend.yml#L90-L93)).
  - [`design/tokens.json:413, 417, 572, 579`](file:///Users/daivikchawla/stockbridge-app/design/tokens.json#L413-L417) and [`scripts/gen-tokens.mjs:215, 224, 365, 508, 560-562`](file:///Users/daivikchawla/stockbridge-app/scripts/gen-tokens.mjs#L508): note the token key is `type.family.gurmukhi` (not `fonts.gurmukhi` as written in the plan). Deleting `gurmukhi` in `tokens.json` without updating line 508 crashes `gen-tokens.mjs` (`fontVar(undefined)`), and all three generated outputs (`web/src/styles/tokens.css`, `android/.../Type.kt`, `android/.../Theme.kt`) must be committed together or both `web.yml:43` and `android.yml:29` fail `--check`.
- **Change:** Uncomment `- run: pnpm test` in [`.github/workflows/web.yml:48`](file:///Users/daivikchawla/stockbridge-app/.github/workflows/web.yml#L48), fix the docstring in [`backend/app/api/stock.py:52`](file:///Users/daivikchawla/stockbridge-app/backend/app/api/stock.py#L52) **before** running `scripts/gen-api-clients.sh`, and run `node scripts/gen-tokens.mjs --check` plus `scripts/gen-api-clients.sh --check` locally with `web/node_modules` present.

---

### Medium

#### 6. Other REST endpoints receiving `"pa"` from old clients (especially unused `HeardIn.locale`)
- **Where:** [`backend/app/schemas.py:152, 162, 175, 184, 225, 236, 331, 429`](file:///Users/daivikchawla/stockbridge-app/backend/app/schemas.py#L331), [`backend/app/api/counter.py:125-131`](file:///Users/daivikchawla/stockbridge-app/backend/app/api/counter.py#L125-L131), [`backend/app/api/messages.py:71, 180, 189, 201`](file:///Users/daivikchawla/stockbridge-app/backend/app/api/messages.py#L71)
- **Why it matters:** The plan calls out WS speech fallback and `?locale=pa` on messages, plus user PATCH. Rejecting `"pa"` with 422 is appropriate for CRUD/messages/consents since Android apps aren't shipped yet, **but** note that `POST /v1/counter/{shop_id}/heard` (`HeardIn.locale` at `schemas.py:331`) never even reads `body.locale` (`counter.py:125-131`), yet will reject `"pa"` with 422 while the sibling `WS /v1/ws/speech/{shop_id}` accepts `"pa"` as `"hi"`.
- **Change:** Either explicitly document that all REST endpoints (including `HeardIn`, `AskIn`, `ConsentGrant`, `ShopCreate`/`Update`, `CatalogueItemCreate`/`Update`) reject `"pa"` with 422—and add tests for `POST /v1/shops/{id}/consents`, `POST /v1/catalogue/items`, and `POST /v1/requests/{id}/ask`—or coerce unknown `HeardIn.locale` to `None` to stay consistent with `WS /v1/ws/speech`.

#### 7. Rewriting `clip_script.md` c05–c07, c15–c17, c25–c26 must preserve the eval test invariants, and `eval_speech.py` has leftover Gurmukhi code
- **Where:** [`docs/field/clip_script.md:22, 26, 131-145, 202-209`](file:///Users/daivikchawla/stockbridge-app/docs/field/clip_script.md#L22-L26), [`backend/evals/eval_speech.py:178-191`](file:///Users/daivikchawla/stockbridge-app/backend/evals/eval_speech.py#L178-L191), [`backend/tests/test_evals.py:70`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_evals.py#L70)
- **Why it matters:**
  1. `clip_script.md` relies on specific test properties in those 8 lines: **c15** tests ambiguous `"surf"` resolved only by the ₹65 checksum (`clip_script.md:26, 137`), **c16** tests a spoken quantity self-correction (`clip_script.md:22, 145`), and **c25** tests the `"chocolate"` alias (`clip_script.md:208`). Rewriting them loosely in English could accidentally specify `"Surf sachet"` or drop the correction.
  2. `eval_speech.py:178-191` still defines `_GURU`, Gurmukhi `_NASAL` marks, and Gurmukhi range checks in `skeleton()`, tested by `test_evals.py:70` (`sk("ਮੈਗੀ")`).
- **Change:** Keep `"surf"` unqualified in c15, keep the `"three ... no, two"` self-correction in c16, and keep `"chocolate"` in c25 when rewriting to English. Remove `_GURU` and Gurmukhi branches from [`eval_speech.py:178-191`](file:///Users/daivikchawla/stockbridge-app/backend/evals/eval_speech.py#L178-L191) and update [`test_evals.py:70`](file:///Users/daivikchawla/stockbridge-app/backend/tests/test_evals.py#L70).

#### 8. Web stale-`localStorage` fallback & path corrections
- **Where:** [`web/src/components/providers.tsx:16, 18, 53`](file:///Users/daivikchawla/stockbridge-app/web/src/components/providers.tsx#L16-L53), [`web/src/lib/store.ts:4-18`](file:///Users/daivikchawla/stockbridge-app/web/src/lib/store.ts#L4-L18), [`web/src/lib/prefs.ts:8`](file:///Users/daivikchawla/stockbridge-app/web/src/lib/prefs.ts#L8), [`web/e2e/smoke.spec.ts:91-99`](file:///Users/daivikchawla/stockbridge-app/web/e2e/smoke.spec.ts#L91-L99)
- **Why it matters:** In `providers.tsx:53`, `messages={MESSAGES[locale]}` will crash `NextIntlClientProvider` if `locale` is ever outside `MESSAGES` (e.g., stale `"pa"` in `localStorage` or cross-tab write).
- **Change:** Add the `validate` callback to `createStore` (`web/src/lib/store.ts:4`) and apply it in `localeStore` (`web/src/lib/prefs.ts:8`)—and also guard `MESSAGES[locale] ?? en` in `web/src/components/providers.tsx:53` (note file path is `src/components/providers.tsx`, not `src/app/providers.tsx`). In Playwright (`web/e2e/smoke.spec.ts`), explicitly assert only 2 language options exist (no `ਪੰਜਾਬੀ`) and that pre-seeding `sb.locale = '"pa"'` boots cleanly with `lang="en"`.

#### 9. Missed Punjabi code & doc references
- **Where:**
  - [`backend/capture/upi.py:28, 32`](file:///Users/daivikchawla/stockbridge-app/backend/capture/upi.py#L28-L32): `_CREDIT` and `_NOT_CREDIT` still contain Gurmukhi words (`ਪ੍ਰਾਪਤ|ਮਿਲੇ`, `ਭੁਗਤਾਨ ਕੀਤਾ`). Remove for ADR-020 consistency (or note explicitly if kept defensively).
  - [`android/core/designsystem/src/main/kotlin/com/teamterra/stockbridge/core/designsystem/preview/KitchenSink.kt:36`](file:///Users/daivikchawla/stockbridge-app/android/core/designsystem/src/main/kotlin/com/teamterra/stockbridge/core/designsystem/preview/KitchenSink.kt#L36): update comment `"in en, hi and pa"` alongside deleting `Punjabi` (lines 72–82) and `KitchenSinkPunjabi` (lines 208–218).
  - [`docs/ARCHITECTURE.md:277-278`](file:///Users/daivikchawla/stockbridge-app/docs/ARCHITECTURE.md#L277-L278): §8.4 still lists `templates.json (en, hi, pa)` and `"Hindi and Punjabi are marked 'needs native review'"`.
  - [`docs/DATA_MODEL.md:83, 98, 130`](file:///Users/daivikchawla/stockbridge-app/docs/DATA_MODEL.md#L83): update `{pa,hi}` on `Shop.languages`, `pa` on `User.locale`, and `"pa": ["ਸਰਫ਼"]` on `CatalogueItem.local_names`.
  - [`docs/PRD.md:67, 78, 87, 97, 256, 296, 362`](file:///Users/daivikchawla/stockbridge-app/docs/PRD.md#L67): remove Punjabi from cut order, MoSCoW tables, C1 criteria row, NFR languages row, and append an ADR-020 row to the Change log (`PRD.md:362`).
  - [`docs/DECISIONS.md:21`](file:///Users/daivikchawla/stockbridge-app/docs/DECISIONS.md#L21): note on ADR-018 that `pa` was removed by ADR-020, in addition to adding `"Done in c1"` on ADR-020.

---

### Summary Verdict
The overall direction is solid and respects ADR-020 and `AGENTS.md` §5, **but do not execute/merge as written** until you close:
1. `catalogue_item.local_names` in migration `0005` + a real data-migration test on pre-`0005` `'pa'` rows (Critical),
2. `report.py` Gurmukhi prose + `kept_from_last_run` disclosure for `--only speech` + matching `README.md` update (High, `AGENTS.md` §5),
3. `test_migrations.py:87` silent weakening + `test_api.py` / `test_idempotency.py` / `test_realtime.py` / `test_seed_twin.py` / `test_messaging.py` / `test_messages_api.py` / `test_capture_parse.py` updates (High), and
4. `stock.py:52` docstring before client regen + uncommenting `pnpm test` in `.github/workflows/web.yml` (High).
