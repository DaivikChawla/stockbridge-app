# Component inventory

> **Old look (5 Dec 2026, ADR-021).** Written for "Bahi v1" (p07: ink blue on cream, Noto Sans, pill buttons). **Build to design v2** (`design/v2/README.md`; tokens `design/tokens.json` v2.0.0; logo `design/brand/logo/`). The component list and each one's states and behaviour still hold; the shapes, colours, type and motion values come from the v2 tokens and the paper moments (stamp, strike and rewrite, carton unfold).

**Status:** v1, 27 Nov 2026 (prompt 07). Tokens: `design/tokens.json`. Rendered sheet: `screens/system-sheet-{light,dark}.png`.

How to read this:
- **Android** names are Compose Material 3 1.5.0 APIs. "Opt-in" means it still needs `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` in 1.5.0. Everything else is stable.
- **Web** names are shadcn/ui primitives, styled only with the Tailwind classes generated from the tokens (`bg-primary`, `text-on-surface-variant`, `rounded-card`, `text-title-large`…). No raw hex, no new shadows.
- **Motion** names are the tokens in `tokens.json` `motion`: Android reads them from `MaterialTheme.motionScheme`, web from `web/src/styles/motion.ts`. Spatial may overshoot; effects never do. With reduced motion, spatial becomes a 150 ms fade.
- Every component holds text from string resources (en, hi, pa). Touch targets are at least 48 dp. Status is never colour alone: always an icon and words.

## Navigation and actions

| Component | Purpose | States | Android | Web | Motion |
|---|---|---|---|---|---|
| App bar | Screen title; shop name on Home; Auto/Manual mode tag | default, scrolled (container tone rises to `surfaceContainer`) | `TopAppBar`; `MediumFlexibleTopAppBar` where a subtitle is needed (date, route) | Page header: `h1` in `text-headline-small` + actions; no shadcn primitive needed | Effects default (colour on scroll) |
| Bottom bar | Shop: Home, Bills, Stock, Khata. Delivery: Route, Stops, Done | selected (filled icon, bold label, `secondaryContainer` pill), unselected, badge | `ShortNavigationBar` + `ShortNavigationBarItem` | Dashboard uses a side nav instead: `Sidebar` (shadcn) with `sidebar-*` variables | Selection morph: spatial fast |
| FAB | The one floating action: Shop "New bill" (mic), Delivery "Next stop" | rest, pressed, expanded (menu) | `FloatingActionButton` (56 dp) or `MediumFloatingActionButton` (80 dp) on the counter phone | Not used on the dashboard | Spatial default |
| FAB menu | Shop: New bill, Stock check, Khata entry | closed, open (2 to 6 items), item pressed | `FloatingActionButtonMenu` + `ToggleFloatingActionButton`; set `stateDescription` | Not used | Spatial default; FAB morphs to close button |
| Floating toolbar | Delivery stop screen: map, next stop, call | collapsed on scroll, expanded | `HorizontalFloatingToolbar` with the primary action inside | Not used | Spatial default |
| Button group | Period switch (Today / This week / Month), Give or Take filter | one selected, pressed neighbour squeezes | `ButtonGroup` with `ToggleButton`s and `ButtonGroupDefaults.connected*ButtonShapes()` | `ToggleGroup` (shadcn) with `rounded-full` ends | Spatial fast (width), effects fast (colour) |
| Split button | Reorder: "Send order" + choose WhatsApp or call | default, menu open, disabled (over budget) | `SplitButtonLayout` + `SplitButtonDefaults.LeadingButton` / `TrailingButton` | `Button` + `DropdownMenu` joined, inner corners `rounded-extra-small` | Spatial fast (trailing icon rotates) |
| Buttons | One filled primary per screen; outlined or text for the rest. Approve repeats the verb ("Yes, return") | enabled, pressed (corner morph), loading, done (check + word), disabled | `Button(shapes = ButtonDefaults.shapes())`, `OutlinedButton`, `TextButton`, `FilledTonalButton`; haptic `CONFIRM` on approve | `Button` variants `default`, `outline`, `ghost`, `secondary` (= `secondary-container`) | Spatial fast (morph), effects default (colour) |

## Lists and cards

| Component | Purpose | States | Android | Web | Motion |
|---|---|---|---|---|---|
| Segmented list | Stock list, settings, khata entries | default, pressed, selected, swipe (khata settle) | `SegmentedListItem` + `ListItemDefaults.segmentedShapes(index, count)` | `Table` on desktop; stacked `div`s with `rounded-extra-small` inner corners and `rounded-card` ends on narrow widths | Rows re-order: spatial default |
| Request card | One approval for the owner: item, count, expiry, money, one question, two or three answers | new (slides in), pending, answering (buttons busy), done (collapses), expired, error (send failed, saved in outbox) | `Card` with `StockbridgeShapeTokens.card`, `surfaceContainer`; amount in `headlineSmallEmphasized` + `tabularFigures()` | `Card` (shadcn) `bg-card rounded-card` | Arrive: spatial default; collapse: spatial default; colour: effects default |
| Bill card | A sale: items, total, UPI or cash, checksum result | saved, needs one answer, flagged, voided, Simulated UPI tag | `Card`; total in `titleLargeEmphasized` | `Card` in the bills table detail | Amount settles: effects default, no overshoot |
| Stop card | Delivery: shop, address, pick-ups and drops with counts | upcoming, current (primary container), done (success tag), failed | `Card`; current stop uses `primaryContainer` | Route list in the planner: `Card` | Re-order: spatial slow |
| Lot card | Dashboard: a batch at risk with expiry, holder, value, plan | at risk, planned, refused (info tag + claim drafted), moved | Not on Android | `Card` + `Badge` | Plan update: spatial default (rows), effects default (numbers count) |

