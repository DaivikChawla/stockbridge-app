# The Claude Design prompt (final, 3 Dec)

## How to run it
- **Where:** a new Claude Design project. No design system is saved on our account (checked 3 Dec), so it starts clean. If Claude Design ever offers to attach a design system, say no.
- **Model:** Claude Opus 5.5.
- **Effort:** the highest the picker offers. Anthropic's guide calls max a setting for work where it has been shown to help. This is a one-off run where quality is the only thing that matters, so we take it.
- **Attach:**
  - `design/v2/CONTENT.md`: real content only. It is made from HERO.md with every layout rule, size and A to E instruction removed. Don't attach HERO.md itself: it is a spec for the old directions.
  - optionally, 3 or 4 pack images from `design/v2/assets/packs/`.
- **Do not attach the 4 screenshots of our current look in the first message.** Opus 5.5 copies what it sees very well, and they are beige, which is also its default house style. The prompt describes them in words instead. Keep them for a follow-up if a direction drifts back toward them.
- **Paste** only the text between the two rules.
- **Skills and MCP connectors:** none to add. Claude Design's documented inputs are uploads, linked repos and design systems. The help pages don't say whether skills apply, so don't rely on them.
- **Afterwards:** follow-ups are at the end of this file. The sources for every choice are in `PROMPT_RESEARCH.md`.

---

Design Stockbridge. You have full creative freedom, and I'd rather see you take a real swing than play it safe.

**What it is.** Stockbridge is an AI agent that saves small Indian grocery shops (kiranas) from losing money on stock that expires on their shelves.
- A distributor's van visits about eight kiranas on a route every week.
- One shop has 9 jars of Horlicks that won't sell before they expire. Another shop down the road runs out of Horlicks every week.
- Stockbridge sees every shop's stock by batch and expiry, and plans moves between shops before the stock dies.
- It refuses moves that would only shift the loss (bread with 2 days left goes back to the brand as a claim instead).
- It asks both shop owners on their phones. When one says "only 3, not 7", it re-plans in under a second without bothering anyone who already agreed.
- It drafts the paperwork and sends the new route to the van driver.

At the shop counter, an old phone listens to what customers ask for ("ek Surf, ek Good Day de do"). When the UPI payment arrives (₹30), the amount checks the bill. If the items add up, the bill saves itself. If two bills could make ₹30, it asks the owner one tap: "Surf ₹10 or ₹20?"

**Three surfaces, one product:**
1. **Shop app (Android).** The kirana owner at the counter, often in daylight. Reads numbers well, reads text slowly. Uses English, Hindi and a regional language, mixed with English product names.
2. **Delivery app (Android).** The van driver outdoors: today's stops in order, live when the plan changes.
3. **Distributor dashboard (web).** The distributor at a laptop: what's at risk, the plan, owners' answers, what the agent did and why, and rupees saved.

**Why this matters.** This is our entry for a national hackathon (Tech4Bharat). The finale is live on stage in Bengaluru: the shop app on a Samsung Galaxy S24, the dashboard on a projector. By the time they see ours, the judges will have watched dozens of student demos built from the same templates and dashboards. They decide in seconds whether this is a real product or a student prototype. They score the quality of the AI, the working prototype and the innovation. The agent's judgement (detect, refuse, plan, ask, re-plan) is the heart of it, and the design should make that judgement visible and memorable.

**What I want.** Four or five directions that genuinely disagree with each other, not variations of one idea, so my team can choose one. Spread them wide, from the confidently familiar to the genuinely risky. Make each one your best work. Give each at least one moment that is genuinely hard to make, something a judge would photograph and an engineer would send to a friend, and that grows out of what the agent actually does rather than being decoration on top. Which screens, moments and details you show, and how, is entirely up to you.

CONTENT.md has real names, numbers and strings (English and Hindi) from the product. Use as much or as little as you like.

We also need a new logo. We're throwing away the current one, so start from nothing. Give each direction its own mark and wordmark, born from the same idea as the rest of it, with the same full freedom. Show it at real sizes too: the app icon on an Android home screen, the dashboard header, and big on a stage slide.

Our current design is warm beige cards on a cream background, an ink-blue accent, a ledger feel, every card the same weight. The team finds it flat and forgettable, like a wireframe, not a shipped product. Leave it behind.

One more thing. Left to its defaults, AI design keeps landing on the same few looks: cream or off-white backgrounds; serif headlines with italic accent words; terracotta, amber or purple accents; numbered "01 / 02" section labels; small monospace labels; pill-shaped buttons everywhere; Inter or Space Grotesk. Treat these as off the table by default. If a direction's idea genuinely needs one, use it and say why.

For each direction, give it a name and note its fonts and key colours, so we can build the one we pick.

---

## Follow-ups for after the first round (use as needed)
- **Branch without losing work:** "Save what we have and try a completely different approach for [direction]." Claude Design has no version history, so save first.
- **Combine:** "Use [direction X] as the base and bring in [specific thing] from [direction Y]."
- **Self-review:**
  - "Pretend you're a kirana owner seeing this for the first time at a busy counter. Where would you get confused?"
  - "Look at the dashboard as a judge at the back of a hall, on a projector. What can't you read, and what doesn't land?"
- **If defaults crept in:** name the exact pattern ("the italic accent words", "the cream background") and ask for an on-purpose alternative. Anthropic's guide says naming the pattern works much better than "make it less generic".
- **If you want the old look as a reference:** attach the 4 PNGs from `design/v2/anti-refs/` with "This is what we're moving away from."
- **The other language:** "Show [direction]'s counter screen in Hindi, using the strings in CONTENT.md."
