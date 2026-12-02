# Stockbridge design v2: the workflow and prompts

Dec 2, 2026 · @Daivik

## Follow guide (start here)

**Total time:** about 1.5 days, Thursday morning to Friday evening. That's roughly 14 hours of work split across the three of you. Everything below this section is only the prompts to copy.

**Google account:** use **daivikchawla001@gmail.com** (Google AI Pro) for the Gemini app, Stitch and Nano Banana Pro. The Antigravity CLI (agy) uses daivikchawlawork@gmail.com, which has the better models. If any Google page or CLI shows a different account, stop and ask me to switch before continuing.

**Thursday 3 Dec**

- [ ] **9:00, 30 min (Daivik):** Run the install commands in Step 0.
- [ ] **9:00, 30 min (Amogh):** Skipped. No product photos; the mock-ups use placeholder pack images (AI-generated or from the web).
- [ ] **9:30, 30 min (Daivik):** In Claude Code, paste the Step 1 prompt. You get BRIEF.md, HERO.md and the old screenshots.
- [ ] **10:00 to 14:00, about 4 h (Daivik):** Open 3 new Claude chats. In each, paste the master brief (Step 2) plus one direction (Step 3: A, B, C). At most 3 follow-ups each. Export the PNGs.
- [ ] **10:00 to 13:00, about 3 h (Amogh):** In Stitch, paste the master brief plus Wildcard D (Step 4). Export the PNGs.
- [ ] **10:00 to 10:45 (Parv):** In Codex or ChatGPT, paste the master brief plus Wildcard E (Step 4). Save the images, then go back to building.
- [ ] **15:00 to 16:00 (anyone):** Put all 5 directions in folders A to E. Paste the AI panel prompt (Step 5) into Gemini, ChatGPT and Claude.
- [ ] **18:00 to 19:00, 1 h (all):** Look at the phone frames on the S24 and the dashboard on a TV. Score with the table in Step 5 and pick 1 winner.

**Friday 4 Dec**

- [ ] **9:00 to 13:00, about 4 h (Daivik):** In the winner's Claude chat, paste the Step 6 prompt. Do 2 review rounds, then click hand-off to Claude Code.
- [ ] **14:00 to 17:00, about 3 h (Parv):** In Claude Code, paste the hand-off, then the Step 7 prompt. Review and merge the PR.
- [ ] **Done:** The new design is locked in the repo.

**From 5 Dec onwards**

- [ ] Add the matching addendum from Step 8 to the end of each build prompt (no extra time).
- [ ] **10 to 11 Dec, about 2 h per surface:** Run the final polish prompt from Step 8.

## Summary

Generate five directions on Thursday 3 Dec, vote that evening, and lock the winner into `design/tokens.json` on Friday 4 Dec. The 9 Dec slice gate still comes first.

- **Five directions, one test.** You steer three in Claude Design: **A Shelf**, **B Signboard** and **C Control room**. The other two, **D** and **E**, are wildcards: Gemini (Stitch) and ChatGPT (Codex images) bring their own taste. All five draw the same four hero frames, the screens judges actually see, so you compare like with like. All five are new: nothing carries over from the old Bahi look.
- **Why this is cheap now.** Your whole look comes from one token file. `node scripts/gen-tokens.mjs` rewrites the Compose theme and the web CSS. The Android screens aren't built yet (prompt 18), so a new look costs about a day, not a rewrite.
- **What judges remember** is less the palette than six motion moments in your demo script: the bill saving itself, the one tap, the refusal, the "only 3" re-plan, the van re-ordering and the live tick. They get their own section below.
- **How to use this doc.** Run the steps in order. Every prompt is a code block you can paste as it is. Replace only text in `<angle brackets>`.

## Why the current mocks look like mocks

Your verdict covers everything: colours, personality, premium feel and layouts. So v2 starts fresh, and none of the five directions reuses Bahi. You can see six problems in `design/screens/shop/home-light.png` and in the built overview page (`docs/screens/web/overview-1440-light.png`):

1. **One beige everywhere.** The page, cards, chips and segmented control are all paper tones a few percent apart. There is no figure and ground, so nothing pops, and on a projector it turns to mush.
2. **Flat type hierarchy.** One family, two weights, sizes close together. Only the ₹ totals have any presence; headings, labels and body text compete.
3. **No signature.** Nothing is ownable: no product imagery, no graphic device, and the route map is a gridded diagram. Swap the logo and it could be any app.
4. **The slop list was over-applied.** Banning shadows, accents and gradients removed the slop, but it also removed depth and emphasis. The result is honest but lifeless.
5. **Everything has equal weight.** On the dashboard, the refusal card, 5 KPIs, map, Needs you and trace all shout at the same volume. On the phone, the request, expiry, khata and order cards share one size and style.
6. **The motion lives in notes, not in the product.** Your best ideas (morphs, count-ups, re-orders) are bullets beside the boards, and judges never read notes.

**Keep in v2:** the voice and copy (excellent), the en/hi/pa rules, the accessibility rules, the token pipeline, and the honest Synthetic and Simulated labels. These are real strengths.

## The plan at a glance

The design work takes 36 hours, Thursday morning to Friday night. All three of you are on it only on Thursday, and Parv's build work pauses for under an hour.

&#91;embedded content: design v2 plan · 6 phases, 3 gates\]

