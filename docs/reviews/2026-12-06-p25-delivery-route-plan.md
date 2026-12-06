# p25 Delivery app: today's route, map, stops (plan)

Branch `p25-delivery-route` from main e645852. Track A (Android). Autopilot (ADR-022).

## What exists
- `:app-delivery` is a shell (task 18): Today is a placeholder with links; Route and Stop are `PlaceholderScreen`s. The app already opens the route stream (`StreamTarget.Route` → `/v1/ws/route/{id}`, driver projection) through `RealtimeRepository`, with `SnapshotLoader` and `EventApplier` Hilt sets.
- Sign-in UI exists in `feature/onboarding` (`SignInScreen`, `SignInUi`, `SignInPhase`), driven by `Sessions` (core/data).
- Backend: `GET /v1/routes/{id}/plan` returns `RoutePlanOut` (stop ids, seq, shop_id, action, items without batch, status). Drivers cannot read `/shops` (403), so the plan alone has **no shop name, address or coordinates**, and no batch codes or document numbers. The `route.updated` event (driver projection) does carry shop_name/address/lat/lng but only after a change, so a cold start can't draw the map.
- The seed has no route plan: a plan appears when the agent's moves are approved (cycle + simulated answers on the local stack).

## Backend (additive, no migration)
New file `backend/app/api/delivery.py` (keeps clear of `agent/service.py` and the failed-stop code that Daivik is changing in c3):
- `GET /v1/routes/{route_id}/delivery-plan?run_on=` → `DeliveryPlanOut`, operation `get_delivery_plan`, tag `delivery`.
  - Same plan pick as `/plan` (latest version of the next van day with a plan; 404 `plan` when none).
  - Route name, run_on, version, depot lat/lng.
  - Stops in `seq` order: id, seq, shop_id, shop_name, address, lat, lng, action, status, fail_reason, changed_in_version.
  - Items: move_id, item_id, name, qty, kind, lot_id, batch_code, expiry_on (from the lot's batch).
  - Documents to hand over: drafts for this stop's moves whose `shop_id` is this stop's shop: id, type, number. **No amounts or prices** (driver projection rule).
  - Access: the route's delivery partner, or office roles (same `get_route` rule). Shop roles 404/403 as `get_route` does.
- Tests in `backend/tests/test_delivery_plan.py`: driver sees names, coords, batch, documents and no price fields; another route's driver gets 404; shop owner refused; no plan → 404; newest version wins.
- Regenerate `openapi.json`, web types and Android models (generator only).

## Android
New module `feature/route` (Compose, Hilt, MapLibre `org.maplibre.gl:android-sdk` 13.8.0 already in the catalogue).
- **Data**
  - `RouteApi`: `deliveryPlan(routeId)`.
  - `RouteRepository` (`SnapshotLoader` + `EventApplier`): holds `RouteState(load, plan, savedAt)`; start-up from the Room cache (key = server + user + route), then REST. On `route.updated` with a version newer than held, or `delivery.updated` / `stop.confirmed` for a held stop: read the plan again (REST is the truth; the event's version gates it so an older read never replaces a newer plan). Snapshot (first connect / resync after reconnect): refresh, and throw on failure so the stream keeps its cursor and retries (same rule as the inbox).
  - `RouteOrder` (pure): stops sorted by seq; marker labels 1..n; current stop = first not done; counts (stops, pick-ups, drops, units each way, papers).
- **Sign-in** (`DeliverySignIn`): reuses `SignInScreen` with a delivery-partner body line (new optional `body` parameter); the Simulated OTP line already shows. A session whose role is not `delivery_partner` sees "This app is for delivery partners" and Sign out.
- **Today** (design v2 delivery board): "Route 4 · Friday" + driver name; a summary card (stops, pick-ups, drops, units to pick up / drop, papers to hand over); the first stops in order; "Synthetic route" tag when the plan is demo data; subtle connection line; one filled **Start** (64 dp, bottom, thumb reach). States: loading, no route (next van day unknown: "No route yet today"), error with retry, saved-at line when shown from cache.
- **Route (map + list)**: `BottomSheetScaffold`; MapLibre `MapView` in `AndroidView` bound to the lifecycle; OpenFreeMap style (free, no key, `liberty` light, `dark` in dark theme, verified on device; fallback `positron`); depot square, line through stops in order, numbered markers (GeoJSON source + circle and symbol layers, numbers = seq, same as the list); selected marker larger. The sheet lists stops (number tile, shop, pick-up arrow or drop arrow + items, status); tap a row → camera to it and select; tap a marker → select and scroll the list. The current stop row is expanded with **Navigate** (Google Maps intent `google.navigation:q=lat,lng`, falls back to a `geo:` / https URL) and **Open stop**. OSM credit: MapLibre's attribution plus a visible "© OpenStreetMap contributors" line on the map.
- **Location**: a small card on the map "Show where you are on the map", with the reason (only while the route is open, never shared with shops in this build); tapping it asks `ACCESS_FINE_LOCATION`/`COARSE`; refusal keeps everything working. Granted → MapLibre `LocationComponent` (its default engine; no new play-services dependency).
- **Stop detail (read-only)**: shop, address, pick-up or drop, each item with a big count, batch code (`LotCode`) and expiry, documents (type + number, "Draft for the accountant"), Navigate. No prices.
- **Live**: the stream is already opened by the app. The Route and Today screens show `ConnectionStatus` subtly; a changed plan re-orders the list (animateItem) and shows "Route v3 is in" on Today/Route for changed stops (tag "Changed").
- **Theme**: tokens only; light default, dark (carbon sheet) first-class; 48 dp targets, 64 dp main button; TalkBack labels for map markers via the list (the map gets a content description summarising the stops).
- Strings: English `values/`, Hindi where cheap (`values-hi/`), no hard-coded UI text.
- Out of scope (task 26): confirm counts, report a problem / failed stop, replan detail, day end, delivery push. Their placeholders stay.

## Tests
- `RouteOrderTest`: ordering by seq with shuffled input, labels, current stop skips done/failed, counts.
- `RouteRepositoryTest`: cache then REST; newer `route.updated` refetches, older ignored; failed snapshot throws; account change clears.
- `RouteViewModelTest` (Today/Route): states (loading, ready, empty 404, error), selection sync (row ↔ marker).
- Reconnect: `EventStreamTest` case for `StreamTarget.Route` (drop → reconnect with cursor; resync → snapshot loader called), using the existing `FakeStreamServer`.
- Backend pytest as above.

## Gates and live check
- Backend ruff + pytest on a throwaway local Postgres on the T7. Android `spotlessCheck lint testDebugUnitTest assembleDebug`. Web lint/typecheck/test/build (generated types changed).
- Emulator (host GPU): local API with the seed, an agent cycle + simulated answers to make a plan, sign in as Imran (+91 90000 00003, simulated OTP), Today → Route (map + markers + sheet) → Stop; Navigate intent; a second agent tick to see a live change; stream drop/restore. Screens light and dark to `docs/screens/android/delivery/`.
- S24 (HUMAN): sunlight legibility, GPS, 120 Hz map panning.
