# Review of the final render (5 Dec)

**Source:** the Claude Design export (`canvas-export.html`), rendered to `boards/` and clicked through in headless Chrome.

## Verdict
It reads as one product, not a collage:
- the ledger paper, chits, stamps, carton and shipping label share one type system and one palette;
- the agent's red hand is clear;
- no serif, no mono, no pills.

## What works (tested in the browser)
- **Counter:** tapping Basket A brings down the PAID stamp. Basket B fades back, the shelf counts tick down with −1 and −2 beside them, and the bar offers "Basket A paid · ₹313" with "Wrong one? Reopen".
- **Carton unfold:** the panels open from the centre, the flaps follow, then the stamps land (Only 9, Yes, Yes, Yes). Fold A is struck from 12 and rewritten as 9.
- **Delivery:**
  - "See what changed" strikes 12 and rewrites it as 9 on the label, in red hand;
  - "Changed in route v3" lists both changes;
  - the button becomes "Counted 9 · ask Ravi to sign".
- **Dashboard:** the Without and With toggle and the day stepper work. The day-book, memory with Forget, plans crossed out, v1 to v3 and "Owners asked twice: 0" all read as one ledger.
- **System sheet:** usable as a token source:
  - type roles with width, weight and size;
  - colours with contrast notes;
  - the stamp set;
  - the motion timings (strike 260 ms, rewrite 380 ms, stamp 420 ms, unfold 520 ms spring);
  - button shapes (radius 12, squaring to 6 when pressed).
- **Logo:** the stamp, a 48 grid, an adaptive icon, a favicon at 16, 32 and 48, and the wordmark in light and dark.

## What to fix (one follow-up)
1. **Carton:** the stamps sit on top of the shop names, so "Sri Sai Super Mart" can't be read under ONLY 9.
2. **Counter:** the "On your shelf" rows show empty squares where the pack thumbnails should be.
3. **Line breaks:** "Good Day Cashew 75 g" breaks between 75 and g on the offer chit. Number and unit need to stay together everywhere.
4. **System sheet:** "₹466" overlaps the "Tabular figures, always" note.
5. **Logo:** at small sizes the arch with three hangers can read as a hard hat. It needs to read as a bridge first. This one is Daivik's call.
6. **Projector:** the dashboard's three columns are dense at 1280 × 720. Check the smallest text at that size.

## Notes for the build (not design fixes)
- "Re-planned in 0.38 s" must show the planner's measured time, not a fixed number.
- Bournvita is not a short-expiry product. The demo seed should use perishables (curd, bread, paneer) for the at-risk lots.
- One click target could not be checked: the stepper's minus. It didn't respond to a text-based click in the test helper, so check it by hand.
