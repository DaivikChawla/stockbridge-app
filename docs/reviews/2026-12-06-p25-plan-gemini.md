# Gemini review: p25-plan (2026-12-06 18:54)

**Question:** IMPORTANT: do not use any tools or read any files; everything you need is in the Context below (the plan, then the new backend endpoint already written). Review this plan for task 25 (Android delivery app: route, map, stops). Find gaps in correctness, contract design, live-update handling, privacy (driver must never see prices), Android lifecycle (MapLibre MapView in Compose), and missing states. Rank P0/P1/P2.

Here is a review of the **p25** plan and the new backend endpoint (`backend/app/api/delivery.py`, `backend/app/schemas_delivery.py`), ranked by severity.

---

### P0 — Must fix before implementation

1. **Snapshot 404 loop on WebSocket connect/resync (Live updates)**
   - **Where:** Plan → *Android → Data → `RouteRepository`*
   - **Issue:** The plan states: *"Snapshot (first connect / resync after reconnect): refresh, and throw on failure so the stream keeps its cursor and retries"*. However, before the agent runs (e.g., on cold seed), `GET /v1/routes/{route_id}/delivery-plan` legitimately returns **404** (`raise not_found("plan")` in `delivery_plan`). If `SnapshotLoader` throws on 404, the stream will treat a normal empty day as a failed snapshot and loop/retry indefinitely.
   - **Change:** Treat HTTP `404` in `SnapshotLoader` as a valid empty state (`plan = null`), and only throw on network/5xx errors.

