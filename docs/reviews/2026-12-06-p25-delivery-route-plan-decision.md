# p25 plan: review decision

Reviewers: Codex (`docs/reviews/2026-12-06-p25-plan-codex.md`) and Gemini through agy (`…-p25-plan-gemini.md`; the first agy run refused tool use headless, so the second got the plan and the new endpoint on stdin with "use no tools"). Autopilot (ADR-022): this review replaces the human plan approval.

## Both raised: taken
- **An empty day must not stall the stream.** A 404 from the delivery plan is a valid "no route yet" snapshot, not a failure; only network and 5xx errors fail the snapshot (the stream then keeps its cursor and retries). Lost access shows as the stream's NoAccess and clears the held route.
- **Version gating is wrong for same-version status changes and per-day versions.** Taken: no version comparison on events. Any `route.updated`, `delivery.updated`, `stop.confirmed` or `demo.reset` triggers a re-read; re-reads are serialised and each carries a generation number, so a slow early read (start-up) can never overwrite a later one.
- **MapView lifecycle.** One `MapView` per Route screen, created in `AndroidView`, driven by a `LifecycleEventObserver` plus `onDestroy` in `onRelease`; layers and the location component are re-added in every style-loaded callback (theme switch reloads the style); callbacks from a released view are ignored. Location only while Route is shown and permission is granted, checked again on resume.
- **Missing states:** no route assigned, no plan yet, a plan with no stops, all stops finished, an open stop that a re-plan removed, a saved (cached) route when offline.
- **Strings, tokens, intent safety:** every word in resources (English, Hindi), map colours from theme tokens converted at runtime, Navigate falls back from Google Maps to a `geo:` intent and shows a message if neither app exists.

## One reviewer: judged
- **Codex P0, "₹20 pack" in item names leaks prices to the driver.** Not taken as a P0. "Good Day ₹20 pack" is the product's variant name as printed on the pack (the MRP is how kirana stock is told apart); the driver holds the pack and reads the same words. The rule bars sale prices, amounts and selling rates, and none reach the driver. Changing the stored label means editing `agent/service.py`, which Daivik is changing in c3. Recorded for Daivik in the PR.
- **Codex P1, stable stop identity across rebuilds.** Taken: a rebuild makes new stop ids, so the app keys a visit by `(shop_id, action)` for navigation, list animation and markers; the open stop screen survives a re-plan, and shows "This stop was taken off the route" if it went.
- **Codex P1, clearance bills at the wrong stop.** Taken: a paper belongs to a stop when it is for one of the stop's moves and the stop's shop is either its shop or its counterparty (so a clearance bill is at the seller's pick-up and the buyer's drop). Void drafts are left out; exported ones stay (the driver still hands over the paper). Today counts distinct papers.
- **Codex P1, gate the socket on the role.** Taken: the delivery app opens the route stream only for a `delivery_partner` session; another role sees "This app is for delivery partners" and Sign out. First assigned route is used for REST and stream alike; none → "No route assigned".
- **Codex P1, `as_of_seq` on the snapshot.** Not taken: the generation counter plus "every relevant event re-reads" gives the same guarantee for one screen without a contract change.
- **Gemini, "Route vN is in" forever on cold start.** Taken: the changed tag and the banner show only for changes seen while the app was open (diff of the held plan and the new one, same van day).
- **Gemini, typed `status` and `lot_id` guards.** Taken: `status` is a Literal of the stop statuses; `lot_id` is always written by the planner, so the misleading guards go.
- **Gemini, bounds with fewer than two points and the sheet covering pins.** Taken: one point → zoom to it; bounds padded by the sheet's peek height.
- **Codex P2, "Simulated" for demo-panel approvals.** Not in this prompt: the driver projection has no approval source; the Today screen shows "Synthetic route" (the seed is synthetic data), which is what the board draws.
- **Codex P2, demo proof.** Taken for the live check: open the app on an empty day, approve on the backend, watch the route arrive without a refresh, then change a quantity while a stop is open.

## Out of scope (task 26)
Confirm counts, report a problem, failed stops (c3 is changing that code), day end, delivery push.
