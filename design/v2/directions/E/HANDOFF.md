# Wildcard E: hand-off for Parv (Step 4, about 45 minutes)

Claude Code can't reach ChatGPT image generation, so this one is yours. Everything you need is below.

## 1. Get the skill text
You need these two skills:
- `imagegen-frontend-mobile` for F1, F2, F4 and the style sheet;
- `imagegen-frontend-web` for F3 light and F3 dark.

They are git-ignored, so install them once, from the repo root:
```
npx skills add https://github.com/Leonxlnx/imagegen-skills --skill imagegen-frontend-mobile
npx skills add https://github.com/Leonxlnx/imagegen-skills --skill imagegen-frontend-web
```
Then open `.claude/skills/imagegen-frontend-mobile/SKILL.md` (and the web one later).

## 2. Run it
1. Open the Codex app or a new ChatGPT chat with image generation.
2. Paste the whole `imagegen-frontend-mobile` SKILL.md as the first message.
3. Paste the prompt in section 3 as the second message.
4. Attach the 4 PNGs in `design/v2/anti-refs/` and `design/brand/logo/mark.svg` (as a PNG if SVG is refused).
5. For F3: paste the `imagegen-frontend-web` SKILL.md first, then ask for "F3 light and F3 dark, 1440 x 900" in the same chat.
6. Check every Hindi word against `design/v2/HERO.md`. Regenerate any garbled frame with Nano Banana Pro in the Gemini app, signed in as daivikchawla001@gmail.com.

