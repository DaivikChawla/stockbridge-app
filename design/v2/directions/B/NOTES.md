# Direction B: Signboard

**Idea in one line:** a Patiala bazaar in the midday sun. The painted shop signboard and the station departure board: black and white, one hot colour (marigold), and every hero amount on split-flap tiles that read from 3 metres.

## Files
- Canvas source: `canvas/project/` (7 `.dc.html` boards + `canvas.json`, title "Stockbridge v2 · Direction B: Signboard").
- PNGs: `F1-counter.png`, `F2-requests.png`, `F3-overview.png` (light), `F3-overview-alt.png` (dark), `F4-route.png`, `Style-sheet.png`, `Moments.png`.
- No `support.js` in the folder (the boards keep the exact script line, per the contract).

## Palette
**Light**

| Role | Hex | Use |
|---|---|---|
| Ink | `#121212` | Text, boards, primary button (18.7:1 on paper) |
| Paper | `#FFFFFF` | Page, sheets, nav |
| Block | `#F0F0F0` | Second-in-line card, refusal block, search |
| Muted text | `#4D4D4D` | Secondary text (8.5:1 on paper, 7.4:1 on block) |
| Hairline | `#D4D4D4` | Row dividers only |
| Marigold | `#FFB81C` | The one hot colour: waiting for you. Ink text only (10.8:1) |
| Signboard green | `#0B6B47` | Saved, agreed, the plan's lines (white text 6.6:1) |
| Brick red | `#B3261E` | Refused, won't sell in time (white text 6.5:1) |

**Dark** (F3 alt): page `#161616`, surface `#242424`, board `#000000` framed by a 2 dp `#4A4A4A` rule, tile `#2B2B2B`, text `#FFFFFF`, muted `#BDBDBD` (9.6:1), marigold `#FFB81C`, green `#17855A` (white text 4.6:1; green text `#5CD69C`), red blocks `#B3261E` (red text `#FF8A80`). The primary button inverts to white with ink text.

**Marigold rule, as applied:**
- F1: the whole counter surface while the question waits.
- F2: the top request, plus the nav badge.
- F3: the "Waiting for owners" tile and the Approvals badge, nothing else. The logo square was made mono for this reason.
- F4: the "रूट बदला" banner, the "बदला" tags and the rings on map stops 1 and 4.
- The warning tag "25 दिन" is marigold. On the marigold card, "17 जनवरी" inverts to ink.

## Type
- **Family:** Anek Latin, Anek Devanagari and Anek Gurmukhi (Google Fonts). All three are loaded with the `wdth` 75..125 and `wght` 100..800 axes in one css2 link, together with Material Symbols Sharp (filled).
- **Verified in the DOM:** Anek Devanagari and Anek Gurmukhi actually load, not a fallback. The width axis really changes the rendered width (a test string measures 137 px at 75 % against 236 px at 125 %).

| Style | Spec |
|---|---|
| Amount XL | 96 sp, wdth 75, weight 800, on tiles (₹30 on F1) |
| Amount L | 56–60 sp, wdth 75, 800 (₹2,160, ₹5,018) |
| Title | 30 sp / 700 / 1.3 |
| Heading | 22 sp / 700 / 1.4 |
| Body | 16 sp / 500 / 1.5 |
| Small | 14 sp / 500 / 1.5 (the floor for Hindi and Punjabi) |
| Dashboard | Overview 38 px wdth 87.5; panel titles 21–26 px; trace 13.5 px; KPI labels 17 px |

**Signature: the price board.**
- One tile per character. The top flap is a shade lighter, and the hairline gap is drawn behind the glyph, so it never reads as a strike-through. That matters because F4 uses strike-through for "was 5".
- A "?" tile means the price isn't known yet.
- A marigold tile means someone is waiting.
- Only the digits that change flip: 60 ms + 60 ms per digit, a 30 ms stagger, linear, no bounce. Under reduced motion it is a 100 ms cross-fade.

