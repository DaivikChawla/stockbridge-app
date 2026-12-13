# Stockbridge Visual Design, Contrast, Layout & Typography Audit (Combined: Gemini, Codex, Claude)

**Date:** 13 Dec 2026  
**Scope:** Live Web Dashboard (`1440×900`, `~1024 px`, `390×844`; Light & Dark), Android Shop App & Delivery App on Galaxy S24 (`Light` & `Dark`), shared tokens (`design/tokens.json`, `globals.css`, `Paper.kt`), and Pitch Deck (`docs/submission/deck/deck.html`).  
**Individual reports:** [Gemini](2026-12-13-design-audit-gemini.md) · [Codex](2026-12-13-design-audit-codex.md) · [Claude](2026-12-13-design-audit-claude.md) · **Screenshots:** [`docs/reviews/design-audit-2026-12-13/`](design-audit-2026-12-13/)

---

## Consensus Across All Three Reviewers
1. **P0 — Shop App Dark Mode Contrast Failure (`Stock`, `Counter`, `Bills`):** All three observed `#1E2230` black ink on `#1E2230` dark navy ground across headings, SKUs, counts, and bill amounts. Root cause confirmed in `Paper.kt`: `Modifier.ledgerPaper()` paints `background(ground)` without providing `LocalContentColor` (`StockbridgeTheme.colors.ink` / `onBackground`).
2. **Ruled Ledger Lines Cutting Through Text & Figures:** Unboxed labels, KPI captions, Web `/login` & `/overview` banners, `Kalam` cursive lines, `Stock` rows, `Counter` tiles, and Delivery checklists sit on semi-transparent or unbacked surfaces where `0.55` alpha horizontal rules strike through glyphs (compounded by `14 px` / `20 px` line-height vs `32 px` rule pitch).
3. **Shop `Stock` Product Thumbnails Colliding With Red Margin Line:** Thumbnails start inside `marginX` (`20 dp`) instead of clearing `LedgerMargin.contentStart` (`32 dp`), while SKUs without images (`Maggi 70 g`, `Dairy Milk ₹10`) leave uneven blank gaps.
4. **Web Mobile Header (`390 px`) Truncation:** Top bar squeezes route title down to `"Ro..."` / `"Rout..."`.
5. **Web `Stock by shop` (`1440 px` & `390 px`) Sparse Grid & Missing Scroll Affordance:** Giant mostly-empty 22-column matrix with unstyled opaque sticky column bleeding scrolling text underneath.
6. **Web `Overview` Map Pin/Label Collisions + Unstyled Blank States:** Labels overlap across Jayanagar/JP Nagar (or map loads blank grey without structured loading/error chrome).
7. **Orphan Unit Wraps (`500 / g`), Delivery Empty Desktop Width, and Answer Drawer Dead-Space:** `"Bournvita 500 / g"` wraps across lines; desktop `/delivery` crams content left into 420 px inside 1100 px cards; `Answer for owners` drawer lingers open as a blank box once complete.
8. **Pitch Deck (`deck.html`) Ruled Grid Clash & Raw Hexes:** `60 px` rules cross `26 px` (`line-height: 35 px`) text; `h1`/`h2` width stretch and small `17 px` source text strain readability; raw hexes bypass tokens.

---

## Combined Prioritised Fix List by Surface

### 1. Design Tokens & Shared Paper System (`design/tokens.json`, `Paper.kt`, `Theme.kt`, `globals.css`)
- **[P0]** **Provide adaptive `LocalContentColor` inside `StockbridgeTheme` (`Theme.kt` / `Paper.kt`):** Ensure every screen using `Modifier.ledgerPaper()` inherits `colorScheme.onBackground` cleanly (Light `#1E2230`, Dark `#F7F3EA`), adding `@Preview`s in Dark mode for `Stock`, `Counter`, and `Bills`.
- **[P1]** **Mask ruled lines behind opaque content bands & soften rule alpha:** Lower ledger rule alpha (`0.55` → `~0.32–0.38` light, `~0.25–0.30` dark) so lines stay atmospheric; put opaque `paper` / `card` bands behind page titles, summary bars, and list rows so horizontal rules never slice mid-glyph.
- **[P1]** **Fix Android status-bar ledger bleed (`Paper.kt` / screens):** Paint a solid `paper` status-bar backing (`windowInsetsTopHeight(WindowInsets.statusBars)`) and clip/offset `ledgerPaper()` below it so the red margin rule and lines don't run through the system clock (`Counter` scroll overlap too).
- **[P1]** **Fix Web Dark card elevation & dark Kraft glare (`tokens.json` / Web):** Use dark `card` (`#2A2F42`) rather than sunken `#171A25` (`surfaceContainerLowest`) on dark cards, add dark-friendly `kraft`/`kraftScore` values so unfolded tickets and Delivery active stop don't glare blindingly at night, and raise dark muted contrast (`>= 4.5:1`).
- **[P2]** **Refine Typography Scale & `Kalam` Restraint:** Trim Web `h1` `font-stretch` (`125%` → `110%`) to avoid premature wraps; raise condensed code/time spans (`B2307`, `INV-101`, `4:37 am`) to readable width/size (`>=14–15 px` regular width); restrict `Kalam` handwriting strictly to one agent judgement line per page (not every `Agent log` row or `"in 180 ms"`). Replace `⌘K` monospace with Anek (`Ctrl K` on Windows/Linux).