There are three gates where you stop and check: one winner on Thursday night, v2 tokens merged on Friday, and the slice green on 9 Dec.

| Person | Thursday 3 Dec | Friday 4 Dec |
| --- | --- | --- |
| Daivik (lead) | Steps 0 and 1 in the morning; directions A, B and C in Claude Design, one chat each; runs the vote at 18:00 | Refines the winner (step 6); approves the ADR |
| Amogh | Product photo shoot; wildcard D in Stitch; Nano Banana Pro moodboards and Hindi type checks; sets up a TV or projector for the vote | Checks Hindi and Punjabi on every refined screen |
| Parv | Wildcard E in Codex (45 minutes), then back to the build and the speech clips due 4 Dec | Lock step (step 7) in Claude Code; prompt 18 starts on the v2 theme |

## Step 0: set up the tools (Thursday, 30 minutes)

Most of your stack is already set up in `CLAUDE.md` and `.mcp.json`. Two things are new since your last design session: Claude Design now works inside normal Claude chats and in Claude Code, and Motion has an official AI kit.

| Tool | Where it's used | Notes |
| --- | --- | --- |
| Claude Design (Claude chats; `/design` and `/design-sync` in Claude Code) | Step 3: directions A to C. Step 6: refining the winner. Step 7: hand-off and `/design-sync` | The standalone claude.ai/design site closes on 14 Dec, so work in normal chats or Claude Code. Usage counts toward your plan limits |
| Claude Code in your clone | Step 1: context pack. Step 7: lock. Step 8: build and polish | Impeccable (`critique`, `audit`, `polish`, `animate`, `live` and 18 more), the Motion skill and MCP, `m3-expressive-compose`, Playwright and mobile-mcp, taste-skill for the pitch page |
| Stitch (Google AI Pro) | Step 4: wildcard D | Up to five connected screens; exports DESIGN.md; has an MCP server for Claude Code. If Stitch won't open on your account, run the same prompt in the Gemini app's Canvas |
| Nano Banana Pro (Gemini app, Create images) | Step 4: moodboards, and fixing Hindi in wildcard E's images | The best of these tools at legible text inside images |
| Gemini app (newest Pro model) and Antigravity CLI | Step 5: one seat on the AI panel. Steps 6 and 8: Gemini half of your `second-opinion` skill | Judges the directions blind |
| Codex app and ChatGPT images (ChatGPT Plus) | Step 4: wildcard E | Codex makes images with gpt-image-1.5 and has an in-app browser where you can comment on a page |
| ChatGPT and Codex CLI (ChatGPT Plus) | Step 5: one seat on the AI panel. Steps 6 and 8: Codex half of your `second-opinion` skill | A second, independent critic |

Install once, from the repo root:

```bash
npx impeccable install
npx motion-ai
npx skills add https://github.com/Leonxlnx/taste-skill --skill "design-taste-frontend"
npx skills add https://github.com/Leonxlnx/taste-skill --skill "imagegen-frontend-mobile"
npx skills add https://github.com/Leonxlnx/taste-skill --skill "imagegen-frontend-web"
```

Then type `/impeccable` and `/motion` once in Claude Code to check both load. If an `imagegen-*` install says the skill has moved, copy its SKILL.md from the taste-skill README and paste it into ChatGPT instead.

**Product images:** no photo shoot. For the mock-ups, use placeholder pack images: use real pack images from the web or AI-generated ones (ChatGPT or Nano Banana Pro), whichever looks most professional. Cut them out cleanly on white so they look consistent.

## Step 1: build the context pack (Claude Code, 20 minutes)

One Claude Code session turns the repo into what every other tool needs: a one-page brief, the exact content for the hero frames, and the screens you're moving away from. Run it in plan mode, in your clone.

```text
Read AGENTS.md (sections 1, 5 and 6), design/brand/BRAND.md (sections 1, 2, 5, 6 and 8), design/DESIGN.md, docs/PRD.md section 1, docs/DEMO_SCRIPT.md (the 3-minute demo), playbook/CRITERIA.md section C, and design/screens/{shop,delivery,dashboard}/DESIGN.md.

We are redoing the visual design (design v2). The team does not like the current mock-ups: they read as flat, beige on beige, with weak hierarchy and no signature. Do not change any app code in this session.

Create design/v2/ with:
1. BRIEF.md, one page, at most 450 words: the product in 3 lines; the 6 personas in one line each; the devices (S24 at the counter in daylight, mirrored by scrcpy to a projector; the dashboard on a laptop and a projector); the 5 demo moments in CRITERIA.md section C; the rules we keep (voice and tone, en/hi/pa, Latin digits, tabular money, 48 dp targets, 16 sp body in the shop app, 14 sp minimum in hi/pa, status = icon + words, one primary action per screen, Synthetic and Simulated labels, light and dark); and the AI-slop list in AGENTS.md section 6.
2. HERO.md: the exact content of four frames that every direction will draw, using only seed data and strings that already exist (design/screens/*/src/strings.js, backend/app/seed/). For each frame give the size, every visible string in English and Hindi, every number, and the state shown:
   - F1 Shop app, Counter, 412 x 915: Rs 30 arrived by UPI, two bills fit, the one-tap question "Surf Excel Rs 10 or Rs 20?".
   - F2 Shop app, Requests, 412 x 915: Sharma is asked to return 9 Horlicks 500 g for a credit note of Rs 2,160, with Yes, return / Only some / Not now.
   - F3 Dashboard, Overview during an agent run, 1440 x 900: the refusal card for Bread lot 0712, the KPI strip, the plan after Bansal said "only 3" (Sharma's 9 Horlicks go 3 to Bansal and 6 to School Road), the trace, the route map.
   - F4 Delivery app, live re-plan, 412 x 915: Sharma pick-up 5 to 9, School Road drop 2 to 6, marked as changed.
3. DISLIKES.md: what is wrong with the current look, in plain words. Look at design/screens/shop/home-light.png, design/screens/shop/counter-outcomes-light.png, design/screens/dashboard/overview-light.png and docs/screens/web/overview-1440-light.png and say specifically what makes them look like mock-ups.
4. Copy those 4 PNGs into design/v2/anti-refs/ so we can attach them in other tools.

Write plain Markdown with no em dashes. Use the rupee sign in the files. Commit on a new branch p11b-design-v2 and push. At the end, print BRIEF.md and HERO.md so I can copy them.
```

