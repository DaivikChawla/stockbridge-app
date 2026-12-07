# Gemini review: p24c-plan (2026-12-07 21:25)

**Question:** Do not run any commands or read files; review only the plan text given on stdin. Task 24c plan for an Android Compose (material3 1.5, Navigation 2.10) shop app. Focus: consent, money and minimal-data risks in the demo-line switch; soundness of SharedTransitionLayout via CompositionLocals, NavHost transitions from motionScheme, predictive back; anything that would break a live demo. Rank P0/P1/P2, short.

### P0 — Must fix before implementation

1. **Cash demo line (`paid_paise = null`) sent as `simulated_upi` (`§1 Backend` / `§1 Android`)**
   - **Issue:** `DemoLineOut.paid_paise` is `int | None` ("null for the cash line"), yet `simulateSale(line, amountPaise)` unconditionally sends `payment_source = simulated_upi, upi_app = simulated` and the UI pre-fills the amount from `paid_paise`. If the cash line is selected during a live demo, the amount field will be empty/null (risking a 422/disabled button) or a cash sale will be mislabelled as `simulated_upi` (violating money/simulation accuracy).
   - **Change:** Either carry `payment_source` on `DemoLineOut` (or omit the cash line from `simulated_upi` sends and disable/switch the send action to cash when `paid_paise == null`), and define the fallback when `paid_paise == null` (e.g., require/default a valid paise amount or use cash payment source).

2. **`LocalNavAnimatedVisibilityScope` must be provided per destination, not at `NavHost` (`§2.1` / `§2.2`)**
   - **Issue:** `LocalSharedTransitionScope` can be provided once around `NavHost`, but `AnimatedVisibilityScope` only exists inside each `composable<T> { ... }` lambda (`this: AnimatedContentScope`). If any source or destination route in `app-shop` forgets `CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this)`, `Modifier.sharedElement(key)` silently becomes a no-op and the transition breaks.
   - **Change:** Explicitly specify wrapping every participating `composable<T>` in `app-shop` with `LocalNavAnimatedVisibilityScope provides this`, and add a unit/UI test or lint-able helper so new routes cannot omit it.

---

### P1 — High risk for correctness, UX, or live demo

3. **`Modifier.sharedElement` vs `sharedBounds` for text/cards of different sizes (`§2.1` / `§2.3`)**
   - **Issue:** Bill row → detail (amount), request card → offer detail (pack name/photo), and stock row → item detail (item name) typically change typography size, maxLines, or layout bounds. Using `Modifier.sharedElement` scales a bitmap snapshot and causes blurry/clipped text; `Modifier.sharedElement` also requires `rememberSharedContentState(key)` (not a raw `key`) and unique keys across types (e.g., `"bill_amount_$id"` rather than raw `$id`).
   - **Change:** Use `sharedBounds` (with `resizeMode = ScaleToBounds` or `RemeasureToBounds`) for text/container pairs that change size, namespace all keys by type+id, and ensure `Modifier.sharedElement`/`sharedBounds` uses `rememberSharedContentState(key)`.

4. **`SharedTransitionLayout` + `LazyColumn.animateItem()` + Predictive Back interaction (`§2.2` / `§2.5`)**
   - **Issue:** Combining `Modifier.animateItem()` on bills/stock/khata/history lists with `sharedElement` and Navigation 2.10 seekable predictive back can cause z-order clipping or competing transforms during a half-swiped back gesture. Also, `MaterialTheme.motionScheme` exposes `SpatialSpec`/`EffectsSpec` (`FiniteAnimationSpec`), not `EnterTransition`/`ExitTransition` directly.
   - **Change:** Map `motionScheme.defaultSpatialSpec()` to `slideInHorizontally`/`slideOutHorizontally` and `motionScheme.defaultEffectsSpec()` to `fadeIn`/`fadeOut` explicitly; test predictive back mid-gesture on the 3 shared-element pairs (especially when a list item is scrolled/animated) and verify overlay z-index.

5. **Stale `demoLines` when `demoMode` is toggled off (`§1 Android`)**
   - **Issue:** `CounterRepository.demoLines` is fetched when `settings.demoMode` turns on and "Cleared on sign-out with the rest", but is not cleared when `settings.demoMode` turns off while signed in. Leaving demo data in memory violates minimal-data hygiene and could briefly flash stale demo lines if toggled back on.
   - **Change:** Reset `demoLines` to `Idle` (clearing the list) whenever `settings.demoMode` becomes `false`, in addition to sign-out.

6. **Demo-line consent assumption needs verification (`§1` intro & `Risks`)**
   - **Issue:** The plan notes `24b` made typed words require mic consent ("the panel works only while both consents are on"), then says `simulateSale` sends `demo_line = id, text = null, typed = false` and "No consent or money rule changes". If `demo_line` still checks mic consent on the backend, a live demo with mic consent off will fail; if it bypasses mic consent, that should be stated and gated strictly to `demo_mode` on the server.
   - **Change:** Verify and document the server's exact consent gate for `ManualSaleIn(demo_line=...)` (and ensure `404` when server `demo_mode` is off surfaces a clear message rather than a generic network retry).

7. **`StartupProfileGenerator` dependency on pre-existing emulator auth state (`§3`)**
   - **Issue:** Extending `StartupProfileGenerator` with `open bills, open stock, back` assuming "no sign-in beyond what the emulator already has" will fail on a clean emulator or CI runner if the app lands on an auth/onboarding gate.
   - **Change:** Either seed/mock the authenticated session inside the benchmark test setup (or navigate only the unauthenticated start path if auth isn't automated) and verify `release`/benchmark signing works locally before relying on `gfxinfo`.

---

### P2 — Polish & minor gaps

8. **Haptic + `StrikeRewrite` edge cases (`§2.1` / `§2.4` / `§2.8`)**
   - **Issue:** Confirm that `StrikeRewrite` handles `old == new` (no spurious strike/sweep) and that `RubberStamp` title-casing doesn't break existing string assertions or `values-hi` translations.
   - **Change:** Add a guard in `StrikeRewrite` for `old == new` and check `RubberStamp` tests/Hindi strings.

9. **Scope creep guard (`§4` / `§5`)**
   - **Issue:** Sending screenshots to Gemini/Codex for a "top 10" pass plus `#75 leftovers` in the same PR risks delaying the demo-critical §1 fix and baseline profile.
   - **Change:** Land §1 + §2 + §3 first; cap §4 to strictly non-invasive token/spacing fixes or defer to a follow-up branch.
