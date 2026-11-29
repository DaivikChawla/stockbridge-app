# p27 PR review: decision (2026-11-30)

Reviewers: Codex and Antigravity were unavailable (see `2026-11-30-p27-plan-decision.md`), so a fresh reviewer subagent read the diff against AGENTS.md §4–7 and `backend/app/realtime/routes.py`. It found the new endpoint private and its SQL correct; 12 findings on the client.

| # | Finding | Decision |
|---|---|---|
| 1 | Query cache survives sign-out: an accountant signing in after the admin in the same tab could see cached rates | **Fixed.** One QueryClient per session token (`providers.tsx`); the old cache is cleared when the token changes |
| 2 | `cancelRefetch: false` can keep a fetch that started before the event | **Fixed.** Invalidations cancel and refetch |
| 3 | No SSE watchdog; socket watchdog waited on `close()` | **Fixed.** One watchdog for both transports; on two missed pings it drops the handlers or aborts the fetch and retries at once |
| 4 | SSE ignored terminal `error` codes and could leave a response open | **Fixed.** `error` codes map like close codes (4401 signs out, 4403/4404 pause); the fetch is always aborted in `finally` |
| 5 | "Moving this week" counted every move ever | **Fixed.** Only moves whose van day is in the route's Monday–Sunday week (`weekOf`, tested) |
| 6 | Accountant saw ₹0 at risk and 0 stock-outs as facts | **Fixed.** "Not shown for your role" |
| 7 | Cell headline was one lot, not the shop's stock | **Fixed.** Headline is the cell's total stock; the lot's batch and expiry stay below |
| 8 | Cell `aria-label` hid the numbers from screen readers | **Fixed.** Visually hidden prefix instead; the visible numbers are read too |
| 9 | Map reset pan and zoom on every live refetch | **Fixed.** Fits once per route |
| 10 | Overview date blank outside demo mode | **Fixed.** Uses the twin's `today`, always set |
| 11 | No error state when moves or cycles fail | **Fixed.** Included in the page's error state |
| 12a | 40 px controls (route menu, "Route twin" link, search) | **Fixed.** 48 px |
| 12b | `?shop=` from another route opens an empty drawer | **Fixed.** Ignored unless the shop is on this route |
| 12c | Language/theme menu items without `aria-checked` | **Fixed.** Radio items |
| 12d | "Live" word shown while reconnecting | **Fixed.** The live line says the actual status |
| 12e | `fontSize: 12`, bar radius, row estimate | **Kept.** Recharts writes SVG attributes, which can't read CSS variables; they are named and commented. The row estimate is a virtualiser hint, measured after render |

Gates after the fixes: lint ✓, typecheck ✓, vitest 20 ✓, build ✓, Playwright 5/5 ✓.
