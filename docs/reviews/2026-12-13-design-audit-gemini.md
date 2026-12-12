# Design, Layout, Contrast & Typography Audit (Gemini)

**Audited:** 13 Dec 2026 across `https://stockbridge-three.vercel.app` (`1440x900` & `390x844`, Light & Dark), Android Shop & Delivery apps on Galaxy S24 (`Light` & `Dark`), `design/tokens.json`, `web/src/app/globals.css`, `Paper.kt`, and `docs/submission/deck/deck.html`.  
**Screenshots:** [`docs/reviews/design-audit-2026-12-13/`](design-audit-2026-12-13/)

1. **[P0 · Shop App · Contrast / Dark Mode] `Stock`, `Counter`, and `Bills` screens render black `#1E2230` ink on dark navy `#1E2230`/`#2A2F42` ground**
   - **Element:** Headings (`Sri Sai Super Mart`, `Bills`), `Stock` item rows & quantities, `Counter` tile product names & prices, `Bills` totals & line items ([`11-shop-dark-stock-contrast.png`](design-audit-2026-12-13/11-shop-dark-stock-contrast.png)).
   - **What is wrong:** Screens using `Modifier.ledgerPaper()` (which calls `Modifier.background(ground)`) don't wrap content in a `Surface(contentColor = ...)`, leaving `LocalContentColor` at default `Color.Black` in Dark theme while cards/rows sit on dark navy.
   - **Concrete fix:** Wrap `ledgerPaper` roots (or provide `CompositionLocalProvider(LocalContentColor provides StockbridgeTheme.colors.ink)`) and bind explicit `MaterialTheme.colorScheme.onSurface` / `StockbridgeTheme.colors.ink` on all text/icons inside `StockScreen.kt`, `CounterScreen.kt`, and `BillsScreen.kt`.

2. **[P0 · Shop App · Margin-Line Overlap] `Stock` thumbnails collide with the red vertical margin rule and leave textless gaps**
   - **Element:** Product pack thumbnails on the left of `Bread 400 g`, `Good Day ₹20 pack`, `Horlicks 500 g` ([`08-shop-light-stock-margin-overlap.png`](design-audit-2026-12-13/08-shop-light-stock-margin-overlap.png)).
   - **What is wrong:** `marginX = 20.dp`, `contentStart = 32.dp`, yet `StockScreen` thumbnails sit to the left of `32.dp`, literally sliced by the red munim line; items without photos (`Maggi 70 g`, `Dairy Milk ₹10`) leave a dead vertical gap.
   - **Concrete fix:** Honour `LedgerMargin.contentStart` (`32.dp`) for the entire row/thumbnail column (or move thumbnails right of the margin inside `PaperChit` cards) and render a crisp placeholder monogram/icon box for SKUs lacking pack artwork.

3. **[P0 · Web + Shop App · Ledger-Line Bleed] Translucent/unboxed panels let horizontal rules slash straight through dense text and figures**
   - **Element:** Web `/login` dark card ([`01-web-mobile-login-dark-bleed.png`](design-audit-2026-12-13/01-web-mobile-login-dark-bleed.png)), `/agent` KPI strip & right lot panel ([`02-web-routebook-light-lines.png`](design-audit-2026-12-13/02-web-routebook-light-lines.png), [`03-web-routebook-detail-kalam-rail.png`](design-audit-2026-12-13/03-web-routebook-detail-kalam-rail.png)), `/overview` dashed Refused banner ([`06-web-overview-light-banner-map.png`](design-audit-2026-12-13/06-web-overview-light-banner-map.png)), `/lots` subtitle/footer, and Shop `Counter` tiles + `Bills`/`Stock` rows ([`09-shop-light-counter-line-bleed.png`](design-audit-2026-12-13/09-shop-light-counter-line-bleed.png), [`10-shop-light-bills-lines.png`](design-audit-2026-12-13/10-shop-light-bills-lines.png)).
   - **What is wrong:** `rule` alpha (`0.55f`) behind semi-transparent or uncontained blocks crosses mid-glyph across small text (`14px` off-grid with `32px` pitch), `Kalam` cursive, and ₹ figures.
   - **Concrete fix:** Give `/login`, `/agent` right lot detail & KPI strip, `/overview` refusal banner, `/approvals` summary, and Shop `Counter` tiles / `Stock` / `Bills` rows **100% opaque `card` (`--sb-card`) surfaces**, soften unboxed rule alpha (`0.35` light / `0.28` dark), and put a quiet unruled paper band behind top page headers.