If HERO.md comes back different from the content in the master brief below (for example a different Horlicks date in the seed), HERO.md wins: update the brief before you paste it anywhere.

## Step 2: the master brief (paste into every tool)

Paste this at the start of every generation, in every tool, so all five directions answer the same question. With it, attach the four PNGs from `design/v2/anti-refs/` and `design/brand/logo/mark.svg`.

```text
You are designing Stockbridge, a real product, for Team Terra's entry in the Tech4Bharat GAVS Hackathon 2026 (finale 27 Dec, live on a Samsung Galaxy S24 and a projector). Design for the judges' first 10 seconds and for a kirana owner's tenth week of use.

WHAT IT IS
An AI agent that moves stock between kirana shops on one distributor's route before it expires. An old phone at the shop counter hears the customer's order ("bhaiya teen Parle-G ek Surf dena"). The UPI payment amount is the checksum: the bill saves itself, or asks one tap. The agent sees every shop's stock by batch and expiry. It refuses moves that would only shift the loss, plans the rest with an optimiser, asks both owners on their phones, re-plans when someone says "only 3", drafts the paperwork, and sends the route to the van.

THREE SURFACES, ONE FAMILY
1. Shop app (Android, Jetpack Compose, Material 3 Expressive). A kirana owner in Patiala who reads numbers well and text slowly. Hindi and Punjabi, code-mixed with English product names. A counter phone, often in daylight.
2. Delivery app (Android). A driver outdoors, low literacy, big targets (64 dp main action).
3. Distributor dashboard (web: Next.js, Tailwind, shadcn/ui, Motion). A laptop, shown on a projector in the demo.

DRAW EXACTLY THESE FOUR FRAMES, WITH THIS REAL CONTENT
F1 Shop app, Counter, 412 x 915, Hindi UI. Shop: शर्मा जनरल स्टोर. Mic on: "सुन रहा है · आवाज़ रखी नहीं जाती". Heard: "एक सर्फ़, एक गुड डे दे दो". UPI via Google Pay: ₹30. Two bills fit, so a sheet asks: "₹30 मिले" and "सर्फ़ एक्सेल ₹10 वाला या ₹20 वाला?". Two equal answers: "₹10 (साथ में गुड डे ₹20 वाला)" and "₹20 (साथ में गुड डे ₹10 वाला)". Small line: "₹30 दो तरह से बनता है। अंदाज़े से बिल नहीं बनाते।" Text link: "बाद में".
F2 Shop app, Requests inbox, 412 x 915, Hindi UI. Top request: "9 हॉर्लिक्स 500 ग्राम 17 जनवरी को एक्सपायर, यहाँ शायद न बिकें। मंगलवार की गाड़ी से वापस भेजें? ₹2,160 का क्रेडिट नोट।" Buttons: "हाँ, भेजें" (the one primary), "कुछ ही भेजें", "अभी नहीं". One more request below it.
F3 Dashboard, Overview, 1440 x 900, English, during an agent run. Gupta Distributors (synthetic) · Patiala Route 4. Refusal: "Refused: 2 days left, would expire on the next shelf. Brand claim drafted." Bread 400 g, lot 0712 at Sharma General Store, 8 units, claim ₹272. KPIs: Stock at risk ₹5,018 (5 lots); Moving this week 41 units; Expiry avoided ₹3,122; Waiting for owners 1; Stock-outs flagged 2. The plan after a re-plan: 9 Horlicks 500 g from Sharma General Store go 3 to Bansal Kirana (the owner said "only 3") and 6 to School Road Store (was 2). Trace, newest first: Re-plan ("Bansal said only 3. School Road can sell 4 more. Not asking Sharma again."), Ask, Plan, Refuse, Detect. A route map of 8 shops around Patiala with the godown at Sanauri Adda. A visible "Synthetic" tag.
F4 Delivery app, Route, 412 x 915, Hindi UI. 6 stops in order. Stop 1 Sharma General Store: pick up 9 Horlicks 500 g (was 5). School Road Store: drop 6 (was 2), marked "बदला" (changed). Bansal Kirana: drop 3. Main action "पहुँच गया" (I have arrived). The driver never sees prices.

ALSO DELIVER
- A style sheet frame: palette with hex for light and dark; type scale with the Hindi and Punjabi faces; buttons (primary, secondary, text); chip; card; status (success, warning, danger, info, always icon + words); the "Synthetic" tag.
- F3 again in the other theme (dark if you designed light, light if you designed dark).
- For each of these 5 moments, one frame or a short note on how it moves: (1) a spoken sale becomes a saved bill when the UPI amount matches; (2) the one-tap answer; (3) the refusal card arriving; (4) "only 3" re-plans the flow from Sharma; (5) the van's stop list re-orders live.

KEEP
Voice of a trusted munim: polite, exact numbers, simple words. Latin digits in every language; money in tabular figures (₹2,160). Body text 16 sp in the shop app; Hindi and Punjabi never below 14 sp, line height 1.5. 48 dp touch targets. One filled primary button per screen. Status = icon + words, never colour alone. Contrast AA at least, body text aiming for 7:1. Every font must be on Google Fonts and cover Latin, Devanagari and Gurmukhi.

BANNED (the team's explicit feedback)
Coloured accent bars on cards; glow or gradient highlights; purple or blue gradients; pill rows of tags as decoration; uppercase eyebrow labels; numbered circles and tick bubbles as decoration; emoji as icons; generic 3-card feature rows; lorem ipsum; placeholder avatars; em dashes in UI copy; costume India (rangoli, tricolour, truck art).

WHAT WE DISLIKED IN OUR CURRENT MOCKS (attached)
Beige on beige with no figure and ground; flat type hierarchy; nothing ownable or memorable; every card the same weight; the layouts read as wireframes, not a shipped product; it doesn't feel premium. Do not iterate on them, and don't reuse their cream paper, ink blue or ledger idea. Start fresh.

THE BAR
It should look like a product a funded Indian startup shipped in 2026: confident type, real depth, one memorable signature, and motion that explains the agent's work. The beauty has to survive Hindi.
```

