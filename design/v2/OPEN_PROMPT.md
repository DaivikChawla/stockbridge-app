# The Claude Design prompt (final, 4 Dec)

## How to run it
- **Where:** a new Claude Design project. Our account has no saved design system. If Claude Design offers one, say no.
- **Model:** Claude Opus 5.5, at the highest effort the picker offers.
- **Attach nothing.** Paste only the text between the two rules.
- **Why it's written this way:** see `docs/reviews/2026-12-04-design-prompt-decision.md`. Claude, Codex and Gemini each did their own research; the reasons are there.

---

Design Stockbridge. You have full creative freedom, and I want you to take real swings rather than play it safe. Go straight into designing without asking me questions first, and finish every direction in full.

Stockbridge is an AI agent for small Indian grocery shops, called kiranas, and the distributors who supply them. The same item can sit on one shop's shelf until it expires while a shop a few streets away keeps selling out of it. Stockbridge knows what's on every shelf on a distributor's van route, when each batch expires and how fast each shop sells it. It plans moves between shops before the stock dies. When stock would expire on the next shelf too, it refuses the move and drafts a claim to the brand instead.

The shop owners have the final say. Each can accept, decline or offer to take a different quantity. The agent remembers their answers and re-plans in under a second, keeping the approvals that still stand, so nobody who already agreed is asked again. Once both sides agree, it drafts the paperwork and updates the van driver's route live.

At a busy counter, an old Android phone can listen to what a customer asks for, or the owner can enter the items. The UPI payment that arrives checks the bill: if the items add up to the amount paid, the sale closes itself; if more than one basket could make that amount, the owner settles it with one tap. The owner is serving one customer while the next one waits. Out on the route, the driver's Android app shows what to pick up and drop next, and changes when the plan changes. At a laptop, the distributor sees which stock is at risk, what the agent decided and why, what the owners said, and the rupees saved.

Design it in English.

We'll demo it live on stage at Tech4Bharat, a national hackathon, in Bengaluru: the shop app on a Samsung Galaxy S24, the dashboard on a projector. By then the judges will have seen dozens of student demos built from the same templates and dashboards, and they decide in seconds whether something is a real product. They judge the quality of the AI, the working prototype and the innovation. The agent's judgement (spotting the risk, refusing a bad move, planning, asking, re-planning) is the heart of the product.

Give me four or five directions that genuinely disagree with each other: different ideas of what this product is and how it feels to use, not different palettes or fonts on one layout. Spread them from ones that would feel instantly at home on a shop counter to ones we'd never have thought to ask for. We should be able to tell them apart with their names and logos covered.

For each direction:
- give it a name and a completely new Stockbridge logo, born from the same idea;
- bring it to life on the canvas, so we see the product in use and feel what choosing it would be like;
- give it at least one moment that is genuinely hard to make, the kind a judge photographs because the agent's judgement suddenly makes sense.

Choose the screens, story, words, products, numbers, interactions and presentation that give each idea its strongest expression. Nothing above is a script.

Give every direction your full conviction and the same depth. Present them unranked; our team will choose.

---

## Round 2 (more directions)
Start a **new chat**. Paste the prompt above, then the "already have" paragraph at the end. Attach nothing.

## Round 3 (last round, max effort)
Start a **new chat** at the **highest effort**. Paste the prompt above, then this paragraph at the end. Attach nothing.

```text
We already have ten directions from earlier rounds, so don't repeat their ideas. Find genuinely new ones that disagree with these as well as with each other:
- Bahi: the agent keeps the shop's paper account book (red margin notes, rubber-stamp approvals).
- Bol: the agent is a voice that listens, asks and speaks, with a loud painted-shop-sign look.
- Loop: the agent runs a transit line (shops as stations, moves as rides, the plan as a timetable).
- Fuse: every batch is a lit fuse racing its expiry, with the reasoning shown as sliders and charts.
- Docket: every decision is a ruling (granted, amended, refused) with its reasons, laid out like a newspaper front page.
- Tarazu: the counter's digital weighing scale (brushed steel, red LED digits); every decision is a weighing.
- Pados: a neighbour in the route's group chat; each plan is a post the owners answer.
- Almari: the shelf itself is the interface, with packs drawn where they sit and seen through the camera.
- Mausam: spoilage as a TV weather forecast in plain odds, with a storm map of the route.
- Chaal: the route as a chessboard, where the agent's moves and refusals are annotated like a game.
```

## Follow-ups (only if needed, after round 1)
- **If AI default looks crept in:** use the official Opus 5.5 advice and name the exact pattern you see, extending the list as needed: "In [direction], replace the [cream background / italic accent words in headlines / 01-02-03 labels / small monospace labels / pill buttons everywhere / Inter or Space Grotesk] with a choice made for this product."
- **If directions look too alike:** "[X] and [Y] feel like the same idea. Push [Y] somewhere genuinely different."
- **Branch without losing work:** "Save what we have and try a completely different approach for [direction]." There is no version history, so save first.
- **Combine:** "Use [X] as the base and bring in [specific thing] from [Y]."
- **Real products:** attach the pack shots from `design/v2/assets/packs/` with "Use these real products in [direction]."
- **Self-review:**
  - "Pretend you're a kirana owner seeing this at a busy counter. Where would you get confused?"
  - "Look at the dashboard as a judge at the back of a hall, on a projector. What can't you read?"
- **Hand-off, after the pick:** "List [direction]'s fonts, colours and type scale so we can build it."
- **Hindi:** "Show [direction]'s counter in Hindi."
