# Gemini review: design-prompt (2026-12-04 14:54)

### 1. Research: Prompting Claude Opus 5.5 in Claude Design for Open-Ended Creative Exploration

Below, **Evidence** comes directly from official Anthropic documentation or peer-reviewed research. **Opinion** is my practitioner synthesis of how those findings interact with Claude Design's canvas and token constraints.

#### Official & Research Sources (Evidence)
1. **Prompting Claude Opus 5.5** — `https://platform.claude.com/docs/en/build-with-claude/prompt-engineering/prompting-claude-opus-5-5` (also overview/release notes at `https://platform.claude.com/docs/en/models/opus-5-5/overview` and `https://platform.claude.com/docs/en/models/opus-5-5/whats-new-opus-5-5`)
   - **Frontend design defaults:** Without concrete aesthetic steering, Opus 5.5 falls back on a narrow house style (cream/off-white backgrounds, serif display type with italic accent words, numbered 01/02/03 labels, small monospace eyebrows, pill buttons, Inter/Roboto/Space Grotesk). Vague bans like *"avoid a generic AI look"* mostly swap one default for another; naming the **specific default patterns to avoid** works reliably.
   - **Always-on adaptive thinking & effort:** Opus 5.5 runs adaptive thinking natively and uses the `effort` setting (`low` through `max`). Legacy prompt rituals (*"think carefully"*, *"step by step"*) add latency without improving quality and should be omitted.
   - **Literal adherence & front-loaded specs:** Opus 5.5 follows instructions very literally and completes ambitious, multi-part tasks best when given the complete specification and a clear **Definition of Done** upfront.
   - **Early stops on large tasks:** On big multi-part asks, Opus 5.5 can terminate early after a partial deliverable or pause to ask clarifying questions unless the prompt explicitly defines what counts as finished.
2. **Prompt Engineering Overview (Claude Platform Docs)** — `https://platform.claude.com/docs/en/build-with-claude/prompt-engineering`
   - Explaining **why** something matters (audience, physical context, stakes) outperforms long rule lists because Claude generalizes from intent.
   - Newer Claude models scope work conservatively to what was literally requested; if you want ambitious, high-craft output, ask for it explicitly.
   - Positive framing and clear boundaries outperform bloated negative constraint lists (with the specific exception of naming known frontend defaults to avoid).
3. **Improving Frontend Design through Skills (Anthropic Blog)** — `https://claude.com/blog/improving-frontend-design-through-skills`
   - Documents **distributional convergence**: left unconstrained, LLMs converge on high-probability web averages. Breaking convergence works best by guiding *dimensions* of design (typography, color/theme polarity, spatial layout, motion/atmosphere) rather than dictating a single template.
4. **Introducing Claude Design (Anthropic)** — `https://www.anthropic.com/news/claude-design` (and Claude Help Center articles under `support.claude.com`, including *"Get started with Claude Design"*)
   - Claude Design generates live, interactive visual artifacts (HTML/CSS/SVG) on a split chat-and-canvas workspace, inherits any org design system if present (none here), and supports iterative refinement via chat or inline canvas comments.
   - Because Opus 5 / 5.5 has very strong **visual UI replication** from uploaded images, screenshots pull generation heavily toward the reference's layout and hierarchy.
5. **Verbalized Sampling: How to Mitigate Mode Collapse and Unlock LLM Diversity** (Zhang et al., ICML) — `https://arxiv.org/abs/2510.01171`
   - Post-training alignment induces **typicality bias** (mode collapse) when you ask for one "best" answer. Asking a model to map out a *distribution* of multiple distinct candidates across a spectrum (conventional to unconventional) increases creative diversity 1.6x–2.1x, with larger gains on more capable models.