## Step 3: three directions in Claude Design (Daivik, Thursday 10:00 to 15:00)

Three deliberately different answers: bright and product-first (A), loud daylight (B) and precise instrument (C). Between them they cover the real choices in front of you.

**How to run it**

1. Open a **new Claude chat for each direction**, so the three don't drift toward each other.
2. Send the master brief, then the direction block, in one message. Attach the anti-ref PNGs and the logo. Ask for it as a design on the canvas.
3. Give each direction **at most 3 follow-ups** before the vote. Good ones:
   - "Make the hierarchy twice as obvious. On each frame, what should I see first, second and third?"
   - "Show F3 at 50 % size and fix anything that becomes unreadable from across a room."
   - "Remove anything decorative that doesn't carry meaning."
4. Export F1 to F4 and the style sheet as PNGs into `design/v2/directions/<A|B|C>/`. Keep each chat; the winner's chat is where step 6 happens.

**Direction A: Shelf**

```text
DIRECTION A: "Shelf". Bright, premium and product-first: the stock itself is the hero.
Idea: the whole product is about packs on shelves (Horlicks, Parle-G, Surf Excel) and moving them before they expire, so show them. Crisp white space, real product photos, soft natural light, and the calm confidence of a top Indian consumer app. Nothing beige, nothing ledger-like.
- Figure and ground: white cards on a cool, very light grey page (#F4F5F7), with soft, short, real shadows under product cards and floating sheets.
- Palette anchors (adjust for contrast): near-black #111418 for text and for the one filled primary button (premium, and it never looks like "already done"); slate #5B6470 for secondary text; emerald #0E7A5A for success; turmeric #E59B1A for "expiring soon"; brick #C2410C for danger. One accent at a time.
- Type: Mukta and Mukta Mahee (one design across Latin, Devanagari and Gurmukhi), SemiBold for headings. Tabular figures for money if the family has them; otherwise set numbers in Noto Sans. Big, confident sizes: totals at 56 to 72 sp.
- Product photos: use clean cut-out pack images on white as placeholders (generic AI-generated packs, or web images for the mock-ups only).
- Signature device: the freshness ring. A thin ring around each pack shot shows days left before expiry against days of stock: full and calm when it will sell in time, short and turmeric when it won't. It works on the phone, in the route twin and in the plan.
- Signature moment: when the agent moves stock, the pack shot itself travels. On the dashboard it slides along the route from Sharma's shelf and splits 3 to Bansal and 6 to School Road after "only 3".
- Dashboard: bright and airy; a light map with soft land and white roads; shops as small shelf markers; the plan as product chips travelling along the routes.
- Avoid: grocery-delivery cliches (no green-and-yellow, no carts everywhere, no discount stickers), stock photos of people, more than one or two photos per screen.
Make all four frames, the style sheet, F3 in dark, and the five moments. Then tell me in 5 bullets what makes this direction work and what its biggest risk is.
```

**Direction B: Signboard**

