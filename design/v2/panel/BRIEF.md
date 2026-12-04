# Independent design review: 19 directions for Stockbridge

You are an independent senior product designer on a review panel. Judge these designs on their merits. Nobody has told you which ones the team prefers, and you should not try to guess. Use only the files in this folder; don't read anything outside it.

## The product
Stockbridge is an AI agent for small Indian grocery shops (kiranas) and the distributors who supply them.
- The same item can sit on one shop's shelf until it expires, while a shop a few streets away keeps selling out of it.
- The agent knows what's on every shelf on a distributor's van route, when each batch expires and how fast each shop sells it.
- It plans moves between shops before the stock dies. When stock would expire on the next shelf too, it refuses the move and drafts a claim to the brand instead.
- The shop owners have the final say. Each can accept, decline or offer a different quantity, and the agent re-plans in under a second without re-asking anyone who already agreed. It then drafts the paperwork and updates the driver's route.
- **At the counter:** an old Android phone listens to what the customer asks for, and the UPI payment amount checks the bill. If two baskets could make that amount, the owner settles it with one tap. The owner is serving one customer while the next one waits.

There are three surfaces:
- the shop app (Android);
- the delivery app (Android, used outdoors);
- the distributor dashboard (web).

The product is English-first.

## The context
- **The event:** a national hackathon (Tech4Bharat). The finale is a live, in-person demo in Bengaluru, with the shop app running on a Samsung Galaxy S24. The team plans to mirror the phones and show the dashboard on a big screen; the organisers have not confirmed the screen.
- **What the judges score:**
  - technical: architecture, quality of the AI, working prototype, innovation;
  - entrepreneurial: problem relevance, market, business model, scalability, job creation.
- **What gets built:** the chosen design will be built in about two weeks, in Jetpack Compose with Material 3 Expressive (Android) and Next.js with Tailwind (web).

## What's here
- `boards/<direction>/*.png`: a still image of every board of every direction (19 directions). `MANIFEST.md` lists every file.
- `html/`: the live designs. Animations and interactions only show here.
  - `set-1.html`, `set-2.html` and `set-3.html` each hold five directions as boards.
  - `set-4/` holds four directions, one folder each, with `shop.html`, `delivery.html` and `dashboard.html`.
- `tools/play.mjs`: run it with `node` to open a design, tap things and capture frames over time. Read the comment at the top for how to use it. Use it on the interactive boards, the ones with buttons such as Play, a basket choice, accept or decline, a slider or a toggle, to judge the motion and the interaction, not just the still frame.
- Write any captures under `shots/`.

## What to do
1. **Look at every direction.** Look at all its boards, and click through its interactive moments with `tools/play.mjs`.
2. **Score each direction from 1 to 10** on:
   - **Counter clarity:** a busy owner gets it in two seconds.
   - **Agent judgement visible:** detect, refuse, plan, ask, re-plan.
   - **Memorable and distinct** to judges who've seen dozens of demos.
   - **Craft:** type, colour, layout, motion.
   - **Buildable** in two weeks on the stack above.

   Then give an overall rank of all 19, with one line of reasoning each.
3. **Name the best individual elements across all directions.** Be specific: direction, board and element, for example "the X animation on the counter board". Say why each one works.
4. **Propose one combined direction.** Name the base, what to bring in from which directions and in which look, and what to leave out. Flag the places where combining pieces would clash.
5. **Note the risks:**
   - looks that read as generic AI design (cream backgrounds, serif with italic accents, small uppercase monospace labels, pill buttons and similar);
   - readability on a big screen and outdoors;
   - accessibility;
   - anything that promises what a prototype can't deliver.

Be direct and critical. State what you actually tested in the browser and what you judged from stills only.
