# Decision: prompt 10 plan review

Plan: `2026-11-27-p10-plan.md`. Reviews: `2026-11-27-p10-plan-codex.md`, `2026-11-27-p10-plan-gemini.md`.
Gemini (Antigravity `agy -p`) first returned nothing: headless mode denied it a file-reading command. It answered once the plan, AGENTS.md §5–6 and the PRD rows were piped in with "do not run commands". Note for the skill: pipe the context to `ask-gemini.sh` rather than asking it to read files.

## Both agree (acted on)
| Point | Change |
|---|---|
| Hindi and Punjabi only for some screens breaks AGENTS.md §5 | Every string now has en, hi and pa (431 strings). `src/check.mjs` fails the render if one is missing. All hi/pa marked "needs native review". |
| 44–48 px targets is too loose; 200 % scaling not checked | Every control is 48 px or more (buttons, segmented filters, chips, text buttons, nav). `render.sh` renders Overview at 200 % zoom (720 CSS px at scale 2, `zoom200-light.png`); the layout reflows to the glance view. |
| Output folder should be `design/screens/web/` | **Rejected.** The session brief from the lead names `design/screens/dashboard/`, matching `shop/` and `delivery/`. Recorded in `design/screens/dashboard/DESIGN.md`. |

## Codex only
| Point | Decision |
|---|---|
| Route twin must show lots by batch, not only items | Accepted. Every twin cell is one lot: units, batch, expiry date, days of stock; the shop drawer lists lots by batch. |
| Planner fallback (CP-SAT → greedy) missing | Accepted. A trace step and note on the States board; owners are asked the same way. |
| Approval gating not explicit | Accepted. The Agent run shows each move with two gates (giving shop, receiving shop) and a state; a "Moves only when both say yes" tag; the trace has School Road's yes before the route change. |
| Delivery must show 5 → 9 and 2 → 6, owner confirm | Accepted. Struck old counts, changed-row tint, "Owner confirmed 9:31", "Count matched". |
| "Not measured" weakens T2 | Accepted as "Pending, no claim made" with reserved slots (item F1, silent-wrong rate, clips 0 of 30). We still don't invent numbers. |

## Gemini only
| Point | Decision |
|---|---|
| Users and roles is PRD OUT | Partly. Prompt 10 asks for it; the screen shows who can sign in (read-only) with "demo login only", and no Add user button. |
| Label every synthetic KPI | Accepted. One Synthetic caption under the KPI strip covers all five; every other page has a Synthetic tag in its header. |
| "Too far out" is not a PRD treatment | Rejected: prompt 10 lists it. It shows as a zero-count filter with an empty state, which doubles as the empty-state example. |
| Live twin indicator; automated hex and key checks | Accepted. "Live · 10:47 Sharma sold 3 Parle-G" on the twin; `check.mjs` fails on raw hex, unknown keys and em dashes. |