## 3. The prompt (paste unchanged)
```text

You are designing Stockbridge, a real product, for Team Terra's entry in the Tech4Bharat GAVS Hackathon 2026 (finale 27 Dec, live on a Samsung Galaxy S24 and a projector). Design for the judges' first 10 seconds and for a kirana owner's tenth week of use.

WHAT IT IS
An AI agent that moves stock between kirana shops on one distributor's route before it expires. An old phone at the shop counter hears the customer's order ("bhaiya teen Parle-G ek Surf dena"). The UPI payment amount is the checksum: the bill saves itself, or asks one tap. The agent sees every shop's stock by batch and expiry. It refuses moves that would only shift the loss, plans the rest with an optimiser, asks both owners on their phones, re-plans when someone says "only 3", drafts the paperwork, and sends the route to the van.

THREE SURFACES, ONE FAMILY
1. Shop app (Android, Jetpack Compose, Material 3 Expressive). A kirana owner in Patiala who reads numbers well and text slowly. Hindi and Punjabi, code-mixed with English product names. A counter phone, often in daylight.
2. Delivery app (Android). A driver outdoors, low literacy, big targets (64 dp main action).
3. Distributor dashboard (web: Next.js, Tailwind, shadcn/ui, Motion). A laptop, shown on a projector in the demo.

DRAW EXACTLY THESE FOUR FRAMES, WITH THIS REAL CONTENT
F1 Shop app, Counter, 412 x 915, Hindi UI. Shop: शर्मा जनरल स्टोर (optional on this screen). Auto mode on (ऑटो · मैनुअल). Mic on: "सुन रहा है" with "सामान बोलिए। आवाज़ रखी नहीं जाती।". Heard: "एक सर्फ़, एक गुड डे दे दो", shown as two lines, 1× सर्फ़ एक्सेल and 1× गुड डे, each "₹10 या ₹20?". UPI via Google Pay: ₹30. Two bills fit, so a sheet asks: "₹30 मिले" and "सर्फ़ एक्सेल ₹10 वाला या ₹20 वाला?". Two equal answers: "₹10 (साथ में गुड डे ₹20 वाला)" and "₹20 (साथ में गुड डे ₹10 वाला)". Small line: "₹30 दो तरह से बनता है। अंदाज़े से बिल नहीं बनाते।" Text link: "बाद में". Nav: होम · काउंटर · अनुरोध (badge 2) · स्टॉक · बिल.
F2 Shop app, Requests inbox, 412 x 915, Hindi UI. Title "अनुरोध", sub-line "गुप्ता डिस्ट्रीब्यूटर्स से". Top request (वापसी, expiry tag 17 जनवरी): "9 हॉर्लिक्स 500 ग्राम 17 जनवरी को एक्सपायर, यहाँ शायद न बिकें। मंगलवार की गाड़ी से वापस भेजें?" and "₹2,160 का क्रेडिट नोट". Buttons: "हाँ, भेजें" (the one primary), "कुछ ही भेजें", "अभी नहीं". Below it, one more request (सस्ते में बेचें, tag 25 दिन): "13 गुड डे ₹20 पैक की वापसी का समय निकल गया। पास की एक दुकान को चाहिए। ₹10 का एक बेचें?", "₹130 आपको मिलेंगे", buttons "हाँ, बेचें", "कुछ ही बेचें", "अभी नहीं" (none filled).
F3 Dashboard, Overview, 1440 x 900, English, the morning after the agent run (Tuesday, 1 Dec, 10:05), after the re-plan. Gupta Distributors · Route 4, Patiala, with a visible "Synthetic" tag. Primary button: Run agent. Refusal: "Refused: 2 days left, would expire on the next shelf. Brand claim drafted." Bread 400 g, lot 0712 at Sharma General Store, 8 units won't sell before 2 Dec, claim ₹272. KPIs: Stock at risk ₹5,018 (5 lots); Moving this week 41 units; Expiry avoided ₹3,122; Waiting for owners 1; Stock-outs flagged 2. The plan after the re-plan: 9 Horlicks 500 g from Sharma General Store go 3 to Bansal Kirana (it was planned 7; the owner said "only 3") and 6 to School Road Store (was 2). Sharma: "Already agreed, not asked again". Trace, newest first: Re-plan 9:12 ("Changed the route live while the van was on the way: Sharma pick-up 5 to 9 Horlicks, School Road drop 2 to 6."), Answer Tue 9:12 ("School Road Store said yes to 4 more Horlicks, 6 in all."), Re-plan 10:26 ("Re-planned in under a second … Sharma and Gill already agreed, so they were not asked again."), Remember, Answer 10:21 ("Bansal Kirana will take only 3 of 7 Horlicks, and all 8 Good Day."), Ask, Plan, Refuse, Detect. A route map of 8 shops around Patiala with the godown at Sanauri Adda.
F4 Delivery app, Route, 412 x 915, Hindi UI, 9:14. Banner "रूट बदला": "स्कूल रोड स्टोर ने 4 और हॉर्लिक्स के लिए हाँ कहा, जो बंसल किराना ने नहीं लिए।" with "समझ गया". 6 stops in order: 1 शर्मा जनरल स्टोर, pick up (उठाना) 9 हॉर्लिक्स 500 ग्राम (was 5) and 13 गुड डे ₹20 पैक, marked "बदला" (changed); 2 वर्मा मार्ट, pick up 19 डेटॉल साबुन; 3 सेठी जनरल स्टोर, drop (देना) 19 डेटॉल साबुन; 4 स्कूल रोड स्टोर, drop 6 हॉर्लिक्स (was 2), marked "बदला"; 5 बंसल किराना, drop 3 हॉर्लिक्स and 8 गुड डे; 6 अरोड़ा किराना, drop 5 गुड डे. Stop 1 is open: "7 मिनट · 2.2 किमी · शेरांवाला गेट के पास". Main action "पहुँच गया" (I have arrived), second action "रास्ता देखें". The driver never sees prices.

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


WILDCARD E. Make polished UI comps as images, one image per frame, at the frame sizes. Three directions already exist (a bright product-first shelf, a black-and-marigold signboard, a dark mission control). Do something clearly different.
A starting idea you may drop: "Akhbaar", editorial. Newsprint white, strong serif headlines (Tiro Devanagari Hindi and Tiro Gurmukhi with their Latin, if they cover all three scripts), one ink colour plus one red, and data-journalism charts on the dashboard like a great financial newspaper. Generous white space on the phone.
Spell the Hindi text in the images exactly as given. After the images, list the palette (hex), the fonts and the type scale you used, so we can rebuild it.
```

## 4. Save to `design/v2/directions/E/`
Use these names, so all five directions line up at the vote:
- `F1-counter.png`
- `F2-requests.png`
- `F3-overview.png`
- `F3-overview-alt.png` (the other theme)
- `F4-route.png`
- `Style-sheet.png`
- `Moments.png` if it made one

Also add a `NOTES.md` with the palette, fonts and type scale it listed, and which frames you regenerated. Then commit on branch `p11b-design-v2` and push, or send the files to Daivik.