4. **[P1 · Shop App · Clipping] `Offer` (`Stock chit`) clips its bottom privacy guarantee behind the Android gesture bar**
   - **Element:** `"Other shops never see your sales, and you never..."` at the bottom of `OfferScreen` (`1080×2340` S24).
   - **What is wrong:** Root column overflows vertically without scrolling or `navigationBarsPadding()`, bisecting the sentence vertically.
   - **Concrete fix:** Add `.verticalScroll(rememberScrollState()).navigationBarsPadding()` and `spacing.xl` bottom padding in `OfferScreen.kt`.

5. **[P1 · Web Shell · Mobile Header Truncation] `390px` header crushes route title to `"Ro..."` with an oversized Settings border**
   - **Element:** Mobile top bar across `/delivery`, `/documents`, `/lots` ([`04-web-mobile-delivery-truncate.png`](design-audit-2026-12-13/04-web-mobile-delivery-truncate.png)).
   - **What is wrong:** Six controls crowd `390px`, squeezing `"Route 4, Jayanagar to JP Nagar"` down to `"Ro..."`, while Settings has a heavy `44×44` persistent outline box and the vertical munim margin line disappears at `<768px`.
   - **Concrete fix:** Hide/shorten secondary header pills on `<640px` (`Demo` → icon/drawer, compact `Live`), give the title `min-w-0 flex-1 truncate` (`"Route 4"`), keep focus ring `:focus-visible` only, and show a subtle `12px` left margin strip below `md`.

6. **[P1 · Web Shell · Navigation Consistency] `/agent` auto-collapses the sidebar to an icon rail while `/overview`–`/delivery` stay expanded at `1440×900`**
   - **Element:** Left navigation rail on `/agent` ([`03-web-routebook-detail-kalam-rail.png`](design-audit-2026-12-13/03-web-routebook-detail-kalam-rail.png)) vs [`05-web-approvals-light-stamps.png`](design-audit-2026-12-13/05-web-approvals-light-stamps.png).
   - **What is wrong:** `/agent` drops all 10 nav labels at `1440px` (colliding active pill with the vertical red margin line), forcing judges to hover blindly on the landing page, whereas every secondary page keeps the full `240px` sidebar open. Also a stray `"Simulated"` chip clips at the sticky scroll top seam.
   - **Concrete fix:** Keep the sidebar expanded at `>=1280px` uniformly across all routes including `/agent`, collapse only below `1280px` with tooltips, add `12px` breathing room before `--paper-margin`, and fix sticky scroll containment on `/agent`.

7. **[P1 · Shop App · Header & Divider Alignment] `Home` title sits left of the margin rule and list dividers collide with ledger lines**
   - **Element:** `"Home"` title at top-left and `"More tools"` rows (`Khata`, `Reorder`, etc.) ([`07-shop-light-home-margin.png`](design-audit-2026-12-13/07-shop-light-home-margin.png)); `Stock` / `Bills` section dividers ([`08-shop-light-stock-margin-overlap.png`](design-audit-2026-12-13/08-shop-light-stock-margin-overlap.png), [`10-shop-light-bills-lines.png`](design-audit-2026-12-13/10-shop-light-bills-lines.png)).
   - **What is wrong:** `"Home"` aligns left of `marginX` while `stockbridge` and cards indent to `contentStart`; custom `HorizontalDivider`s run parallel right next to `ledgerPaper` horizontal rules, creating doubled irregular stripes.
   - **Concrete fix:** Align `"Home"` with `LedgerMargin.contentStart` (`32.dp`), and replace unboxed rows on `Home`, `Stock`, and `Bills` with clean `PaperChit` groups or omit redundant horizontal dividers when on ruled paper.

8. **[P1 · Shop App `Counter` · Uneven Tile Heights & Multi-Line Drift]**
   - **Element:** 3-column `Most sold` product grid (`Clinic Plus shampoo`, `Good Day`, `Lay's`) ([`09-shop-light-counter-line-bleed.png`](design-audit-2026-12-13/09-shop-light-counter-line-bleed.png)).
   - **What is wrong:** 2-line titles (`Clinic Plus shampoo`) shift price/size baselines lower than adjacent tiles (`Parle-G family pack`), `"₹10"` repeats twice on `Lay's`/`Dairy Milk`, and semi-transparent tile fills let ledger lines slice through `"₹10"` and `"400 g"`.
   - **Concrete fix:** Fill Counter tiles with opaque `card` colour + `1.dp` `rule` border, pin product title (`maxLines = 2`, `minHeight`) and bottom-align price with `tabularFigures()`, and avoid repeating pack/price when pack size equals price.