2. **Same-version `stop.confirmed` / `delivery.updated` gated out or racing with REST (Live updates)**
   - **Where:** Plan → *Android → Data → `RouteRepository`*
   - **Issue:** *"On `route.updated` with a version newer than held, or `delivery.updated` / `stop.confirmed` for a held stop: read the plan again (REST is the truth; the event's version gates it so an older read never replaces a newer plan)."*
     - A `stop.confirmed` or `delivery.updated` event happens **within the same `plan.version`** (changing a stop's `status`), so gating on `version > held.version` would drop same-version updates; conversely, allowing `version == held.version` without serializing fetches lets an older in-flight REST response overwrite a newer one.
     - Also, if `held.plan == null` (the 404 empty state) and `route.updated` arrives for v1, the check must treat `null` as older than any version so the new plan is actually fetched.
   - **Change:** Serialize/conflate plan refetches (e.g., single-flight `Mutex` or `collectLatest` trigger) and gate against `version >= held.version` (with `held == null` always fetching), or carry a monotonic event cursor/timestamp on the state.

3. **`MapView` lifecycle leaks & theme-switch style wipes (Android lifecycle)**
   - **Where:** Plan → *Android → Route (map + list)* & *Location*
   - **Issue:**
     - **Compose Navigation teardown:** `LifecycleEventObserver` on `LocalLifecycleOwner` does not fire `ON_DESTROY` when popping a Compose destination, and `ON_CREATE` has already fired before the composable enters composition. Without explicit `mapView.onCreate(null)` on creation and `mapView.onStop()` / `mapView.onDestroy()` in `DisposableEffect.onDispose` (plus `ComponentCallbacks2.onLowMemory()`), the native GL context leaks and crashes on re-entry.
     - **Style reload wipes layers:** Switching between `liberty` (light) and `dark` (dark theme) via `setStyle(...)` destroys all runtime GeoJSON `Source`s, `Layer`s (depot, route line, numbered pins), and invalidates `LocationComponent`.
   - **Change:** Bind `onCreate`/`onStart`/`onResume`/`onPause`/`onStop`/`onDestroy`/`onLowMemory` explicitly in `DisposableEffect` + `AndroidView(onRelease = ...)`. Add sources, layers, and `LocationComponent` inside `getStyle { ... }` / `OnStyleLoaded`, and re-apply whenever the style or `RouteState` changes. Wire `OnDidFailLoadingMapListener` to trigger the `positron` fallback and re-attach layers.

4. **`DeliveryItem.lot_id` nullability mismatch (Backend contract)**
   - **Where:** `backend/app/api/delivery.py` (`lot_ids` / `batches` comprehension vs `DeliveryItem(...)` construction) and `backend/app/schemas_delivery.py` (`DeliveryItem.lot_id: uuid.UUID`)
   - **Issue:** `delivery.py` guards `if it.get("lot_id")` when building `lot_ids` and looking up `batches`, but unconditionally passes `lot_id=it["lot_id"]` into `DeliveryItem`, where `lot_id: uuid.UUID` is non-nullable. If `lot_id` can ever be absent/null, this raises `KeyError` or `ValidationError` (500).
   - **Change:** Either make `DeliveryItem.lot_id: uuid.UUID | None = None` (matching `batch_code` and `expiry_on`), or remove the misleading `if it.get("lot_id")` guards if `lot_id` is guaranteed by the schema.

---

### P1 — Important for correctness, privacy, and missing states

5. **MapLibre `LatLngBounds` crashes & sheet-overlap padding (Missing states / UI)**
   - **Where:** Plan → *Android → Route (map + list)*
   - **Issue:**
     - `LatLngBounds.Builder` + `newLatLngBounds(...)` throws `InvalidLatLngBoundsException` when there are fewer than 2 distinct points (e.g., 0 stops + 1 depot, or 1 stop at the depot, or `(0.0, 0.0)` placeholder coordinates).
     - In `BottomSheetScaffold`, fitting camera bounds without bottom padding equal to the sheet's peek height hides southern stops behind the sheet; attribution (`© OpenStreetMap contributors`) and the location prompt card also need to sit above the peeked sheet.
   - **Change:** Handle 0/1 valid points with `newLatLngZoom`, filter `(0.0, 0.0)`, and pass bottom padding >= sheet peek height to `newLatLngBounds`.

6. **Missing edge states: all stops done, live-removed stop, empty stops list**
   - **Where:** Plan → *Android → Today*, *Route*, *Stop detail*
   - **Issue:**
     - When all stops are `done` or `failed`, `currentStop` is `null`; Today's **Start** button and Route's expanded current-stop card need an explicit "All stops complete" state.
     - If a live replan removes the stop currently open on **Stop detail**, `stopId` will no longer exist in `RouteState.plan.stops`.
     - If `DeliveryPlanOut.stops` is empty (`[]`), Today/Route should show "No stops on this route yet" rather than an empty summary card with a **Start** button.
   - **Change:** Add explicit UI states for `stops.isEmpty()`, `currentStop == null` (all done/failed), and `stop == null` on Stop detail (message + back action).

7. **Untyped `DeliveryStop.status` and `action` vs `item.kind` contract**
   - **Where:** `backend/app/schemas_delivery.py` (`DeliveryStop`)
   - **Issue:** `DeliveryStop.status: str` is untyped, forcing stringly-typed checks in `RouteOrder` ("skips done/failed") across the generated Kotlin model. Also, `DeliveryStop.action: Literal["pick_up", "drop"]` assumes a stop has only one direction while `DeliveryItem.kind` is per-item.
   - **Change:** Type `DeliveryStop.status` as a `Literal[...]` matching the DB/domain statuses, and verify whether a stop can contain mixed `pick_up`/`drop` items (if so, `DeliveryStop.action` shouldn't force one).

8. **Room cache clearing on sign-out & driver `routeId` discovery (Privacy / Auth)**
   - **Where:** Plan → *Android → Data → `RouteRepository`* & *Sign-in*
   - **Issue:**
     - The plan mentions "account change clears" the Room cache, but does not mention clearing on explicit **Sign out** (important if a non-delivery user signs in next on a shared device).
     - The plan doesn't specify how `:app-delivery` obtains `routeId` after `DeliverySignIn` succeeds (from the session/principal payload or a route-list lookup) or what happens if a `delivery_partner` has no assigned route.
   - **Change:** Clear the route cache on sign-out as well as account switch, and specify the `routeId` source + "No route assigned" fallback.

9. **Backend `Shop` lookup safety & OpenAPI 403 response**
   - **Where:** `backend/app/api/delivery.py` (`shops[st.shop_id]`, `responses=responses(401, 404)`)
   - **Issue:** `shops[st.shop_id]` will `KeyError` (500) if a shop is missing; `responses(401, 404)` omits `403` even though the plan notes shop roles can get `404/403`. Also confirm `delivery.router` is registered in `app/main.py` before regenerating `openapi.json`.
   - **Change:** Guard missing shop or raise `not_found`, and include `403` in `responses(...)` if `get_route` can raise it.

10. **Design / Accessibility / Localization compliance (`AGENTS.md` §§5–6)**
    - **Where:** Plan → *Android → Today / Route / Stop / Theme*
    - **Issue:**
      - MapLibre layer colors (`circleColor`, `lineColor`, `textColor`) must resolve from `MaterialTheme.colorScheme` / `core/designsystem` tokens, not raw hex literals.
      - All strings listed in the plan (`"Route 4 · Friday"`, `"Route v3 is in"`, `"© OpenStreetMap contributors"`, `"No route yet today"`, `"This app is for delivery partners"`, `"Draft for the accountant"`) must be in `values/strings.xml` (and `values-hi/`), never hardcoded.
      - Ensure Today and Stop detail scroll cleanly at **200% font scaling** so the 64 dp **Start** button isn't clipped.
      - Wrap Google Maps / `geo:` `startActivity` in `ActivityNotFoundException` handling.
      - Guard `LocationComponent` activation on both `Style` loaded and a fresh `checkSelfPermission` in `onResume` (in case permission is revoked in Settings).

---

### P2 — Polish & minor gaps

11. **"Route v3 is in" / "Changed" badge lifecycle**
    - **Where:** Plan → *Android → Live* & `DeliveryStop.changed_in_version`
    - **Issue:** `changed_in_version == plan.version` remains true forever for v3 (even on cold start hours later). Only show the `"Route vN is in"` banner when the version advances during the session (or for unseen versions), so it doesn't look like a permanent alert on cold start.

12. **Verify `delivery_plan` empty-list edge case in backend tests**
    - **Where:** Plan → *Backend → `backend/tests/test_delivery_plan.py`*
    - **Issue:** Current test list covers permissions, 404, and newest version, but not an empty `stops` list or `changed_in_version` / `synthetic` flag assertions. Adding a quick assertion for `synthetic` and `changed_in_version` locks down the contract for the Today/Route badges.

---

### Summary
The backend projection cleanly enforces driver privacy (no prices, amounts, or sales rates on `DeliveryPlanOut`, `DeliveryStop`, `DeliveryItem`, or `DeliveryDocument`). The main risks to address before coding are the **404 snapshot throw loop**, **same-version live-update gating**, **MapLibre `MapView` Compose teardown + style-reload layer loss**, and **`DeliveryItem.lot_id` nullability**.