#### Practical Synthesis for This Exact Task (Opinion)
- **Divergence needs axes, not rules.** If you ask an LLM for "5 different directions" without saying *what* should disagree, it often produces 5 color-and-font skins over the same layout skeleton. Naming structural axes of disagreement (light vs. dark, visual metaphor, layout geometry, how the agent manifests) unlocks freedom instead of restricting it.
- **Claude Design logos are SVG code.** Claude does not generate raster logo illustrations; it writes SVG. Telling it to design crisp, scalable vector marks/wordmarks plays to its strength and prevents awkward pseudo-3D blobs or generic stock icons.
- **Guard the output budget.** Asking for 5 directions × 3 full screens × 3 logo contexts in one shot (~30 mini-layouts) causes silent quality dilution: directions 4 and 5 become thin thumbnails. Letting Claude decide *which* views best prove each unified 3-surface direction keeps craft high across all 5.
- **Don't let Claude stop to interview you.** In Claude Design, open-ended prompts frequently trigger a turn of clarifying questions instead of designs. One explicit sentence ("Go straight into designing without asking clarifying questions, and build all directions in full") prevents that stall.

---

### 2. Concrete Critique of the Current Draft

#### Lines that restrict output for no good reason (or contradict Daivik's direction)
1. **`CONTENT.md has real names, numbers and strings (English and Hindi) from the product. Use as much or as little as you like.`**
   - Directly conflicts with Daivik's rejection of CONTENT.md and his **English-first** rule. Because Opus 5.5 follows attached context literally, even "optional" copy acts as a magnet—all 5 directions collapse back into the same four pre-scripted screens and bilingual text.
2. **`Uses English, Hindi and a regional language, mixed with English product names.`**
   - Contradicts "English is the main language; Punjabi is 100% removed; Hindi/Kannada may be added later." Leaving this in causes Claude to burn screen real estate on language toggles and Devanagari subtitles across every direction.
3. **`Show it at real sizes too: the app icon on an Android home screen, the dashboard header, and big on a stage slide.`**
   - Micro-manages deliverables and eats huge canvas budget (15 mockups just for logo framing across 5 directions). Claude wastes effort drawing fake Android home screens and fake Keynote slides instead of perfecting the vector mark and product UI.
4. **The exact scripted test numbers (`about eight kiranas`, `9 jars of Horlicks`, `bread with 2 days left`, `"only 3, not 7"`, `₹30`, `"ek Surf, ek Good Day de do"`, `"Surf ₹10 or ₹20?"`)**
   - Opus 5.5 treats exact numbers and quoted UI strings as required test fixtures. Result: all 5 directions build the exact same four widgets (a "9 jars" Horlicks card, a "2 days" bread warning, a "3/7" counter-offer pill, a "₹30" popup), making them feel like 5 themes of one storyboard rather than 5 genuinely distinct design concepts.
5. **`Our current design is warm beige cards on a cream background, an ink-blue accent, a ledger feel, every card the same weight... Leave it behind.`**
   - Partially redundant with the defaults paragraph, and slightly over-restrictive: banning "ink-blue" and "ledger feel" preemptively kills bold, non-wireframe directions (for instance, a high-contrast modern *bahi-khata* ledger or a sharp industrial cobalt/navy logistics system). What you actually want to leave behind is **flat, timid, equal-weight card wireframes**.
6. **`terracotta, amber or purple accents`** + **`If a direction's idea genuinely needs one, use it and say why.`**
   - Banning `amber` across the board is a literal-following hazard—it can block genuinely bold Indian retail/industrial accents (turmeric, saffron, hazard yellow/amber on dark). Better to name the specific *cliché combo* (the warm cream + serif italic + muted terracotta editorial look, and the purple-gradient SaaS look). Also, drop "and say why"—you want visual conviction, not defensive paragraphs.

#### Lines that genuinely help (keep and sharpen)
1. **`You have full creative freedom, and I'd rather see you take a real swing than play it safe.`** — Directly counters Opus 5.5's conservative scoping default.
2. **The "Why this matters" paragraph** (Tech4Bharat finale, Bengaluru live stage, Galaxy S24 + projector, judges fatigued by identical student templates, making agent judgement visible and memorable) — High-leverage intent framing; gives physical and competitive reality without prescribing pixels.
3. **`Four or five directions that genuinely disagree with each other, not variations of one idea... Spread them wide, from the confidently familiar to the genuinely risky.`** — Directly fights mode collapse.
4. **`Give each at least one moment that is genuinely hard to make, something a judge would photograph and an engineer would send to a friend, and that grows out of what the agent actually does rather than being decoration on top.`** — The strongest creative lever in the entire draft.
5. **`Which screens, moments and details you show, and how, is entirely up to you.`** — Protects structural freedom.
6. **Naming specific Opus 5.5 default patterns to avoid** — Directly aligned with Anthropic's Opus 5.5 docs (just needs tighter phrasing so it doesn't ban bold colors).
7. **`For each direction, give it a name and note its fonts and key colours, so we can build the one we pick.`** — Clean handoff with zero creative restriction.