## 5 bullets: what makes it work, and the biggest risk
1. **State is a surface, not a badge.** The counter turns marigold while a question waits, so you can see it from the door. A green flash confirms the save. On the projector, the only marigold on F3 is the single owner still waiting.
2. **Amounts are the hero, and the price board makes them ownable.** The split-flap tiles (₹30, ₹2,160, ₹5,018, 5→9) are one device reused on all three surfaces and in all five moments. "?" tiles flipping to 20 and 10 *are* the checksum story.
3. **Line width is units.** "Only 3" is visible as a green line getting thinner next to a grey ghost of the planned 7, and School Road's line getting wider. The refused bread ends in a red buffer stop: the agent's judgement as one picture, in transit-map language, matching the route diagram below it.
4. **Figure and ground hold in daylight and on a projector.** There are three card weights (marigold needs you, grey is next, black is the board), and the KPI board is the only large slab. At 50 % F3 still reads: ₹5,018, the refusal title, the plan tiles and the green bands.
5. **The beauty survives Hindi.** Anek is one design across Latin, Devanagari and Gurmukhi. Heavy, condensed numerals sit next to normal-width Hindi at 14–22 sp, and every visible Hindi string is verbatim from HERO.md (checked by script).

**Biggest risk:** loudness and sameness over the tenth week.
- A full-marigold counter, many times a day, may feel like an alarm rather than a question.
- Black-and-white with one hot colour can tip into "transit-authority signage" instead of a warm shop tool.
- The flip animation, charming in a demo, could feel slow if every total change flips at a busy counter.

Mitigations to test: keep the flip under 200 ms in total and flip only on change, and soften marigold to the sheet alone after 30 s unanswered. Also check the S24 in sunlight against a cheap 720p counter phone: does marigold hold its contrast with black when the screen is dimmed?

## The three follow-ups
**1. Hierarchy twice as obvious.** What to see first, second and third:
- **F1:** ₹30 received, then the two answers, then the heard lines. Change: the heard card is no longer a white card. It is printed straight onto the marigold surface with 2 dp ink rules, so the white sheet is the only white figure. ₹30 tiles went 92→96, answer numerals 60→66.
- **F2:** the marigold return with ₹2,160, then "हाँ, भेजें", then the clearance card. Changes: ₹2,160 tiles 60→64; ₹130 tiles 48→40 and quieter type.
- **F3:** ₹5,018 at risk, then the plan's green lines with 6 / 3 and "Only 3", then the refusal sign. Changes:
  - only Stock at risk keeps big tiles (66 px); the other KPIs dropped to 44 px;
  - "The plan" title 21→26 px wdth 87.5;
  - receiving-shop tiles 48→56.
- **F4:** "रूट बदला", then stop 1's black board with 9 and "पहुँच गया", then stop 4's change. Change: stop 4's new count 6 now sits on a tile, so both changed counts share the banner's language.

**2. F3 at 50 %** (rendered in a scratch folder at a 0.5 scale factor; not a board). Unreadable at half size were: the KPI labels, map station names, the "Only 3" chip, the plan's status line, and a thin map trunk. Changes:
- KPI labels 15→17 bold (the board grew 142→150, everything below moved down 8 px);
- station names 14→15;
- "Only 3" 14→16;
- status line 14→15 bold;
- map trunk 6→8 px, Thursday dash 5→7 px;
- header buttons 46→48 px.

Trace body text (13.5 px) and map area names (12.5 px) remain small on purpose. They are second-read detail, and the trace times and step names carry the scan.

**3. Remove decoration that carries no meaning.** Changes:
- Removed the icons on "What-if", "Open brand claim", the rule tag and "हाँ, भेजें".
- Made the logo square mono, because marigold must only mean "waiting".
- Made F4's van dot ink instead of marigold.

