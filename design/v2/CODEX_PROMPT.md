# The Codex prompt (GPT-6.2 Astra), 4 Dec

The same open brief as `OPEN_PROMPT.md`, rewritten for GPT-6.2 Astra running in Codex CLI. It writes into `design/v2/codex-round-1/`.

## What OpenAI's guidance changes
These points come from the official "Using GPT-6.2" guide (developers.openai.com/api/docs/guides/latest-model) and the earlier frontend guides for GPT-5.4 and GPT-5.5:
- **State the outcome and what "done" means.** Tell it to keep working without stopping, and to make reasonable, reversible assumptions instead of asking ("Bias towards action, and persist until you've completed the task").
- **Image generation is the main visual tool.** OpenAI says to generate a reference with GPT Image, "build the asset, render it, and refine it against the reference". It also says to generate "a mood board or several visual options before selecting".
- **Check the work by looking at it.** Playwright screenshots "significantly" improve how polished the result is (GPT-5.4 blog, GPT-5.5 frontend prompt).
- **Ground it in real content.** Real copy and context are "one of the simplest ways" to improve the result (GPT-5.4 blog).
- **Write for a concise model.** GPT-6.2 is concise by default, so the prompt asks outright for depth in each direction.
- **Reasoning effort is `high`, not `ultra`.** OpenAI says to start at `medium` for GPT-6.2, and that "low and medium reasoning levels often lead to stronger front-end results", with room to go higher for ambitious designs (GPT-5.4 blog). `high` is that headroom.
- **No ban lists.** This follows Daivik's rule of full freedom, the same as the Claude prompt.

## How it is run
```
codex --search exec -C <repo> -s workspace-write \
  -c model_reasoning_effort="high" \
  -c sandbox_workspace_write.network_access=true \
  -c 'sandbox_permissions=["disk-full-read-access"]' - < prompt
```

---

<goal>
Design Stockbridge: four or five directions that genuinely disagree with each other, each with a brand-new logo and the product brought to life. You have full creative freedom. Take real swings rather than playing it safe. My team will choose one direction to build.
</goal>

<product>
Stockbridge is an AI agent for small Indian grocery shops, called kiranas, and the distributors who supply them. The same item can sit on one shop's shelf until it expires while a shop a few streets away keeps selling out of it. Stockbridge knows what's on every shelf on a distributor's van route, when each batch expires and how fast each shop sells it. It plans moves between shops before the stock dies. When stock would expire on the next shelf too, it refuses the move and drafts a claim to the brand instead.

The shop owners have the final say. Each can accept, decline or offer to take a different quantity. The agent remembers their answers and re-plans in under a second, keeping the approvals that still stand, so nobody who already agreed is asked again. Once both sides agree, it drafts the paperwork and updates the van driver's route live.

At a busy counter, an old Android phone can listen to what a customer asks for, or the owner can enter the items. The UPI payment that arrives checks the bill: if the items add up to the amount paid, the sale closes itself; if more than one basket could make that amount, the owner settles it with one tap. The owner is serving one customer while the next one waits. Out on the route, the driver's Android app shows what to pick up and drop next, and changes when the plan changes. At a laptop, the distributor sees which stock is at risk, what the agent decided and why, what the owners said, and the rupees saved.

The product is in English.
</product>

<why_it_matters>
We'll demo it live on stage at Tech4Bharat, a national hackathon, in Bengaluru: the shop app on a Samsung Galaxy S24, the dashboard on a projector. By then the judges will have seen dozens of student demos built from the same templates and dashboards, and they decide in seconds whether something is a real product. They judge the quality of the AI, the working prototype and the innovation. The agent's judgement (spotting the risk, refusing a bad move, planning, asking, re-planning) is the heart of the product.
</why_it_matters>

<what_we_already_have>
Other designers have already explored these ideas. Don't repeat them; find genuinely new ones that disagree with these as well as with each other:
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
</what_we_already_have>

<how_to_work>
- Start by using the image generation tool to explore: mood boards, concept frames or anything else that helps you find strong, distinct ideas. Then commit to four or five directions.
- For each direction, generate a reference image of how it should look. Build it, render it, look at it, and refine it against the reference until it reaches the bar.
- Choose the screens, story, words, products, numbers, interactions and presentation that give each idea its strongest expression. Invent realistic Indian shops, products and rupee amounts. Nothing above is a script.
- Each direction gets the same depth and your full conviction. Don't let the later ones get thinner.
- Make reasonable assumptions and keep going. Don't stop to ask me anything, and don't stop until every direction is finished.
</how_to_work>

<deliverables>
Write everything inside `design/v2/codex-round-1/`, one folder per direction (`<direction-name>/`). Don't touch any other part of the repo.

For each direction:
- a name and a completely new Stockbridge logo, born from the same idea;
- the product brought to life across the shop app, the delivery app and the dashboard, in whatever form shows it best. Real HTML/CSS screens you can open in a browser are best; generated images are fine where they show the idea better;
- at least one moment that is genuinely hard to make, the kind a judge photographs because the agent's judgement suddenly makes sense;
- PNG renders of every screen at real size (phone at 360 × 780 CSS px, dashboard at 1440 × 900), so the team can compare without opening code;
- a short `README.md`: the idea in two sentences, the moment, and the fonts and key colours.

At the top of `codex-round-1/`, add an `index.html` that shows every direction side by side, unranked.
</deliverables>

<done_when>
- Four or five directions are finished, each to the same depth, with a logo, screens across all three surfaces, its moment, and PNG renders.
- Each direction is easy to tell apart from the others, and from the ten listed above, with its name and logo covered.
- You have looked at every PNG yourself and fixed anything broken, cramped or unreadable.
- Your final message lists the directions, unranked, with one line each. Our team will choose.
</done_when>