#### What is missing
1. **Explicit "Do not rank or pick a winner."** — Daivik explicitly required this. Without it, Claude almost always adds a "Recommended direction" conclusion that biases the team.
2. **Explicit "The interface is in English."** — Never stated in the draft!
3. **Structural axes of disagreement** — Telling Claude that directions should disagree on *architecture, theme polarity (light/dark), visual world, and how the agent shows up*—not just colors and fonts.
4. **Vector-first logo clarity** — Noting that each logo should be a crisp original SVG mark + wordmark that scales cleanly from an app icon to a stage screen, without forcing 15 staged mockups.
5. **No-stall / Definition of Done instruction** — Telling Opus 5.5 to skip clarifying questions, deliver all 4–5 directions in full in one cohesive interactive canvas, and not stop partway.
6. **Clarifying the 3-surface relationship** — Stating clearly that each direction is one unified brand and design language across the three surfaces, and Claude picks the sharpest screens/moments to prove how the system holds together.

---

### 3. Attachments & Story Details: The Trade-Offs

#### Should any file be attached?
- **Old screenshots: No.** Opus 5/5.5 is strong enough at visual UI replication that old screenshots act like gravity, pulling layout density and hierarchy right back toward the flat design you are throwing away.
- **CONTENT.md: No.** Attaching scripted screens and Hindi copy narrows all 5 directions into the same 4-screen wireframe and violates the English-first direction.
- **AI-generated product pack shots (Horlicks, Surf Excel, Good Day, Britannia bread): No for Pass 1 (this exploration); Yes for Pass 2 (refining the chosen winner).**
  - *The trade-off:* Pack shots add instant Indian kirana authenticity, **but** in a broad 5-direction exploration they introduce two hidden restrictions:
    1. **Color gravity:** Bright blue/red/yellow packaging forces Opus 5.5 toward neutral light-grey/white containers so the photos don't clash, quietly killing darker, bolder, or more typographic directions.
    2. **Layout gravity:** Giving 4 product photos nudges Claude to build a "product-photo card grid" in every single direction—even in directions where a spatial route twin, typographic ledger, or voice-first counter interface would be far stronger.
  - *Recommendation:* Run this exploration with **zero attachments** so all 5 directions are maximally free. Once the team picks a direction (or combines pieces of two), attach the pack shots in the follow-up turn to ground the winning system with real imagery. *(If Daivik still wants them attached on Pass 1 anyway, add one line: "Attached product photos are optional—any direction is free to use them, stylize around them, or skip photos altogether.")*

