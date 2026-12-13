I've audited all the live surfaces. No app code was changed. One real P0 came up, and I found its root cause in code. Screenshots are saved, untracked, in `docs/reviews/judge-round3/audit/`.

**What I couldn't cover:**
- **Offer detail (Stock chit):** not reached. My run committed every offer, so none were left pending.
- **Deck:** reviewed from its CSS only. Opening the file in the browser was blocked, and starting a local server wasn't approved.
- **1024 px web:** not checked. I tested 1440 px and 390 px.
- **Light-mode device screens:** partly checked. The phone switched itself from dark to light mid-session. Both apps' theme settings are as I found them.

## P0: unreadable

**1. Shop app, dark mode: Stock, Counter and Bills (screen titles, list rows, section labels)**
- **Problem:** text is drawn in ink `#1E2230` on the dark ground `#1E2230`. "Sri Sai Super Mart", "Bread 400 g", "by Tue 15 Dec", "Lasts about 6 days", the big counts, "Most sold" and the "Bills" title are all practically invisible.
- **Cause:** `Modifier.ledgerPaper()` (`core/designsystem/.../component/Paper.kt:56`) paints the ground but provides no content colour. These screens have no `Surface`/`Scaffold`, so `Text` falls back to `LocalContentColor`, which defaults to black.
- **Fix:** inside `StockbridgeTheme`, add `CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground)` (onboarding already does this, `OnboardingPage.kt:60`). Or wrap the NavHost in `Surface(color = Color.Transparent, contentColor = onBackground)`. Add dark `@Preview`s for Stock, Counter and Bills.

## P1: major polish

**2. Ledger rules cut through text (Android Stock rows, Delivery Stop 1 checklist, Counter "This bill"; web KPI captions and Kalam lines)**
- **Problem:** rows sit straight on the paper, so the 32 dp rules (55% alpha) cross labels like "Check the batch printed…", "Packs left" and "Clearance bill CLR-101". On Stock, the row dividers add a second set of lines.
- **Fix:** put text-bearing rows on an opaque band (`Modifier.background(colors.paper)`, or `PaperChit`), so rules only show in gutters and empty space. Lower `RULE_ALPHA` from 0.55 to about 0.35. Drop the row dividers on Stock where rules already separate the rows.

**3. Shop Stock: product thumbnails**
- **Problem:** the images start at about 10 dp, so the red margin rule (`marginX` = 20 dp) runs through every pack image.
- **Fix:** start images at `LedgerMargin.contentStart` (32 dp), inside the row's content column.

**4. Both apps: status bar**
- **Problem:** the red margin rule and the ledger rules run through the system clock. On Counter, content scrolls under the status bar with no protection.
- **Fix:** draw a paper-coloured `Box(Modifier.windowInsetsTopHeight(WindowInsets.statusBars).background(paper))`, and start the ledger drawing below that inset.

**5. Delivery Stop 1: disabled "Send count"**
- **Problem:** the button is translucent, so a ledger rule shows through it. Its label is about 2:1 contrast, and it doesn't say why it's disabled.
- **Fix:** use an opaque `disabledContainerColor = surfaceContainerHigh` and `disabledContentColor = onSurfaceVariant`, and add a helper line such as "Tick the batch and papers first".

**6. Delivery Today: unit wraps**
- **Problem:** "Horlicks 500 / g", "Bournvita 500 / g", "Dettol soap / 75 g".
- **Fix:** put a non-breaking space (U+00A0) between quantity and unit in the shared formatter (`core/model`). On web, wrap pack sizes in `white-space: nowrap`.

**7. Web, dark mode: every card**
- **Problem:** cards are `#171A25`, darker than the page `#1E2230`, so they look sunken and blend in.
- **Fix:** use the `card` token (`#2A2F42`) for dark card backgrounds instead of `surfaceContainerLowest`.

**8. Web Stock by shop: sticky Shop column**
- **Problem:** the frozen column has no opaque edge, so half-hidden cards show through ("ove", "3 Feb"). The "Shop" header loses 20 px of padding once frozen. The table is 22 columns (5,045 px), mostly empty, with no hint that it scrolls sideways.
- **Fix:** give the sticky `th`/`td` `bg-card` plus `box-shadow: 1px 0 0 var(--outline-variant)` and the same `pl-5`. Show "—" in inkSoft for empty cells. Add a right-edge fade mask, and an "Only items with lots" filter.

**9. Web Overview: map labels**
- **Problem:** labels collide and truncate ("Brindavan Super …", "…ghavendra Stores" hidden under a pin), and they fight the basemap's place names.
- **Fix:** MapLibre `text-allow-overlap: false` with `text-variable-anchor` and `text-radial-offset`. Use a muted basemap style with lower label opacity. Add fit-bounds padding.

**10. Kalam handwriting overused (web Agent log, Route book, What-if)**
- **Problem:** the Agent log uses Kalam for every one of its 31 row headings. Kalam is also used for "in 306 ms", and for "Planned in 0 s.", which is also a copy bug.
- **Fix:** row headings in Anek `titleMedium` with the fate icon. Keep Kalam for one agent line per page, as the type spec says. Show timings as "306 ms" in tabular Anek.

