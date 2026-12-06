# p22 plan decision (autopilot: replaces the human plan approval)

Reviews: `2026-12-06-p22-plan-codex.md` (Codex, read the repo) and `2026-12-06-p22-plan-gemini.md` (agy; the first run
tried a tool and was refused in headless mode, the second answered from the plan text only).

## Both agree (taken)
| Point | Change to the plan |
|---|---|
| Notification actions can collide and act on the wrong offer; the answer must be bound to the login that saw it | Each action's `PendingIntent` has its own request code from (request id, action), `FLAG_IMMUTABLE`. The intent carries a ticket: server, user id, a digest of the login token (as `AlertTicket` does), shop id, request id, qty, version. The receiver answers only if the signed-in session still equals the ticket; the outbox row is written **for that session explicitly** (`Outbox.enqueueFor(session, …)`), never "whatever is current". |
| Write the answer down before the network (a broadcast has a deadline) | One answer path for the shade and the app: insert the outbox row first (key, body and tap time fixed), then the outbox's own drain sends it at once. Optimistic UI comes from the row's state. The notification is replaced at once ("Saving your answer"). |
| One answer per request across the app and the shade, and a pending answer must survive a refetch | The repository looks for a pending outbox row for the request before enqueueing (second tap reuses it). Inbox state = server list **overlaid** with this session's outbox answers (pending → "Saved on this phone", rejected → "This offer changed"). |
| Receiver privacy needs more than a screen whitelist | Server: `request.take.*` params pass a key allowlist in `requests_out` and in the event payload; a test injects giver fields and checks REST, the event and `/message`. Phone: the `OfferUi` whitelist and its test stay. PDFs: a clearance bill names both parties (it is a bill between them); a test checks the receiver's PDF has no selling rates. |
| Firebase without the plugin must init in `Application.onCreate` and every Firebase call must be guarded | `PushSetup.init(context)` in `ShopApplication.onCreate`; `PushSetup.configured` guards `FirebaseMessaging` everywhere. The build reads the JSON with `providers.fileContents` (configuration cache safe), picks the client whose package is the app id, and fails the build if a supplied file has no matching client. |
| Missing states | Offer deep link: loading, not found, closed ("This offer changed" / "Already answered" read-only), offline with nothing cached. History: loading, empty, error. Document: loading, error, multi-page (one page bitmap at a time, sized to the screen width, recycled). Notification permission: in-context card, "Open settings" after a permanent no, and dismiss. |
| Helpers can see but must not answer | Push for a helper: tap only, no actions. Offer screen for a non-owner: the answer controls are replaced by "Only the owner answers offers". |

## One reviewer only
| Point | Who | Decision |
|---|---|---|
| Deadline enforced under the lock (a late shade tap before the sweep) | Codex | **Taken.** `answer` refuses a new write past `expires_at` with 409 `request_closed` (a stored same-key replay still returns its stored answer, because `begin_idempotent` runs first). |
| `expected_version` on the answer | both | **Not taken.** The request's version only moves when it closes (answered, cancelled, superseded, expired); the reminder does not bump it. The `pending` check under the lock already refuses every such case, and a cut-down offer is a *new* request id. |
| Events are invalidations, not full rows | Codex | **Taken.** On `request.*` the applier merges the payload's status, qty and version into the held row (never replacing `accepted_qty` / `simulated`), and fetches `GET /requests/{id}` for a created or answered request; an older version is ignored, so a late REST answer can't bring back a withdrawn card. |
| Documents by move, resolved on the server | Codex | **Taken.** `RequestOut.document_ids`: drafts for the request's move (a take) or for the moves of its proposal and lot (a give), and only those where the shop is a party. History opens them by id. |
| Post a generic notification first, enrich with WorkManager | Codex | **Partly.** The push handler fetches the request with a 5 s cap inside `onMessageReceived` (high priority gives ~10 s); on any failure it posts the generic tap-only notification. No WorkManager step: less moving parts for the demo. |
| Cancel stale notifications | Codex | **Taken.** Answered, withdrawn or expired (event or answer) cancels that request's notification; sign-out cancels all. |
| Delete the device token with the old session before sign-out | Codex | **Taken, best effort**: the stored device id is deleted with the old session before the token store is cleared. |
| Shared counter phone: owner verification beyond device unlock | Codex | **Not taken.** The counter helper signs in with their own account (role `helper`), which gets no actions. Device unlock is the check Android provides for actions; the owner's phone is the owner's. Noted for the S24 check. |
| Split the p18 fixes into their own PR; defer the PDF view | Gemini | **Not taken.** The queue row puts them in task 22. They are small; tests for each. The PDF view stays, kept basic. |
| Defer bill push and the stream backoff redesign | Codex | **Partly.** `sale.needs_answer` push is a tap-only notification to the bill (a few lines). The stream fix stays minimal: keep `reachedLive` across a handler exception, reset backoff only after a clean live session, surface `apply_failed` after 3 failures on the same event. |
| Label history "Recent offers" (100-row cap) | Codex | **Taken.** |
| Delivery's google-services file | Gemini | Copied and git-ignored as the parent asked; not wired (prompt 25). |
| 200% font preview, Simulated tag on the offer | Gemini | **Taken.** |
| Atomic compare-and-clear of the token | Codex | **Taken**: `TokenStore.clearIf(token)` under its own lock. |

## Approved plan
`2026-12-06-p22-plan.md` with the changes above. Backend additions now: `GET /requests/{id}`, `status=all`, decline
reason (migration 0007), deadline refusal, receiver param allowlist, `RequestOut.document_ids`.