#### Should the prompt keep the concrete story details (9 Horlicks, ₹30 UPI checksum, "only 3", bread refused)?
There is a sharp split between **product mechanics** (essential) and **fixed script numbers** (restrictive):
- **If you remove all concrete mechanics** and write abstractly ("an AI inventory agent for small Indian retailers"), Claude collapses into generic Western B2B supply-chain SaaS: SKU tables, generic bar charts, warehouse badges. You lose Stockbridge's entire thesis—*agentic refusal*, *sub-second partial-approval re-planning*, and *ambient voice + UPI payment verification*.
- **If you keep every exact number and quote** (`8 kiranas`, `9 jars`, `2 days`, `"only 3, not 7"`, `₹30`, `"Surf ₹10 or ₹20?"`), literal-following Opus 5.5 turns those into mandatory UI fixtures, so all 5 directions show the same four widgets with the same numbers.
- **Best trade-off:** Keep the **vivid real-world mechanics** (Indian kiranas on a distributor's weekly van route; moving slow stock before expiry while *refusing* near-expiry items and filing a brand claim instead; partial owner counter-offers re-planning the route in under a second without re-asking others; ambient counter audio checked against incoming UPI payments with one-tap ambiguity resolution). Drop the rigid fixture numbers, and explicitly tell Claude that any examples are illustrative so each direction can invent its own realistic Indian FMCG products, rupee figures, shop names, and moments.

---

### 4. Complete Prompt (Ready to Paste into Claude Design — Opus 5.5, Max Effort)

```text
Design Stockbridge. You have full creative freedom, and I want you to take real swings rather than playing it safe. Go straight into designing without asking clarifying questions, and finish every direction in full before stopping.

What Stockbridge is
Stockbridge is an AI agent that stops small Indian neighbourhood grocery shops (kiranas) from losing cash to stock that expires on their shelves while a nearby shop runs out of the exact same item.

How the world works:
- A distributor's van serves a cluster of kiranas on a weekly route.
- Stockbridge tracks each shop's inventory by batch and expiry alongside how fast each shop actually sells it.
- Before slow stock dies on a shelf, the agent plans transfers to nearby shops that will sell it in time.
- Judgement matters as much as automation: when stock is too close to expiry and would only die on the next shelf too, the agent refuses to move it and drafts a brand-return claim instead.
- Both shop owners approve on their phones. If an owner counters with a smaller quantity, the agent re-plans the route in under a second without disturbing anyone who already agreed, drafts the paperwork, and updates the van driver's route live.
- At the shop counter, a phone listens passively to what customers ask for at the counter. When the UPI payment arrives, the amount acts as a checksum on the bill: if the spoken items add up to the paid amount, the bill closes itself; if two combinations could match the amount, it asks the owner a single-tap clarifying question.

Three surfaces, one unified product (all UI in English)
1. Shop app (Android): used by a kirana owner at a busy, sunlit counter. Fast, glanceable numbers matter far more than paragraphs of text. (Spoken customer audio may naturally include Indian product names or everyday counter speech, but the app interface itself is in English.)
2. Delivery app (Android): used outdoors by the van driver on the move; stops in sequence, pickups and drops, updating live whenever the plan shifts.
3. Distributor dashboard (web): used on a laptop; at-risk stock, route state, agent decisions and refusals, owner responses, and rupees saved.

Why this matters
This is our entry for Tech4Bharat, a national hackathon. The finale is live on stage in Bengaluru: the shop app on a Samsung Galaxy S24 and the dashboard projected behind us. By the time we present, the judges will have seen dozens of student demos built from the same templates and generic dashboards. They decide within seconds whether this looks like a real, category-defining product or a student prototype. They judge AI quality, execution, and innovation. The agent's judgement—detecting, refusing bad moves, planning, negotiating, and re-planning live—is the soul of Stockbridge, and the design should make that intelligence unmistakably visible and memorable.

What to build
Create 5 genuinely different design directions in a single interactive workspace so our team can explore and compare them.

- Make the 5 directions truly disagree with each other—not 5 palettes or font swaps on one layout. Let them diverge across visual world, light and dark polarity, typography, spatial structure, information density, and how the agent's presence feels.
- Spread them wide across the spectrum: from confidently familiar and immediately shippable to genuinely bold and risky.
- Treat each direction as a complete brand and UI language across the three surfaces. Which exact screens, interactions, and moments you show for each direction—and how you compose them—is entirely up to you. Use realistic Indian grocery products, shop names, and rupee figures of your own; nothing above is a fixed script.
- Give every direction at least one signature moment that is genuinely hard to pull off—something a judge would photograph on stage and an engineer would send to a friend—born directly out of what the agent actually does rather than decoration bolted on top. Make use of the live interactive canvas where motion or interactivity helps prove the idea.
- Design a brand-new logo from scratch for each direction: an original, crisp SVG mark and wordmark born from the exact same concept as its UI, built to hold up cleanly from a small Android app icon up to a huge stage backdrop.
- For each direction, include its name, core typography, and key color values so we can build whichever one we choose.
- Do not rank, score, or recommend a winner. Present all 5 with equal conviction—our team will decide.

One guardrail against AI design defaults
Leave behind timid, flat, equal-weight card wireframes, and treat Claude's usual frontend defaults as off the table unless a direction's concept genuinely demands one: warm cream or off-white editorial backgrounds paired with serif italic-accent headlines and muted terracotta; generic purple-gradient SaaS themes; numbered "01 / 02 / 03" eyebrow labels; tiny monospace taglines; pill-shaped buttons everywhere; and default Inter, Roboto, or Space Grotesk typography.
```