**11. Per-row "Simulated" chips (web What-if rows, Android Recent offers)**
- **Problem:** this breaks ADR-042's "no per-row chips" rule.
- **Fix:** one label per surface or section header. The "Kept from expiry · Simulated" header already covers it.

**12. Android Recent offers: badge clutter**
- **Problem:** each card stacks a Yes chip, a date and a Simulated chip vertically, then full-width centred document buttons.
- **Fix:** one meta line ("Yes to 13 · Sun 13 Dec"). Documents as left-aligned icon and text rows.

**13. Web at 390 px: header**
- **Problem:** the route name is truncated to "Rout…" and there's no logo.
- **Fix:** below the `sm` breakpoint, show the logo mark and a short "Route 4".

**14. Web Route book: KPI block**
- **Problem:** the two KPIs float in the left half with captions on one long line. The "Simulated" chip sits orphaned below, and the right half is empty.
- **Fix:** a 2-column grid aligned with the Lots and detail columns, captions at `max-w-[32ch]`, and the chip inline after the caption.

**15. Android Counter: item tiles**
- **Problem:** thumbnails are jammed top-right against the name. Prices repeat ("Lay's ₹10 / ₹10"). Tile heights vary, and Maggi, Dairy Milk and Lay's have no image.
- **Fix:** a fixed `minHeight` of 112 dp; a 40 dp image in its own row; a 2-line name with ellipsis. Hide the variant line when it equals the price. Use a neutral pack glyph in `rule` colour when an image is missing.

## P2: minor

**16. Shop Stock: row details**
- **Problem:** the "Lasts about…" label starts wherever its variable-width bar ends. "Packs left" is in a different style from "On your shelf".
- **Fix:** give the bar a fixed width (`Modifier.width(120.dp)`), or put the label above the bar. Use the same label style for both headers.

**17. Sticky bottom CTAs: Delivery "Start route" and "Send count"**
- **Problem:** they cover the last card, with no scrim.
- **Fix:** bottom `contentPadding` = button height + 16 dp + the `navigationBars` inset. Add a paper-colour fade behind the button.

**18. Web codes and timestamps**
- **Problem:** codes and times (B2307, INV-101, "4:37 am") use 75% width at 12–14 px, which reads like about 10 px.
- **Fix:** at least 15 px for codes in lists. Timestamps should use normal width, not condensed.

**19. Kraft carton in dark mode (web Route book, Delivery current stop)**
- **Problem:** the kraft stays bright, which glares on the dark page.
- **Fix:** add a dark `kraft`/`kraftScore` value in `design/tokens.json` and regenerate the tokens.

**20. Web Stock by shop, dark mode: "Running out" cells**
- **Problem:** the solid brick `errorContainer` cells are the heaviest thing on the page.
- **Fix:** use the `card` background with the munim icon and a 1 px munim outline. Don't use an accent bar, since those are banned.

**21. Stamps (web Approvals, Android Settings)**
- **Problem:** 9 identical rotated YES stamps fill a column and spill past their rows. Android shows "Yes" in lowercase, but the stamp token requires uppercase.
- **Fix:** smaller rotation (about −6°) at 0.8 scale, or stamp only the latest change and use a tick plus "Yes" text for the rest. Uppercase on Android.

**22. Web sidebar**
- **Problem:** ledger rules run through the nav items and the footer text. "More" items are 13 px against 14 px for the main items.
- **Fix:** an opaque, unruled `paper` sidebar (keep the rules in main only), and 14 px throughout.

**23. Web page widths and gutters**
- **Problem:** Delivery and Settings are capped at about 1024 px, and Delivery's stop rows leave half their width empty. The Agent log starts at x = 336 instead of 288.
- **Fix:** one shared page container. Lay out Delivery stops in two columns (items on the left, related drafts on the right).

**24. Small copy and number bugs**
- **Problem:** "+91" touches the number, and "Sent to +919000000101" has no spacing. "Still expires ₹0" is red even though zero is the good outcome. "Sun 4:37 AM" and "4:38 am" use different formats.
- **Fix:** format as "+91 90000 00101". Use the `ink` colour for zero values. Use one time format everywhere.

**25. Leftovers and the deck**
- **Problem:** Delivery Settings shows "Component catalogue" and "Debug menu" to judges. The web `⌘K` hint is in monospace (the type rules say no monospace) and is wrong on Windows. In the deck:
  - h2 uses `font-stretch: 112%` (not a token width) with negative tracking;
  - `.t-est` `#8F5C08` and `.t-ind` `#6E5A3A` are raw hex outside the tokens;
  - the 60 px rules don't line up with 35 px body line-heights, so they cross text.
- **Fix:** gate the debug entries behind `BuildConfig.DEBUG`. Show "Ctrl K" in Anek on non-Mac. In the deck, use 100% or 125% width and 0 tracking, map the two colours to the `warning`/`inkSoft` tokens, and mask text blocks with the slide's paper colour.

Light-mode web text passed my contrast check on every page I scanned, and so did dark-mode Route book. Apart from #5 (disabled button), the remaining issues are clashes, layout and type craft, not contrast.
