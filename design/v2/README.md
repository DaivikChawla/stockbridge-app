# Design v2: the final design (5 Dec 2026)

**This is the design to build.** It replaces the look of everything made before it (ADR-021).

| What | Where |
|---|---|
| The design, live with its animations (open it in a browser) | `final/canvas-export.html` |
| Stills of every board | `final/boards/` |
| The direction and its rules: type, colour, objects, what was cut | `final/FINAL_DIRECTION.md` |
| The logo: st-bridge wordmark and app icon | `../brand/logo/`, `../brand/app-icons/`, `../brand/web/favicon.svg` |
| Approved product photos | `assets/packs/` (sources in `SOURCES.md`) |
| The prompt that made it, for later tweaks in Claude Design | `final/PROMPT.md`, `final/FOLLOWUP-1.md` |

**Two things in the export are out of date:**
- **The logo.** The arch-on-a-stamp logo on the system sheet and in the dashboard header is superseded. Use the st-bridge logo in `design/brand/logo/`.
- **Place names and shop names** (Jayanagar, JP Nagar and so on). Since c2 they are the demo's setting too: the seed (`backend/app/seed/`) reuses these shop names on a Jayanagar to JP Nagar route. The roles in the seed's story (who gives, who takes) come from the seed, not from the boards.

**The exploration is not in the tree** (19 directions, the review panels, the logo rounds, the first render). It is kept under the git tag `design-v2-exploration`:
- see it with `git checkout design-v2-exploration -- design/v2`;
- or browse the tag on GitHub.

**How the choice was made:** `docs/reviews/2026-12-05-design-look-decision.md`.