## Shop-specific pieces

| Component | Purpose | States | Android | Web | Motion |
|---|---|---|---|---|---|
| One-tap answer chips | The owner answers a question in one tap ("₹10 or ₹20?") | rest (rounded square, `surfaceContainerHigh`), selected (pill, `primary`), pressed, disabled | `Surface(selected, onClick, shape = animatedSelectionShape(selected))` from `core/designsystem`, or `ToggleButton` | `Toggle` styled `rounded-medium` → `rounded-full` on `data-[state=on]` | Shape morph: spatial fast; colour: effects fast |
| Amount display | Rupees received, bill total, credit note | live (counting), settled, does-not-add-up (error container + words) | `Text` in `displaySmallEmphasized.tabularFigures()`; Latin digits in all languages | `span.tabular-figures text-display-small` | Count up: effects default. **Never overshoots** |
| Live transcript | Auto mode: what the phone heard, item chips as they are recognised | listening (mic tag), partial text (on-surface-variant), final, paused, mic off (consent missing) | `Column` in a `surfaceContainerLowest` card; item chips `AssistChip` | Not on the dashboard | Item chips pop in: spatial fast. The listening tag is the only looping motion and stops with the mic |
| Stock row + expiry badge | Item, count on shelf, MRP, expiry | fresh (date only), soon (warning tag "4 days"), urgent (error tag "2 days left"), expired | `SegmentedListItem` with a small `Surface` tag in `warningContainer` / `errorContainer` + icon | `TableRow` + `Badge` variants `warn`, `danger` | None at rest; re-sort: spatial default |
| Approval sheet | Questions that need an answer now: checksum, partial give | open, answering, answered (closes), dismissed (stays in Home) | `ModalBottomSheet` with `shapes.extraLarge` top corners; answers are chips | `Sheet` (side="bottom" on mobile, `Dialog` on desktop) | Rise: spatial default; scrim: effects slow |

## States

| Component | Purpose | Android | Web | Motion |
|---|---|---|---|---|
| Empty | Says what will appear and why ("No approvals waiting. New requests from the van show here.") | Icon + `titleMedium` + `bodyMedium` in a `surfaceContainerLow` block | Same, as a component in `components/states/` | Effects default fade |
| Loading | Shows the screen is working | `LoadingIndicator` (opt-in) for short waits; `LinearWavyProgressIndicator` for known progress (sync, upload) | Skeleton rows (`Skeleton`, `bg-surface-container-high`), no spinners over tables | Indicator morphs on its own; skeleton has no shimmer |
| Error | Never blames; says what we did and what they can do ("No network. Saved on this phone.") | `errorContainer` block with icon and a retry `TextButton` | `Alert` variant `destructive` with `bg-error-container` | Effects default; error text never animates |
| Success | Confirms, then gets out of the way | Button morphs to Done + haptic `CONFIRM`; `Snackbar` for background saves | `sonner` toast styled with `inverse-surface` | Spatial fast morph |

## Dashboard pieces

| Component | Purpose | States | Android | Web | Motion |
|---|---|---|---|---|---|
| Map stop marker | Stop order and state on the route map | upcoming (`primary`), current (larger), done (`success`), failed (`error` + icon) | MapLibre Android `SymbolLayer` with marker drawables tinted from tokens | MapLibre GL marker element, colours from `--sb-*` | Re-order: spatial slow; current stop scale: spatial default |
| KPI tile | One number with its label and source | value, loading (skeleton), changed (counts), synthetic tag when not measured | Delivery summary only: `Card` + `headlineSmallEmphasized` | `Card` `rounded-medium`; value `text-headline-medium tabular-figures` | Number count: effects default |
| Table | Lots, moves, bills | default, sorted, row selected, empty, loading | Not on Android (lists instead) | `Table` (shadcn) in `bg-surface-container-lowest`, header `bg-surface-container`, numbers right-aligned with tabular figures | Row re-order: `dashboardSprings.spatialDefault` |
| Trace timeline | What the agent did, in order, with times | step, refused (info), approved (success), failed (error), live (new step arrives) | Not on Android | List with a status dot **and** a word per step; time in tabular figures | New step: spatial default; no looping |
| Chart | Category value at risk, recovery over time | default, hover, empty | Not on Android | Recharts with `--chart-1..6`, labels in words, "Synthetic" tag where data is not measured | Bars grow: effects default once on load |

## Not built from tokens yet
- The wordmark: outline Fraunces to paths before it ships (BRAND.md §12).
- Map tiles: the base map style is chosen in prompt 25 and must be checked against the marker colours.
