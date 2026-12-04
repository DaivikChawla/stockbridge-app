# Logo brief: Stockbridge

Design a new logo for Stockbridge. You have full creative freedom on the idea. Take real swings, not safe ones.

## The product
- **What it is:** an AI agent for small Indian grocery shops (kiranas) and the distributors who supply them.
- **The problem it solves:** the same item can sit on one shop's shelf until it expires, while a shop a few streets away keeps running out of it.
- **What it does:**
  - It moves stock between nearby shops before it dies.
  - It refuses moves that would only waste stock somewhere else, and drafts a claim to the brand instead.
  - The shop owners approve every move.
- **Where it runs:**
  - an Android app on the shop counter;
  - an Android app for the van driver;
  - a web dashboard for the distributor.

## The app it must belong to
Look at `system-sheet.png`, `app-counter.png` and `app-dashboard.png`. The app's world is the **paper of the kirana trade**: the shop's ledger (bahi-khata), chits, rubber stamps, carbon copies, cartons and shipping labels.
- **Type:** Anek Latin, wide and heavy for headlines (the font is in `fonts/`, with a `wdth` axis of 75 to 125).
- **Palette:**
  - paper `#F7F3EA`
  - ink `#1E2230`
  - munim red `#D2401E`
  - stamp green `#1E7A4C`
  - haldi `#D99A1E`
  - carbon `#3B3F8F`
  - kraft `#E6D3B3`
- **The logo must feel at home in this world.** It doesn't have to be literally a stamp or a ledger; the idea is yours.

## Already rejected (don't repeat)
- A round rubber stamp with a bridge arch and three vertical hangers on a double ledger rule. At small sizes it read as a hard hat.
- A folded red ribbon "S".

## What it must do
- Read clearly as an Android app icon, a 16 px favicon, and next to the wordmark in the app header.
- Stay simple: one idea, a few shapes. It should be recognisable when tiny and in one colour.
- Avoid clichés: no shopping carts, no leaf-and-arrow, no generic AI sparkles, no gradients, no letter in a circle on its own.

## Deliverables (in your own folder only)
- **3 or 4 genuinely different concepts.** For each:
  - `<name>-mark.svg`: the mark alone, on a transparent background, viewBox 0 0 512 512;
  - `<name>-lockup.svg`: the mark plus the "Stockbridge" wordmark (you can set it as text in "Anek Latin" wide and heavy, or draw it);
  - one line in `CONCEPTS.md`: the name and the idea in a sentence.
- **Hand-written, clean SVG only.** Use flat fills from the palette, with no embedded raster images.
- If you can generate images, you may use them to explore first, but the deliverable is the SVG.
- Look at your own SVGs rendered at 512 px, 48 px and 16 px before you finish, and fix anything that breaks.