```text
DIRECTION B: "Signboard". A Patiala bazaar in the midday sun.
Idea: the painted shop signboard and the station departure board. Huge numbers, solid colour blocks, black and white with one hot colour. Built for the counter in daylight and for a projector across a room. Loud, confident, legible from 3 metres.
- Palette anchors: near-black #121212, white #FFFFFF, marigold #FFB81C as the one hot colour (black text on it), signboard green #0B6B47 for success, brick red #B3261E for danger. Dark mode: black boards with white and marigold.
- State is a surface: the counter screen turns marigold while a question waits, and green for 600 ms when a bill saves, then settles. Cards are solid blocks, not outlines.
- Type: Anek (Anek Latin, Anek Devanagari, Anek Gurmukhi), using its width axis: condensed and heavy for amounts (₹30 can be 96 sp), normal width for text. Amounts are the hero of every screen.
- Shapes: small radius (4 to 8 dp), 2 dp black rules, big flat blocks. Icons: Material Symbols Sharp, filled.
- Signature device: the price board. Totals and counts change like a flip board: each digit flips to its new value, fast, with no bounce.
- Dashboard: the route as a transit-map diagram (lines at 45 and 90 degrees, shops as stations, the godown as the terminus), the plan as coloured lines along it, and the KPIs as one big black board across the top.
- Avoid: looking like a payments or grocery app (no green-and-yellow UPI cliches), clutter, more than one hot colour. Don't make everything shout: the hot colour marks only what needs the owner now.
Make all four frames, the style sheet, F3 in dark, and the five moments. Then tell me in 5 bullets what makes this direction work and what its biggest risk is.
```

**Direction C: Control room**

```text
DIRECTION C: "Control room". The agent is a precise instrument you can watch at work.
Idea: mission control for one route. Calm, exact, data-forward, quietly premium (think Linear, Vercel, a flight tracker). The agent's work is the show: the trace writes itself, plan lines draw between shops, numbers tick.
- Dashboard in dark graphite: page #0E1116, panels #161B22, rules #262D36, text #E6EDF3, secondary text #8B949E. One signal colour for "the agent is acting / your action": mint #2BD9A0 or amber #FFB020 (pick one; show both in the style sheet). Red only for danger.
- The phone apps are light, because owners work in daylight: white, graphite text, the same signal colour as the primary, and the same type and numerals as the dashboard, so all three feel like one system.
- Type: Noto Sans, Noto Sans Devanagari and Noto Sans Gurmukhi for text; Noto Sans Mono for every number, timestamp and lot id. Tight, small, well-aligned dashboard type; big type only for the few numbers that matter.
- Signature device: the live trace. A vertical timeline where each agent step arrives with a timestamp and a one-line reason. The current step is the only moving thing on screen.
- Signature moment: on "only 3", the plan lines between shops re-draw on the map (Bansal's line thins from 7 to 3, School Road's grows from 2 to 6), the counts roll, and the trace adds "Not asking Sharma again".
- No glows, no neon, no gradients, no AI sparkles. Depth comes from surface steps and 1 px rules.
- Dark UIs can wash out on a projector, so the light version of F3 must be just as good.
Make all four frames, the style sheet, F3 in light, and the five moments. Then tell me in 5 bullets what makes this direction work and what its biggest risk is.
```

## Step 4: two wildcards and the moodboards (Amogh and Parv, Thursday)

The wildcards exist to surprise you. Each gets the same brief and frames, a seed idea it may drop, and a list of what's already taken so it goes somewhere new.

**Wildcard D: Stitch with Gemini (Amogh)**

In Stitch, start a new project, pick the strongest model mode, attach the anti-ref PNGs and paste this. Then allow at most 2 follow-ups ("stronger hierarchy", "show F3 in dark"). Export the PNGs and the DESIGN.md into `design/v2/directions/D/`.

```text
<paste the master brief>

WILDCARD D. This is your best Material 3 Expressive work. Three directions already exist: a bright product-first "Shelf", a black-and-marigold signboard, and a dark mission-control dashboard. Do something clearly different from all three.
A starting idea you may drop if you find a better one: "Mitti". Warm, tactile and modern: clay and terracotta with deep olive and cream, big rounded containers, M3 Expressive shape morphing, springy selection (never on money), and chunky, friendly type (for example Baloo 2 and Baloo Paaji 2 if they cover Latin, Devanagari and Gurmukhi; otherwise Noto Sans).
Generate F1, F2, F3 and F4 as connected screens in one project, then the style sheet. Export DESIGN.md when you are done.
```

**Wildcard E: Codex or ChatGPT images (Parv, 45 minutes)**

In the Codex app (or a ChatGPT chat), paste the SKILL.md of taste-skill's `imagegen-frontend-mobile` first, then this. Use `imagegen-frontend-web` for F3. Save the images to `design/v2/directions/E/`.

```text
<paste the master brief>

WILDCARD E. Make polished UI comps as images, one image per frame, at the frame sizes. Three directions already exist (a bright product-first shelf, a black-and-marigold signboard, a dark mission control). Do something clearly different.
A starting idea you may drop: "Akhbaar", editorial. Newsprint white, strong serif headlines (Tiro Devanagari Hindi and Tiro Gurmukhi with their Latin, if they cover all three scripts), one ink colour plus one red, and data-journalism charts on the dashboard like a great financial newspaper. Generous white space on the phone.
Spell the Hindi text in the images exactly as given. After the images, list the palette (hex), the fonts and the type scale you used, so we can rebuild it.
```

Image models often misspell Devanagari and Gurmukhi. Check every word. If ChatGPT garbles the Hindi frames, regenerate just those with Nano Banana Pro, which handles text in images best.

**Moodboards (Amogh, optional, 20 minutes)**

A moodboard per direction helps the team feel the vibe before judging pixels. It is also the fastest way to see whether a style still looks good in Hindi. In the Gemini app, choose Create images and paste:

