# Review of the team's picks, and a "best of" plan (5 Dec)

> **Superseded (5 Dec).** Replaced by `design/v2/final/FINAL_DIRECTION.md` and `design/v2/final/PROMPT.md`, after the blind look-and-feel panel.

**The team's ranking (Daivik, corrected 5 Dec):**
1. **Bahi**, clearly first.
2. Then Almari, Kaanch and Mandi.
3. **Crease** at about fourth. The 4 Dec message ranked it too high.
4. Barni last of the picks.

**Status:** this review was written knowing the team's ranking, and it used Crease as the base. A blind panel (Codex and Gemini, given no ranking and no tool names) is reviewing all 19 directions. The plan below will be redone after that panel.

**What was reviewed:** each board was opened in a real browser from the HTML exports (`open-round-1|2|3/canvas-export.html`, `codex-round-1/crease/`). The interactive parts were clicked through and the animation code was read. The screenshots are in `refs/`.

## What each one gives us

### Crease: the base (the most unique overall direction)
- **The idea:** a batch is a carton. The agent's plan is how the carton folds: panels A, B and C, one per destination. The same fold ID (GD-41/A) runs from the distributor's manifest to the driver's barcode label.
- **The look:** carton ivory #F2EADC, ink #241E18, vermilion #DC421D, kraft #E8D7B9. Archivo Black for headlines, DM Sans for text, IBM Plex Mono for data.
  - It has huge numbers (12 · 8 · 4), dashed die-cut lines and a lot of air.
- **Why it works:**
  - **It's ownable:** no other entry will look like a dispatch table.
  - **It's honest about logistics:** splitting a batch is what the agent actually does.
  - **It's calm:** the big numbers are readable from the back of a hall.
- **What it lacks:**
  - The dashboard shows one carton, not the whole route.
  - The agent's reasoning, the refusal, the owners' answers and the re-plan are barely visible. That is the heart of the judging criteria.
  - "Split the carton." reads like a landing page, not a tool.
  - Its hero relies on one generated product photo.

### Bahi: the interactions and layout pieces (Daivik: "bill animations and layout elements were great")
- **The counter moment.** Two receipt cards, Basket A and Basket B, show the ₹134 payment.
  - Tapping one brings down a green **PAID** rubber stamp. The animation goes from scale 1.8 to 0.94 to 1, rotated −14°, fading in.
  - The other basket fades to 32% and shrinks to 0.97. The chosen one tilts −0.6°, as if a hand set it down.
  - A note then confirms the shelf counts ("Parle-G 23 → 21, butter 9 → 8").
  - A "Wrong one, reopen" undo is always there.
  - This is the best single interaction in all 19 directions: it shows the checksum, the choice and the stock update in one gesture.
- **Consent as stamps:** "RAVI ✓", "SURESH 6", "FAROOQ 4 ✓". A counter-offer stamp is a different colour from a plain yes.
- **The refusal:** the bread row is struck through in red, with the arithmetic written beside it ("Ganesh Mart sells 1.4 loaves a day … in the 2 days left that is 3").
- **The claim:** a **carbon-copy** slip with "Sign & send" and "Edit claim". That is the human-approval rule, shown physically.
- **"Two hands":** the facts are printed, and the agent's judgement is in a second, distinct voice (red handwriting). You always know which is which.
- **Risk:**
  - The cream paper, serif headlines and italic handwriting sit closest to the AI default look that Anthropic's own guide names.
  - Handwriting is hard to read on a projector.
  - Keep the behaviours, not the ledger skin.

### Almari: the calm, visual proof
- **Packs drawn as packs**, on the shelf where they sit, with counts underneath. The packs that move are outlined in orange.
- **On the projector:**
  - a **"Without / With Stockbridge" toggle** and a **Thu, Fri, Sat, Sun stepper**;
  - one headline number per state (₹3,775 against ₹25 + ₹1,620 claimed);
  - arcs for the moves, and a × where the refused move would have gone.
- **The owner's ask** is one sentence of arithmetic, then three buttons: "Set aside 24", "Fewer", "Keep all".
- **Risk:** the point-the-camera screen promises recognition the prototype can't deliver. Use the shelf drawing, not the camera.

