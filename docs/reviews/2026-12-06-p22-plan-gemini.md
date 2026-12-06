# Gemini review: p22-plan (2026-12-06 16:57)

**Question:** Do not use any tools or read files; answer only from the plan text given on stdin. Review this Android shop app approvals inbox + FCM push plan. Rank the top problems P0/P1/P2: security of notification actions from the shade, idempotency and offline outbox, receiving-shop privacy, Firebase init without the gradle plugin, missing states, over-scope for one day. Be concise.

Here is the review of the **p22** plan based on the provided plan text and `AGENTS.md` (no files were read or edited).

---

### P0 — Critical (Correctness, Security, Data Integrity)

1. **Notification shade actions: stale-offer approval & `goAsync()` timeout** *(Push → Actions from the shade)*
   - **Missing version check on `Approve`:** The intent ticket carries `version`, and `OfferActionReceiver` checks `session` and `role == shop_owner`, but neither the receiver nor `POST /v1/requests/{id}/answer` (`AnswerCreate` only adds `reason`) enforces `version`. If `request.updated` changes qty/price (e.g., 7 → 4) before the owner taps **Approve** on an older notification, the owner can blindly approve stale terms—violating `AGENTS.md` §5 (*human approval before any money step*).
   - **`goAsync()` network risk:** Running the online `POST /answer` inside `BroadcastReceiver.goAsync()` before writing to the outbox risks hitting Android's ~10s receiver timeout on slow networks and dropping the tap.
   - **`PendingIntent` collision:** Without a unique `requestCode` per `(request_id, action)` (plus `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`), multiple offers will overwrite each other's tickets.
   - **Change:** Persist `OutboxKind.Answer` (or enqueue `WorkManager`) **first** in `OfferActionReceiver`, cancel the notification immediately to prevent double-taps, and pass/validate `expected_version` on `POST /v1/requests/{id}/answer` (returning `409` on mismatch).

2. **Idempotency & offline outbox race** *(Android → `RequestsRepository` + `OfferActionReceiver`)*
   - **Duplicate keys across UI & shade:** An idempotency key is generated "once per answer". If the user taps **Approve** in the shade and also answers in the app (or double-taps) while offline, two different idempotency keys are queued for the same `request_id`; the second will fail with `409` on sync.
   - **Cache/Snapshot overwrite:** `SnapshotLoader` refetches the inbox on ready/resync. While an `OutboxKind.Answer` is pending offline, the server still returns the request as `pending`, which will overwrite the optimistic stamp unless the repository overlays pending outbox rows onto the fetched list.
   - **Change:** Key/deduplicate `OutboxKind.Answer` by `(baseUrl, userId, shopId, requestId)` so at most one answer is queued per request, and merge pending outbox state on top of `CacheDao` / `SnapshotLoader` emissions.

---

### P1 — High (Privacy, Build/Init, Missing States, Scope)

3. **Receiving-shop privacy gaps outside `OfferUi`** *(Backend + `feature:requests`)*
   - The `OfferUi` param whitelist only protects the Offer card. `GET /v1/requests/{id}/message` (used in push body and TTS Listen) and **Documents** (`credit note / invoice / clearance bill` in `Past offers → DocumentScreen`) render server text/PDFs directly without client filtering.
   - **Change:** Add explicit backend assertions in `backend/tests/test_requests_inbox.py` verifying that `GET /v1/requests/{id}`, `/message`, and `/documents/{id}/pdf` for a receiving shop never contain the giver's name, shop ID, or sales figures.

4. **Firebase init without the Gradle plugin** *(Push → Config)*
   - **Cold-start & null-guard:** If FCM wakes `ShopMessagingService` from a dead process, `FirebaseApp.initializeApp` must run in `Application.onCreate()` (before the service). Conversely, when `BuildConfig` fields are empty (CI / no `google-services.json`), every `FirebaseMessaging.getInstance()` call (e.g., on sign-in) must be guarded by `isPushConfigured` or it will throw `IllegalStateException`.
   - **Gradle config cache & scope:** Using Groovy `JsonSlurper` directly during configuration can break Gradle's configuration cache unless wrapped in `providers.fileContents(...)`. Also, do not touch `android/app-delivery/google-services.json` here since delivery push is prompt 25 (out of scope).

5. **Missing UI & role states** *(`feature:requests`)*
   - **Offer deep-link states:** Opening `stockbridge://shop/{shop}/requests/{id}` when offline (not cached), `404`, or already closed/expired has no defined loading/error/closed state.
   - **Past offers & `DocumentScreen`:** Missing loading, error, empty (no documents yet), and multi-page PDF pagination/bitmap-recycling states (`PdfRenderer` renders one page at a time and can OOM on high-DPI devices like S24).
   - **Role enforcement in-app:** `OfferActionReceiver` checks `role == shop_owner`, but `GET /v1/requests/{id}` allows `counter_helper` (JanAI Café helper). The Offer screen must disable/hide Approve & Decline for non-owners (`AGENTS.md` §5).
   - **Permission denied-permanently:** The `POST_NOTIFICATIONS` card needs a fallback ("Open Settings" / dismiss) after permanent denial.

6. **Over-scope for one day** *(Whole plan)*
   - Packing **3 p18 core refactors** + **backend migration 0007** + **4 new Compose screens + `PdfRenderer`** + **FCM + lock-screen receiver + deep links** + **emulator & S24 E2E** into one PR (`p22`) is 2–3 days of work and risks rushing tests and error states.
   - **Change:**
     1. Land the **three p18 core fixes** in a separate PR first (clean dependency for `p22`).
     2. Drop "Why this?" (prompt 16) completely from `p22`.
     3. Consider deferring `DocumentScreen` (`PdfRenderer`) to a small follow-up if the day gets tight, keeping Inbox + Offer + Push + Past offers solid.

---

### P2 — Medium (Design & Compliance Polish)

7. **Accessibility & `AGENTS.md` §6 checks**
   - Add `@Preview(fontScale = 2.0f)` to the Offer stock chit (big amount + red-hand line + stepper + Approve/Decline buttons are prone to clipping at 200% scaling).
   - Ensure `SimulatedTag` appears on the **Offer** screen too when `simulated == true`, not only on Inbox and `DocumentScreen`.