```text
Make a moodboard for the visual direction "<name>" of an Android app for kirana shop owners in Patiala: <one-line idea from the direction>. A 3 x 3 grid: a real-looking photo of a Patiala kirana counter in daylight with an Android phone on a stand; the type in English and Hindi set large ("₹2,160 का क्रेडिट नोट"); the palette as paint chips with hex codes; one material or texture; one UI detail (a button and a status chip); one object from Indian street life that inspired it. No real brand logos, no faces.
```

## Step 5: pick the winner (all three, Thursday 18:00, 1 hour)

Score at real size, alone first, then let three AI critics argue, then decide in 15 minutes. One direction wins outright; it may take at most two details from the others.

1. **Blind the set.** Put each direction's five PNGs (F1 to F4 and the style sheet) in folders A to E. Rename D and E so nobody knows which tool made what.
2. **Real-size test (20 min).** Open F1, F2 and F4 full screen on the S24 at arm's length, next to a window. Put F3 on a TV or projector and look from 4 to 5 m away.
3. **Silent scores.** Each of you fills in the rubric alone, 1 to 5 per line.
4. **AI panel.** Run the prompt below in Gemini, ChatGPT and Claude, or through your `second-opinion` skill so the answers land in `docs/reviews/`.
5. **Decide.** The highest weighted total wins. On a tie, the higher "real product" score wins. Write the decision and the two borrowed details in `docs/DECISIONS.md`.

| Criterion | Weight | What a 5 looks like |
| --- | --- | --- |
| Real product | 25 | You'd believe a funded startup shipped it this year |
| Judge legibility | 20 | F3 reads from 5 m; you know where to look on each frame within 3 seconds |
| Counter use | 15 | The owner gets F1 at arm's length in daylight and answers with one thumb |
| Shows the agent's work | 15 | Refusal, plan, re-plan and approvals are visible, and a little dramatic |
| Distinctive | 10 | Nobody mistakes it for a payments or grocery app; a judge could describe it the next day |
| Hindi and Punjabi | 10 | The Hindi frames are as beautiful as the English |
| Buildable by 9 Dec | 5 | Maps cleanly onto Compose M3 Expressive and Tailwind + shadcn/ui with tokens |

**The AI panel prompt** (attach the 25 PNGs, labelled A to E):

```text
You are a panel of three people judging a hackathon live demo:
1. a senior product designer from a top Indian consumer startup;
2. a technical judge who scores architecture and the quality of AI;
3. Mr Sharma, 52, who owns a kirana in Patiala, reads Hindi slowly and will use the counter app every day.

Attached are five visual directions (A to E) for the same product. Each shows the same four frames and a style sheet.
<paste WHAT IT IS and THREE SURFACES from the master brief>

For each direction:
- Score 1 to 5 on: real-product feel; legibility on a projector from 5 m and on a phone at arm's length in daylight; how well it shows the agent's work (refusal, plan, re-plan, approvals); distinctiveness; how good the Hindi looks; how buildable it is in Jetpack Compose Material 3 Expressive and Tailwind + shadcn/ui in 5 days.
- Name the single best detail worth stealing, and the one thing a judge would remember.
- Name the one problem that would hurt it most in front of judges.
Then rank the five, say which one you would ship, and name two changes that would make it clearly better. Be blunt, and disagree with each other where you would.
```

## Step 6: refine the winner (Daivik, Friday morning)

Grow the winning four frames into the full v2 system, starting with the demo-path screens, in the winner's own Claude Design chat. If the winner came from Stitch or ChatGPT, start a new Claude chat and attach its PNGs (and Stitch's DESIGN.md) as the reference to rebuild from. Claude Design is your source of truth either way, because its hand-off goes straight into Claude Code.

```text
We picked this direction for Stockbridge v2.
Details to borrow from the other directions: <detail 1, from X>; <detail 2, from Y>.
Fixes from our review: <top 3 fixes from the AI panel and the team>.

Turn it into the full system, demo path first:
1. Design system: tokens for light and dark (every colour role the apps use, status containers, 6 chart colours; type scale with the Hindi and Punjabi faces and the shop-app body at 16 sp; shape scale; spacing; elevation; motion springs) and components (buttons; the Auto/Manual segmented control; bill line; answer card; request card; status chip; Synthetic and Simulated tags; KPI; refusal card; plan flow; trace step; stop row; bottom nav; sheet; empty, loading and error states).
2. Screens in light and dark, in this order:
   Shop: Counter (listening, saved, one-tap question, doesn't add up); Requests (give, take, only some, approved); Home.
   Delivery: Today, Route, Stop pick-up, Stop drop with the owner's confirm, Live change.
   Dashboard at 1440 and 390: Overview, Agent run (live and done), Route twin, Documents, Impact and evals.
   Hindi for every phone screen; Punjabi for Counter and Requests.
3. Motion storyboard: for each of our 6 signature moments (sale saved, one tap, refusal, only-3 re-plan, van re-order, live tick), 3 to 5 key frames with timings, the spring, and the reduced-motion fallback. Make Counter and the re-plan clickable prototypes.
4. Check and fix: 200 % font size on Counter and Requests; contrast for every text pair; 48 dp targets (64 dp for the delivery main action); one primary button per screen.
Then prepare the hand-off to Claude Code.
```