### Kaanch: the agent's working (the AI-quality criterion)
- **A log with verbs:** SEE, DECIDE, REFUSE, ASK, HEARD and REPLAN, each line timestamped with its numbers.
- **A memory panel:** "Anand · curd capped at 12 on Tuesdays (fridge) · used in v3". Owners can delete what's stored about them.
- **The plan as versions** (v1, v2, v3), with a **diff**: removed lines in red, added in blue, and kept lines marked "kept, not re-asked".
- **"Why not Anand 18?"** and **"What it didn't touch"** panels.
- **The driver sees route v3** with "+ stop 7, ~ stop 5": what changed and why, not a surprise reshuffle.
- **Risk:** it is mono on grid paper with a cursor, a developer-tool look. Keep the structures, not the look.

### Mandi: the clean tables and the refusal arithmetic
- **The refusal as two bars:** the ASK (15 paneer) against the BIDS (5, every shop, 36 h), leaving "10 unfillable, claim ₹1,425". This is the clearest picture of why it refused.
- **The owner's request is a ticket** with its terms: clear by, your sell speed, days to sell all.
- **A three-column book:** Asks, then Matches (what the agent cleared), then Bids (spare capacity).
- **A ticker** of events along the bottom of the projector.
- **Risk:** small uppercase mono labels everywhere (a known default), and the trading metaphor can feel cold for shop owners.

### Barni: the four fates, and the jars
- **A four-state legend** that tells a story: sells in time, cutting close, will expire here, no shop can save it (claim). Every pack can carry one.
- **The route as jars:** each shop is a jar, with **beads** for packs, coloured by fate. You read the whole route's health in a second, and an owner can see their own jar.
- **"How many will you catch?"** A big stepper (− 18 +) with the consequence written under it ("All 18. At 7 a day you clear them by Thursday").
- **Risk:** cartoon jars and a rounded friendly font can read as childish next to Crease.

## The "best of" plan

**Base: Crease.** We take its metaphor (lot, fold, panel, manifest, label), its colours, its type and its huge calm numbers. Into it we bring the following, with Crease's look and not the originals' look:

| From | What | Where it lives in Crease |
|---|---|---|
| Bahi | The PAID stamp moment and the undo | Shop counter: the two ₹ baskets become two packing slips; the stamp lands on the one tapped |
| Bahi | Consent as stamps on the fold panel | Each fold panel carries each owner's stamp: yes, counter-offer or waiting |
| Bahi | A struck-through refusal with its reason, and the carbon-copy claim | The dashboard and the claim slip, with Sign & send |
| Bahi | "Two hands": facts in one voice, the agent's judgement in another | Facts in Crease ink; the agent's reasoning as a vermilion marker note on the carton (printed, not handwriting) |
| Kaanch | Log with verbs, memory with delete, plan versions with a diff, "what it didn't touch" | Dashboard side rail; the owner's phone shows the diff after a counter-offer |
| Kaanch | The versioned route for the driver | The delivery app: "Route v3: + stop 7, ~ stop 5" on the label |
| Mandi | Refusal as need against capacity bars | The refused carton panel: "15 to clear · 5 can sell · claim" |
| Mandi | The owner's request as a ticket with its terms | The owner's phone: a fold panel addressed to them, with clear-by and sell speed |
| Almari | The Without/With toggle and the day stepper; packs drawn as packs | The projector: the route's cartons stepped forward to Sunday |
| Barni | The four fates as one colour scale | Every pack, panel and route view uses the same four states |
| Barni | "How many will you take?" stepper with its consequence | The owner's phone, on the fold panel |
| Almari, Kaanch, Mandi | Calm: one idea per screen, lots of air | Everywhere |

## Decisions for Daivik (not taken by Claude)
1. **Crease or Bahi as the base?** They were almost tied. This plan uses Crease because Daivik called it the unique overall direction. The opposite also works: Bahi's ledger as the world, carrying Crease's big numbers and fold panels.
2. **The agent's voice:** a vermilion marker note (recommended, because it reads on a projector), Bahi's handwriting (warmest), or Kaanch's mono log (most "AI").
3. **How literal the carton is:** a carton and fold panels on every screen, or the carton only for the moment and the dashboard, with plain clean screens elsewhere.
4. **Default-look check:** Crease's ivory, Bahi's cream and serif, and the uppercase mono labels in Mandi, Kaanch and Crease are all on Anthropic's list of AI defaults. Keep them only on purpose.
