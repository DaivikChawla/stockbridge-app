# p19 plan decision (autopilot plan approval)

**Reviewers:**
- Codex (`docs/reviews/2026-12-05-p19-plan-codex.md`).
- A fresh general-purpose reviewer subagent, used instead of agy: agy headless has no tool permission on this machine (parent's note). Its report is summarised below.

## Both raised (acted on)
- **`/setup` was too loose.** Change: a café helper may set the budget **only while the shop is not yet onboarded** (single use). The owner can always set it. It needs a live `data_use` consent (409 `consent_required`). The row is locked (`with_for_update`), because reorders spend from the same row. `assisted_by_user_id` is recorded on the helper's completing call. Tests cover:
  - a fresh shop;
  - 409 before consent;
  - a second helper write after onboarding (403);
  - a plain helper (403), office roles (403), and an unassigned shop (404).
- **The entry gate can't spot a café helper from `StoredSession`.** Change: fetch `/v1/me` after sign-in and at start-up (it gives `helper_org` and the shop names). States added: loading, session expired, no assigned shop, wrong role (driver or office in the shop app), and several shops.
- **Gate on live server consent, not on a local "pages seen" flag.** Change:
  - capture gating is the server's live consent plus the Android permission, and unknown means off;
  - the local flag only stops re-asking for a kind the owner already declined;
  - refresh on start, on `consent.changed` stream events (a new `EventApplier`) and after hand-off;
  - Turn off stops capture locally at once;
  - everything is cleared on sign-out.
- **Payment alerts have no listener before p20.** Change: declare a stub `PaymentAlertListener` (bound with `BIND_NOTIFICATION_LISTENER_SERVICE`, ignores every notification), so Stockbridge appears on the settings page. Prompt 20 fills it in.
- **Shared database risk for the live check.** Change: the end-to-end live check runs the local backend against a **throwaway local Postgres** with the demo seed (Homebrew Postgres 16, data dir on the T7), not the shared Supabase. Nothing is written to Supabase. Running one local backend read-only against Supabase is not needed.
- **Missing states:**
  - `owner_missing` (422) on an assisted grant;
  - import retry keeps one Idempotency-Key, kept in `SavedStateHandle` with the step, so a timeout or process death doesn't top up twice;
  - the sample bill's batch codes are unique to it (prefix `JC`), so they can't clash with seeded batches;
  - no Hindi TTS voice: Listen is hidden and the page says so.
- **README Simulated list:** add "bill-photo reading".

## One reviewer only
- **Codex: owner confirmation of assisted consent.**
  - Taken in part. Assisted grants are limited to **café helpers** (backend: a plain counter helper gets 403).
  - After hand-off, the owner's first sign-in opens a **"Check what was agreed"** page. It lists each recorded consent with who recorded it and when, offers Turn off for each, and has one "That's right" button. The owner's own session is the confirmation.
  - A server-verified owner OTP for each grant is not taken: it is new auth design beyond 19, and the backend already models assisted grants (journey h).
- **Codex: data use needs a real refusal path.** Taken. The data page has "Not now". It explains that without it the agent can't plan moves or reorders for the shop, and that bills still work. It is re-offered in Settings. The twin already excludes shops without `data_use`.
- **Reviewer: settings duplication.** Taken. `core:ui` `SettingsScreen` gets slots. The shop app passes its sections from `feature:onboarding`.
- **Reviewer: drop `configChanges`.** Taken.
  - The locale is applied after the shared-element transition into the next step.
  - The onboarding step is saved first.
  - The activity then recreates (AppCompat), which also handles Android 10 to 12.
- **Codex: Robolectric proof.** Taken. Robolectric 4.18.1 (Maven Central, supports API 37) with `isIncludeAndroidResources`, `@Config(sdk = [35])` and a fake permission launcher. It runs inside `testDebugUnitTest`. The OS permission and settings flows are checked on the emulator.
- **Reviewer: v2 has no onboarding board.** Taken. The PR says the screens follow the system sheet and the counter board's paper language, and compares them with those boards. It does not claim a pixel match.

## Rejected
- Keeping sales only on the phone when data use is refused: that is a storage design change beyond 19 (online-first, AGENTS §4). The refusal is explained in the UI instead.