9. **[P1 · Web `/overview` · Map Label Collisions & KPI Baseline Drift]**
   - **Element:** `"The route today"` MapLibre canvas & 5-card KPI row ([`06-web-overview-light-banner-map.png`](design-audit-2026-12-13/06-web-overview-light-banner-map.png)).
   - **What is wrong:** Map shop pills collide across Jayanagar (`Basava General St...`, `Sri Venkateshwara...`, `Raghavendra Stores`, clipped `Sri Sai Super Mart`), and `"Agreed to move, next 7 days"` wraps to 2 lines, knocking `₹4,655` out of horizontal alignment with `₹272` and `48 units`.
   - **Concrete fix:** Show permanent pins/labels only for flagged/moving shops (tooltip on hover for others), pad `fitBounds` (`40px`), and set `min-h-10` on KPI card labels so all 5 headline metrics align on one baseline.

10. **[P1 · Web `/delivery` · Desktop Empty Space & Mobile Chip Gap]**
    - **Element:** `"Stops in order"` desktop cards vs mobile `Related drafts` chips ([`04-web-mobile-delivery-truncate.png`](design-audit-2026-12-13/04-web-mobile-delivery-truncate.png)).
    - **What is wrong:** Desktop renders full-width `1100px` cards with all content cramped into the left `420px`, leaving >60% blank space; on mobile `390px`, wrapped draft pills separate by `~28px` vertically.
    - **Concrete fix:** Use a structured 2-column stop row on desktop (shop/action left, SKUs middle, drafts/status right) and fix flex/grid gap (`gap-2`) + `min-h-7` on mobile draft chips.

11. **[P1 · Web `/approvals`, `/documents`, `/lots` · Dense Stamp Clutter, Dark Contrast & Fold Clipping]**
    - **Element:** `/approvals` rows ([`05-web-approvals-light-stamps.png`](design-audit-2026-12-13/05-web-approvals-light-stamps.png)), `/documents` preview fold, and `/lots` dark metadata (`~3.8:1`).
    - **What is wrong:** Rotated `YES` stamps touch row borders, timestamps lack `tabular-nums`, `/documents` pushes `Open PDF` / `Simulated Tally export` below `900px` fold (and shows no preview on mobile), and dark `--sb-ink-soft` (`#B4B8C6`) + solid lavender `"Claim"` chip clash in dark theme.
    - **Concrete fix:** Keep table `YES` badges unrotated with `52px` row height + `tabular-nums`, pin `/documents` preview actions inside a sticky bar + mobile sheet/accordion, and tune dark-theme `--ink-soft` / Claim chip tint in `tokens.json`.

12. **[P1 · Web & Android Typography · `Anek` 125% Stretch & Orphan Line Wraps]**
    - **Element:** Web `h1` (`Route 4, Jayanagar to JP Nagar book`, `What-if: without and with Stockbridge`), `/agent` intro `"it, with both owners' yes."`, Delivery Stop 4 `"Bournvita 500 / g"` ([`12-delivery-light-wrap.png`](design-audit-2026-12-13/12-delivery-light-wrap.png)), and rough flat loading skeletons on `/agent`.
    - **What is wrong:** `125%` stretched display titles wrap prematurely, `14px` text misses the `30–32px` ruled baseline, ungrouped `"500 g"` leaves an orphan `"g"` line, and flat `#DDD7C8` skeleton blocks clash with ruled paper.
    - **Concrete fix:** Dial web `h1` `font-stretch` to `105%–110%`, constrain `/agent` intro to avoid 2-word orphan wrap, bind non-breaking space (`\u00A0`) in SKU units across Web & Android, and style loading skeletons inside bordered `card` surfaces.

13. **[P2 · Pitch Deck (`docs/submission/deck/deck.html`) · CSS Ruled-Grid & Overflow Discipline]**
    - **Element:** `.slide` CSS (`background-image: repeating-linear-gradient(..., rgba(201,211,227,.55) 59px 60px)`, `p, li, td, th { font-size: 26px; line-height: 1.35 }`, `h1 { font-stretch: 125%; }`).
    - **What is wrong:** Same `0.55` rule opacity bleeds behind `26px` body/table copy (`line-height: 35.1px` drifts out of phase with the `60px` rule grid), while Slide 5 Day Book screenshot (`object-fit: cover; height: 610px`) crops the lower half cleanly/abruptly with rounded border directly on ruled paper.
    - **Concrete fix:** Lower deck rule opacity to `.30` (or snap prose containers to clean `.white` paper panels like `.box`), and trim `h1` stretch to `112%` for calmer spacing.
