# p13 plan: review decision

Plan: `docs/reviews/2026-11-27-p13-plan.md`. Plan approval was waived by Parv for this prompt; this file records how the review changed the plan before building.

**Reviewers.** Codex answered (`2026-11-27-p13-plan-codex.md`). Gemini (`agy`) returned an empty answer three times: in plan mode it tries to write a plan artifact to its own folder, which is blocked, and prints nothing (a one-line probe showed that message). Noted here; the review continued with Codex alone. The PR diff review will try Gemini again.

## Codex points

| # | Point | Decision |
|---|---|---|
| 1 | First sync is not gap-free without snapshots carrying `as_of_seq` | **Partly accepted.** The `ready`/`resync` message carries `head_seq`, read *before* the replay query and after subscribing, so every event above it arrives live. A client fetches REST state after `ready`, so the state it gets is at least `head_seq`; buffered events are applied with the version check (stock events are invalidations: refetch the named lots). That is the same guarantee as `as_of_seq` for today's entities. The rule for later prompts is written in ARCHITECTURE §5.4: any new snapshot endpoint (plan, inbox) returns `as_of_seq` read in its transaction. Building those snapshots now is out of scope (their entities don't exist yet). |
| 2 | Scope re-check only every 15 s leaves a privacy window | **Accepted.** Access changes evict streams at once: `PATCH /v1/users/{id}` (role, scope, disabled) and a shop's route change end the affected streams through `broker.evict`, and the client re-authorises from the DB. The 15 s heartbeat re-check stays as the backstop (token expiry, changes made outside the API). |
| 3 | A generic idempotent commit could allocate event seqs outside the route lock | **Accepted as a rule.** `commit_idempotent` takes no events. Every eventful write goes through `route_write` (route lock + route row lock). |
| 4 | A price deny-list for drivers is unsafe | **Accepted.** Drivers get allow-listed fields only (`pick` with fixed specs per event type); a scalar slot holding an object is dropped. Tests check the exact key set recursively. |
| 5 | FCM recipients must be resolved from live users and scope | **Accepted** (was the plan, now explicit): recipients are read at dispatch time from enabled `app_user` + `user_scope` rows, café helpers excluded, each recipient passes the same projection; tokens are never logged. |
| 6 | `demo.reset` doesn't reach shop channels | **Accepted.** Reset events list every shop channel on the route. |
| 7 | Idempotent replays must store the real status; in-progress state | **Accepted** for status: `route_write` and `commit_idempotent` store the status the response actually had (consent grant returns 200 for an existing grant). **Rejected** for a durable `in_progress` row: route writes serialise on the route lock and re-check after taking it; for non-route writes Postgres makes the second insert of the same key wait for the first transaction, then fail, and the loser rolls back and returns the stored response. Keys stay optional on the wire (the web dashboard doesn't need them); the Android outbox always sends one (ARCHITECTURE §7). |
| 8 | Endpoint shape must be one choice, recorded | **Accepted.** ADR-015 picks `/v1/ws/route/{id}` and `/v1/ws/shop/{id}` (the prompt's paths under `/v1`), keeps first-message auth, and ARCHITECTURE §5 is rewritten to match. A test pins the paths. |
| 9 | Cursor edge cases | **Accepted.** Resync when `last_seq > head` (reset or another database), when `last_seq` is below the route's oldest retained seq, or when the gap holds more than 500 events for the stream. Tested. |

## Changes made while building
- Migration 0002 is **additive only**: it keeps `app_user.fcm_token` (unused) instead of dropping it, so code on `main` keeps working against the shared Supabase database until this PR merges.
- The non-route idempotent commit re-reads the stored response with ids captured up front: after a rollback the ORM user is expired and can't be read in async code (found by the concurrent-duplicate test).
