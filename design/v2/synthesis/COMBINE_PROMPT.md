# Combine prompt for Claude Design (5 Dec)

> **Superseded (5 Dec).** Replaced by `design/v2/final/FINAL_DIRECTION.md` and `design/v2/final/PROMPT.md`, after the blind look-and-feel panel.

**How to run it:**
- Start a **new** Claude Design chat, using Opus 5.5 at the highest effort.
- **Attach** these files from `design/v2/synthesis/refs/`:
  - `crease-dashboard.png`, `crease-shop.png`, `crease-delivery.png`
  - `bahi-2a.png`, `bahi-2c.png`, `bahi-4.png`
  - `kaanch-3.png`, `mandi-3.png`, `almari-5.png`, `barni-3.png`
- Paste the text between the rules.
- **Before running,** settle the four decisions at the end of `REVIEW.md`. The prompt assumes the recommended options: Crease is the base, the agent's voice is a vermilion marker, and the carton is literal only where it helps.

---

Design Stockbridge as one finished direction. My team explored nineteen directions and liked parts of six. I want you to combine them into one design that feels like it was always a single idea, not a collage. You have full creative freedom on how; the pieces below are what we liked, not a layout to copy.

Stockbridge is an AI agent for small Indian grocery shops, called kiranas, and the distributors who supply them. The same item can sit on one shop's shelf until it expires while a shop a few streets away keeps selling out of it. Stockbridge knows what's on every shelf on a distributor's van route, when each batch expires and how fast each shop sells it. It plans moves between shops before the stock dies. When stock would expire on the next shelf too, it refuses the move and drafts a claim to the brand instead. The shop owners have the final say: each can accept, decline or offer to take a different quantity, and the agent re-plans in under a second without asking anyone who already agreed. At a busy counter, an old Android phone listens to what a customer asks for, and the UPI payment checks the bill; if two baskets could make the amount, the owner settles it with one tap. The driver's app shows the route and changes live. The distributor's dashboard shows what's at risk, what the agent decided and why, what the owners said, and the rupees saved. Design it in English. We demo it live in Bengaluru, the shop app on a Samsung Galaxy S24 and the dashboard on a projector, to judges who score the quality of the AI, the working prototype and the innovation.

**The base world is Crease** (attached: crease-*). A batch is a carton, and the agent's plan is how the carton folds: one panel per destination, and the same fold ID running from the distributor's manifest to the driver's label. Keep its material, its colours, its type and its huge calm numbers.

**Bring these into that world, in Crease's look, not in their original look:**
- **From Bahi** (bahi-*): the counter moment. Two possible baskets for one payment; tap one, a PAID stamp lands on it, the other fades back, the shelf counts update, and "wrong one" can undo it. We love this. Also: owner consent shown as stamps (a yes, a counter-offer and a waiting look different); the refused move struck through with the reason beside it; the claim as a carbon-copy slip with "Sign & send". And "two hands": facts in one voice, the agent's judgement in a clearly different one, so you always know which is which. Make the agent's voice a vermilion marker note that still reads on a projector.
- **From Kaanch** (kaanch-3): the agent's working. A log with verbs (saw, decided, refused, asked, heard, re-planned), a memory of what owners said that owners can delete, the plan as versions with a diff of what changed and what was kept, and a "what it didn't touch" note. The driver sees the route version and what changed, not a surprise reshuffle.
- **From Mandi** (mandi-3): why it refused, shown as need against capacity ("15 to clear, 5 can sell in time, so claim"), and the owner's request as a clear ticket with its terms (clear by, your sell speed, days to sell).
- **From Almari** (almari-5): on the projector, a Without/With Stockbridge toggle and a day stepper, so the judges watch stock that would have died get saved; packs drawn as packs, not as rows of text.
- **From Barni** (barni-3): one four-state scale for every pack everywhere (sells in time, cutting close, will expire here, no shop can save it), and a big "how many will you take?" stepper with the consequence written under it.

We liked Almari, Kaanch and Mandi because they are calm: one idea per screen and lots of air. Keep that.

Show it across the shop app (the counter moment, an owner's offer and counter-offer), the delivery app (the route as it changes) and the projector dashboard (the route, the refusal, the re-plan, the agent's working), plus the logo. Bring the moments to life on the canvas so we can click through them. Use realistic Indian shops, products and rupee amounts of your own.
