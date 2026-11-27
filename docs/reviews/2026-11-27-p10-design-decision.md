# Decision: prompt 10 design critique

Inputs: a fresh reviewer on 9 PNGs (Impeccable-style critique, 12 points, in-session) and Codex on the sources and PNGs (`2026-11-27-p10-design-codex.md`, 8 points). The impeccable design hook also flagged one side bar in `dashboard.css`.

## Fixed
| From | Problem | Fix |
|---|---|---|
| Hook | Selected shop in the twin had a 3 px bar down one side (banned accent bar) | Full secondary-container tint on the cell |
| Both | 390 px views overflowed sideways; moves table clipped its State column at 1440 | Mobile grids use `minmax(0, 1fr)`, panel headers wrap; Move column narrower |
| Codex | Done state said "6 of 7 committed" while the trace says 5 | "5 committed · 1 waiting · 1 dropped" |
| Codex | The live twin at 10:47 still showed stock picked up at 9:31 and 9:52 | Sharma Horlicks 0 ("9 picked up 9:31"), Good Day 7, Verma Dettol 5; the drawer and map follow |
| Codex | What-if numbers didn't state their baseline | The sentence now gives today's ₹5,018 / ₹968 before the scenario's change |
| Codex | WhatsApp quick replies were 36 px | 48 px |
| Reviewer | Two banners above the plan on the hero | The status line moved into the plan panel; the refusal card stays (PRD MUST) |
| Reviewer | Teal did too many jobs (refused, synthetic, waiting, changed) | Synthetic is now an outline tag; teal info is for refused and Simulated only (BRAND §5) |
| Reviewer | Map labels unreadable at 390 px | The glance view drops the map; KPIs, refusal and Needs you stay |
| Reviewer | Dashed empty twin cells were noise; drawer table clipped | Unstocked cells are blank; drawer cells tighter |
| Reviewer | "Draft" chip on every document row | Plain icon + word; only exceptions (Updated, Waits for Kaur) are tinted |
| Reviewer | Documents table wrapped names | Wider table column, no-wrap on type |

## Kept, with reasons
- **Refusal card first on Overview** (reviewer #6): PRD MUST and the 1:10 demo moment; it stays above the KPIs.
- **Fraunces wordmark** (reviewer #12): BRAND §6 keeps Fraunces in the wordmark only; page titles are already Noto Sans like the phone apps.
- **Before/after tiles on Impact** (reviewer #12): two numbers with their files read faster on a projector than a table; kept, each tagged Synthetic.
- **Dark-mode surface steps** (reviewer #5): token values from prompt 07; noted for a design-system pass with the shop app's dark containers.
- **Raw px sizes in the mock-up CSS** (Codex #7): same as the shop and delivery mock-ups; colours are tokens only (checked). Prompt 19 builds with the Tailwind type, spacing and radius tokens.
- **Spans instead of buttons and links** (Codex #6): static mock-ups for PNGs; prompt 19 uses shadcn Button and Link with focus states.
- **Approvals count in the nav** (Codex #8): a count of real waiting items, the M3 nav badge (same as the shop app), not decoration.