Then review on the canvas: comment on elements, use the spacing and colour sliders, and edit text directly. Keep it to **two review rounds**. Before the hand-off, run the `second-opinion` skill on the exported demo-path PNGs with one question: "What would a judge notice first that looks unfinished?"

## Step 7: lock it into the repo (Parv, Friday afternoon)

The lock step makes v2 the single source of truth in `design/tokens.json`, so every later build prompt inherits it without anyone thinking about design. Paste the Claude Design hand-off instruction into Claude Code (plan mode, in the clone), then this:

```text
Branch p11b-design-v2 (created in step 1).
Input: the Claude Design hand-off bundle for Stockbridge v2 (above), design/v2/, docs/DECISIONS.md.
Goal: make v2 the single source of truth. Change tokens, fonts and docs only, not feature code.

1. Tokens: update design/tokens.json to v2 (colours light and dark, type families and scale, shapes, elevation, motion). Keep the names and structure that scripts/gen-tokens.mjs expects; add new names only where v2 needs them. Run node scripts/gen-tokens.mjs, fix any contrast failure it reports, then run it with --check.
2. Fonts: load the v2 faces in web/src/app/layout.tsx with next/font (Indic faces by unicode-range, not preloaded). In design/DESIGN.md, list the Android font files prompt 18 must bundle (families, weights, subsets).
3. Docs: add a v2 section at the top of design/brand/BRAND.md (the direction, why it won, palette, type, signature device, motion personality), keeping Bahi below it as history. Rewrite design/DESIGN.md and design/COMPONENTS.md for v2. Write design/specs/<surface>/<screen>.md for every demo-path screen: layout grid, components, tokens, string keys, states, and the motion spec (spring names, shared elements, reduced-motion fallback).
4. Rules: add an ADR to docs/DECISIONS.md, "Design v2 replaces Bahi", including any change to AGENTS.md section 6 (for example: soft elevation allowed on floating surfaces; the signature device allowed). Change AGENTS.md only after Daivik approves the ADR in the PR.
5. Check: run the web app and take Playwright screenshots of /login, Overview and Route twin at 1440 and 390, light and dark, into docs/screens/web/v2/. Run npx impeccable detect on web/src and fix what it flags.
6. Run /design-sync so Claude Design keeps the v2 system for later screens.

Get a second opinion on the PR with the second-opinion skill. Add the PROGRESS.md entry, commit, push and open the PR with before and after screenshots.
```

Because the dashboard shell (prompt 27) already reads every colour, radius and spring from the generated tokens, it should re-skin from this step alone. Anything that doesn't is a hard-coded value to fix.

## Step 8: build it well (5 to 12 Dec)

Don't write new build prompts. Append one addendum to the end of each existing UI prompt (18 to 30), and run one final polish pass on 10 and 11 Dec.

**Web addendum** (append to prompts 27 to 30):

```text
DESIGN V2 ADDENDUM (web)
- Build from design/specs/dashboard/<screen>.md and the v2 tokens only. Restyle shadcn/ui primitives through the tokens; no raw hex, px or durations.
- Motion: use the /motion skill and the Motion MCP (motion/react), with springs from web/src/styles/motion.ts. Implement this screen's signature moment exactly as its storyboard: <moment>. Layout animations for re-sorts, AnimatePresence for trace steps, number transitions that never overshoot on money, and fades under useReducedMotion.
- Once it works: run /impeccable live on the running page to try variants of <the hero element>, then /impeccable polish and /impeccable audit. Fix every P0 and P1.
- Attach Playwright screenshots at 1440 and 390, light and dark, and once in Hindi, beside the spec frame in the PR.
```

**Android addendum** (append to prompts 18 to 26):

```text
DESIGN V2 ADDENDUM (Android)
- Build from design/specs/<shop|delivery>/<screen>.md with the v2 StockbridgeTheme and M3 Expressive components. Use the m3-expressive-compose skill for API correctness.
- Motion: MotionScheme springs from the theme; shape morph for selection (Auto/Manual, the answer cards); item placement animation when lists re-order; a shared element from the request card to its detail and from the tapped answer to the saved bill; a haptic on confirm. Money never bounces; reduced motion becomes short fades.
- This screen's signature moment: <moment>. Match the storyboard timings.
- Verify on the S24 with mobile-mcp: screenshots in light and dark, in Hindi, at 200 % font size, and once next to a window in daylight. Attach them beside the spec frame.
```

**Final polish pass** (run once per surface on 10 and 11 Dec, before the 12 Dec freeze):

```text
Final design pass on <shop app | delivery app | dashboard>. Do not add features.
1. Run /impeccable critique on every demo-path screen, using screenshots from the S24 and the deployed dashboard. Rank the 10 biggest problems for a judge watching on a projector.
2. Run the second-opinion skill on the same screenshots: "Rank the 10 biggest visual problems for a judge watching a live demo on a projector and a phone mirrored by scrcpy."
3. Fix the top 10 with /impeccable polish, typeset and layout, and /impeccable animate where the spec calls for motion. Run /impeccable harden for long Hindi and Punjabi strings and for empty, loading and error states.
4. Run the 3-minute demo script once on the real devices and record it with scrcpy. Watch it at normal speed and note every frame where motion stutters, a number jumps or text can't be read. Fix those.
5. Add the PROGRESS.md entry, commit, and open a PR with before and after screenshots.
```