### 2. Web Dashboard (`web/src/...`)
- **[P1]** **Fix Shell Navigation & Mobile Header:** Keep sidebar cleanly expanded on `>=1280 px` uniformly on `/agent` too (add `12 px` right breathing room before `--paper-margin`); make sidebar background opaque/unruled with uniform `14 px` labels; keep Settings icon outline `:focus-visible` only; compact header at `<640 px` (`Logo + "Route 4"`) instead of `"Ro..."`.
- **[P1]** **Opaque Paper Containers on `/login`, `/agent`, `/overview`, `/approvals`, `/lots`:** Stop ledger rules cutting through `/login` form copy (Dark), `/agent` KPI strip & right lot panel (plus sticky `"Simulated"` seam), `/overview` dashed Refused card, `/approvals` summary line, and `/lots` subtitle/footer. Replace flat `#DDD7C8` skeleton blocks on `/agent` with bordered skeleton cards; constrain `/agent` intro `max-w` so `"it, with both owners' yes."` doesn't leave a short widow line.
- **[P1]** **`Overview` Map, KPI Baselines, and `"Stock by shop"` Matrix:** Fix MapLibre `text-allow-overlap: false` + `text-variable-anchor` + `fitBounds` padding (and structured skeleton/empty card if offline); align KPI labels (`min-h-10`) so all 5 numerals share one horizontal baseline; give `/twin` sticky `Shop` column `bg-card` + shadow separator + `pl-5`, replace empty cells with `—`, add `Needs action only` filter + mobile shop cards, and soften dark `Running out` red bricks.
- **[P1]** **`Delivery`, `Documents`, `Approvals`, `What-if` Polish:** Lay out `/delivery` desktop stop cards cleanly (`max-w` or 2-column stop grid) and fix `Related drafts` mobile chip gap (`gap-2`); pin `/documents` action buttons in sticky bar + mobile inline sheet; un-rotate dense `/approvals` `YES` stamps (`tabular-nums` on times); fix `What-if` H1/Indicative wrap, `₹0 Still expires` colour (`ink`, not red), and un-cluttered rows.

### 3. Android Shop App (`android/app-shop`, `feature/stock`, `counter`, `bills`, `requests`)
- **[P0]** Fix Dark-theme text contrast on `Stock`, `Counter`, `Bills` (plus `Placeholder`/helper ink contrast on dark Sign-in & `Bills`/`Stock` headings).
- **[P1]** Fix `Stock` row layout: shift thumbnails past `LedgerMargin.contentStart` (`32 dp`), give missing-art items a clean tokenised placeholder icon, drop redundant row `HorizontalDivider`s over ledger rules, and fix `Lasts about` variable bar alignment + consistent `"On your shelf"` / `"Packs left"` label styles.
- **[P1]** Fix `OfferScreen` (`Requests` detail): add `.verticalScroll` + `navigationBarsPadding()` so the bottom privacy sentence never clips behind the Android gesture bar.
- **[P1]** Fix `Home` top title alignment (`start = LedgerMargin.contentStart`) and `Counter` product tiles (`minHeight = 112.dp`, opaque `card` fill blocking ledger-line bleed, deduplicated price when variant equals price like `Lay's ₹10`, 2-line title clamp, fallback pack icon).
- **[P2]** Clean up `Recent offers` badge stack (`Yes to N · Date` single meta line, left-aligned doc links, single list-level Simulated label per ADR-042) and uppercase `Yes` stamps in Settings (`YES`).

### 4. Android Delivery App (`android/app-delivery`, `feature/route`)
- **[P1]** **Fix `Stop 1` disabled `Send count` contrast & translucent bleed:** Use opaque `surfaceContainerHigh` / `onSurfaceVariant` for disabled CTA, add helper copy `"Check batch match and papers to send"`, wrap list items cleanly on opaque/paper-safe cards, and add bottom inset padding + paper fade behind sticky `"Start route"` / `"Send count"`.
- **[P1]** **Prevent unit line breaks (`500\u00A0g`)** across all stop summaries and cards (`Horlicks 500\u00A0g`, `Bournvita 500\u00A0g`).
- **[P2]** Gate `Component catalogue` / `Debug menu` in Settings strictly to `BuildConfig.DEBUG`, format phone numbers `+91 90000 00003`, unify `"48 units moving"`, and trim redundant `"Later"` chips on queued stops.

### 5. Pitch Deck (`docs/submission/deck/deck.html`)
- **[P2]** Lower slide `.30` rule opacity or mask text/table blocks with paper/white cards so `60 px` rules don't strike `26 px` lines; normalize `h2` `font-stretch` to `100%` (valid token width) with `0` tracking; bump source footnotes (`17 px` → `20 px`); replace raw hex colours in `.tag` classes with CSS variables mapped to design tokens.
