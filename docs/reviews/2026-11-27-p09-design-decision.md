# p09 delivery screens: design critique decision

A fresh reviewer (read-only subagent, impeccable critique lens) looked at the 20 PNGs against the prompt, AGENTS.md §5–6, BRAND.md and two shop boards. 12 points plus minor notes. 10 fixed, 2 partly, kept parts with reasons below.

## Fixed
1. **Re-plan reason did not explain the visible change.** The route the driver gets is committed after round 1 (Bansal 3, School Road 2, PRD g step 1), so Bansal's 3 never changes on screen. The banner now leads with what changed: "School Road Store said yes to 4 more Horlicks, the ones Bansal Kirana didn't take." The removed-stop frame is retitled "Variant: a refusal before pick-up" (it is an alternative to the Day end story, not the same day).
2. **Old numbers unreadable** ("5 9"): `.was` now has full weight 500, a 2 px strike and a gap.
3. **What to carry was muted:** stop items are now on-surface at 16 px. (Row borders not added: the shop app separates list rows by 2 px gaps and containers, and the boards should stay one family.)
4. **Map buttons 44 → 48 dp.**
5. **Dead end after a refusal:** filled "Go to day end" added, snackbar above it.
6. **Report a problem** is now an outlined 48 dp button above the main action, not a text link.
7. **Problem sheet looked pre-selected:** no choice is selected; Cancel added.
8. **Prefilled counts let the driver skip counting:** each line has a "Counted" tick, and Send stays disabled until every line is ticked ("Tick each line after counting"). Prefilling the planned number is kept, because counting up from 0 with taps is slower outdoors.
9. **Today list cut off:** two stops plus "4 more stops · see all"; tiles say "Units to pick up / drop".
10. **Couldn't send not styled as an error:** error container row with a tonal Send again.
11. **Changed signalled inconsistently (partly):** the current stop gets a tertiary ring on the map and a "Changed" tag in its card. The current stop keeps the primary fill because "where I am now" matters more than "what changed".
12. **Day end and hero icons:** the missing paper is named (INV-2294, Arora Kirana); hero icon tiles shrunk to 80 dp; shop closed uses the secondary container, not error.

## Kept
- **Call button top right on stop screens.** It is secondary; the bottom area holds the one main action and Report a problem. Calling usually happens before arriving, from the Route card's Directions sheet (Call shop is there, at the bottom).
- **Report from the Route card** (closed shop before "I've arrived"): noted for prompt 18 as an overflow item on the current-stop card; not drawn.