For the pitch page, the OG image and the deck, use taste-skill (`design-taste-frontend`) on top of the v2 tokens. Its own rules say it's built for landing pages and portfolios, not dashboards or multi-step product UI, so keep Impeccable for the app screens.

## The six motion moments judges will remember

Judges form their bias in these six moments, so design them first and polish them last. Each one already has a timestamp in `docs/DEMO_SCRIPT.md`. The winning direction decides how each one feels (stamp, flip or settle); this table fixes what each one has to show.

| # | Moment (demo time) | What moves | Why it matters |
| --- | --- | --- | --- |
| 1 | Sale saved (0:20) | Items land as chips while they're heard. When the UPI amount arrives, the total counts up to ₹50 and locks; the bill seals, with a haptic | Shows payment-as-checksum, your T4 innovation, in one glance |
| 2 | One tap (0:38) | The question sheet rises with two big answers. The tapped answer morphs into the saved bill line and the other fades | Proves "never saves on a guess" (A5, C-2) |
| 3 | Refusal (1:10) | The refusal card arrives with no bounce; the bread lot on the map and twin takes the refused mark; the Documents count goes up by one | The agent's judgement, not just its speed (C-3) |
| 4 | Only 3, re-plan (1:58) | Plan lines from Sharma re-draw: Bansal's thins from 7 to 3, School Road's grows from 2 to 6, counts roll, and the trace adds "Not asking Sharma again" | The wow moment: memory and re-planning in under a second (A4, C-4) |
| 5 | Van re-order (2:22) | The stop list re-orders with a layout animation, the old count is struck, the new count rolls in, and the pin rings once | One system across three devices (C-5) |
| 6 | Live tick (0:30) | When the counter saves a sale, Sharma's selling-rate cell on the dashboard ticks and the Live line flashes once | Real-time architecture you can see (T1) |

**Rules for all six:** motion explains a change; nothing loops at rest; money and errors never bounce; UI responses take at most 400 ms and story moments (4 and 5) about 900 ms; reduced motion becomes fades.

**One idea any direction can use for moment 1: the tarazu.** Show the items heard on one pan of a shop scale and the UPI amount on the other. When they match, the beam levels and the bill saves; when two bills fit, it wobbles and asks. Every kirana owner has a scale, so it explains the checksum without words.

## Traps to avoid

- **Letting design eat the slice.** Stop design work on Friday night, finished or not. A green slice on 9 Dec beats any pixel.
- **Comparing different screens.** If one direction draws an extra screen, ignore it in the vote.
- **Judging thumbnails.** Phone frames go on the S24; F3 goes on a projector. Dark dashboards often wash out on venue projectors, so check C (and any dark winner) in light too.
- **Judging only the English.** Devanagari breaks many pretty Latin designs. Score the Hindi frames.
- **Blending two winners 50/50.** You get the weaknesses of both. Pick one and borrow at most two details.
- **Endless regeneration.** Three follow-ups per direction before the vote, two review rounds after. Claude Design usage counts toward your plan limits.
- **Using the standalone site.** claude.ai/design closes on 14 Dec, in the middle of your build. Work in Claude chats and Claude Code.
- **Misspelt Hindi in images.** Check every word an image model writes.
- **Invented numbers.** Every number in every frame comes from the seed and carries the Synthetic tag.

## Decisions so far (3 Dec)

- The team dislikes all four things about the old mocks: the colours, the lack of personality, the lack of premium feel, and the wireframe layouts.
- All five directions are new. Bahi is retired as a look; its voice, language and accessibility rules stay.
- The Thursday plan stands: all three of you on design, the vote at 18:00, the lock on Friday.
- You run the generation yourselves, starting with step 0.
- Still to arrange: a TV or projector for the 18:00 vote. If you don't have one, cast F3 to the biggest screen you have and view it from 4 to 5 m.

## Sources

- [Claude Design](https://claude.com/design): where it runs, `/design` and `/design-sync`, the 14 Dec date for the standalone site, exports and hand-off
- [Introducing Claude Design](https://www.anthropic.com/news/claude-design-anthropic-labs): hand-off bundle to Claude Code, design systems built from your codebase
- [Impeccable](https://impeccable.style/llms.txt): the full command list, live mode, `npx impeccable detect`
- [taste-skill](https://github.com/leonxlnx/taste-skill): install names, image-generation skills; [its skill page](https://open-design.ai/skills/design-taste-frontend/) states the landing-page scope
- [Motion AI Kit](https://motion.dev/docs/ai-kit): the `/motion` skill and MCP via `npx motion-ai`
- [Stitch "vibe design" update](https://blog.google/innovation-and-ai/models-and-research/google-labs/stitch-ai-ui-design/) and [DESIGN.md](https://blog.google/innovation-and-ai/models-and-research/google-labs/stitch-design-md/)
- [Nano Banana Pro](https://blog.google/technology/ai/nano-banana-pro/): text in images in many languages
- [Codex for (almost) everything](https://openai.com/index/codex-for-almost-everything/): image generation with gpt-image-1.5 and the in-app browser
- Your repo: `AGENTS.md`, `design/brand/BRAND.md`, `design/DESIGN.md`, `docs/DEMO_SCRIPT.md`, `docs/PRD.md`, `playbook/CRITERIA.md`, `PROGRESS.md`
