# One open prompt for Claude Design

Paste everything between the two rules into a new Claude Design chat. Use the newest Opus at the highest effort.

Attach:
- `design/v2/HERO.md`: the real content of every frame;
- the 4 PNGs in `design/v2/anti-refs/`: our current look;
- `design/brand/logo/mark.svg`;
- optionally, a few pack shots from `design/v2/assets/packs/`.

---

I want you to design Stockbridge, and I'm giving you full creative freedom. Surprise me.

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

**Why this matters now.** This is our entry for a national hackathon (Tech4Bharat). The finale is live on stage in Bengaluru: the shop app on a Samsung Galaxy S24, the dashboard on a projector. The judges decide in seconds whether this is a real product or a student prototype. They score the quality of the AI, the working prototype and the innovation. The agent's judgement (detect, refuse, plan, ask, re-plan) is the heart of it, and the design should make that judgement visible and memorable.

**What I want from you.** Several genuinely different visual directions for this product, each one a complete, confident point of view, so I can choose. Not variations of one idea. Name each direction. For each, show at least:
- the shop counter at the moment of the one-tap question;
- the shop's requests inbox (a return of 9 Horlicks for a ₹2,160 credit note);
- the dashboard overview the morning after the agent ran;
- the driver's route right after it changed live.

Show it in a second language too, so I can see it holds up beyond English. Show the moments that should move, and how. Then tell me what makes each direction work and its biggest risk.

**Context attached.**
- `HERO.md` has the real content for these screens: names, numbers and strings in English and Hindi. Use it so the designs feel real; you can restructure and reword the English freely.
- The four screenshots are our current design. The team finds it flat, beige and forgettable, like a wireframe, not a shipped product. Don't iterate on it.
- The logo mark is ours; keep or evolve it as you see fit.

The bar: something a top funded Indian startup would be proud to ship in 2026, and that a judge remembers after twenty other demos. Go as far as you think is right.

---

## Notes for us (not part of the prompt)
- English is the default language (Daivik, 3 Dec). The third language (Kannada or Punjabi) waits on ADR-020, so the prompt says "a regional language".
- This replaces the narrow A to C direction blocks. The team found those results over-constrained.
- The partial A, B and C drafts and the D and E work stay in `directions/` for reference.