Kept, because they carry meaning:
- pack shots (an owner reads packs faster than words);
- kind icons (van, tag);
- the driver's button icons (low literacy);
- nav icons;
- map station glyphs (status without colour).

## Linter findings (impeccable detect), and what I did
- **Fixed:**
  - White text on dark-mode green `#1E9E68` (3.4:1): dark green is now `#17855A` (4.6:1).
  - 14/18 px sub-lines (1.29 leading) are now 14/19.
  - 11 px text in the Moments keyframes is now 12 px.
  - The mini answer blocks got a 6 px inset.
  - Contrast figures quoted in the style sheet were corrected to computed values.
- **Kept, intentional:** the remaining "cramped padding" flags are all one of these:
  - icon glyphs centred in square signs (refusal sign, map glyphs, status glyphs);
  - split-flap tiles, where the digit fills its tile by design;
  - the nav badge;
  - the segmented Auto/Manual control, whose segments sit flush against its 2 dp frame;
  - F4's mini-map number squares.

  None of them carries running text against an edge.

## Other checks
- **No clipped text or overflow:** DOM check on every board. The only "clipped" items are tile glyph boxes and keyframe content that is clipped on purpose.
- **Fonts:** no Devanagari or Gurmukhi fallback.
- **Icons:** all resolve as glyphs.
- **Map labels:** no label hits a line or another label. The script's only "hits" are against the trunk's bounding box, which includes the godown's vertical leg; checked visually.
- **One filled primary per screen:**
  - F1: none (the two answers are equal secondary blocks).
  - F2: "हाँ, भेजें".
  - F3: "Run agent".
  - F4: "पहुँच गया" (white on the stop board, 64 px).
- **Touch targets:** 48 dp or more on the phones. On F3, "Open brand claim" is 44 px and the text links ("Route twin", "Full trace") are 28–32 px tall, which suits a laptop pointer.
- **No em dashes, uppercase eyebrows, gradients, glows or emoji.**

## Assumptions and things left out
**Left out (optional in HERO):**
- F1 shop name: the Counter app bar shows "काउंटर" only.
- F2 refusal info note: it needs about 4 lines and didn't fit below the two requests without shrinking them.
- F3 "Needs you" panel: the trace and the plan took the room.
- F4 "9:14 पर बदला, दोनों मालिकों ने हाँ कहा": the banner already carries the change.

**Added labels:**
- On F3's map legend I added one plain-English item, "The plan" (green line), because the direction asks for the plan drawn as coloured lines along the route. The legend otherwise uses HERO's four items verbatim.
- The map's godown block is labelled "Godown"; the sub-line carries "Sanauri Adda".

**Plan and map:** F3 keeps the separate plan panel laid out literally as HERO's sub-line says (lots left, receiving shops right, line width is units, 4 px per unit). The route map also carries today's moving legs (Sharma to Arora) as a green line.

**Map stations:**
- Station order follows the van's stop order on F4, then Gill and (dashed, Thursday) Kaur. The diagram is drawn, not to scale.
- Map states follow v1: Sharma and Gill won't sell in time (red, clock), Bansal running out (ink, trending-down), the rest on track (green, check).

**aria-labels:** icon-only buttons on the Hindi frames ("Read aloud", "More") and the nav landmark ("Main") use English, because HERO has no Hindi string for them. The heard-items region uses the existing `counter.heard_items` string.

**Moments:**
- Moment 1 (direct match) is shown with the ₹30 bill. The same save motion closes moment 2.
- Moment 5 keyframes shorten item names ("5 हॉर्लिक्स", "19 डेटॉल") to fit the miniatures. The real F4 rows use the full HERO strings.
- Moment 5's stops don't re-order in HERO's data (only counts change). The last keyframe describes how rows would slide and re-number if a re-plan changed the order.

**Prices for moment keyframes:** only HERO's numbers are used (₹30, ₹10/₹20, 5→9, 2→6, 7→3).

Hindi and Punjabi still need native review (same rule as BRAND.md section 8).
