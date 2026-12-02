# Stockbridge design v2: the four hero frames

Every direction (A to E) draws these four frames with exactly this content.

## Where the content comes from
- Strings: `design/screens/{shop,delivery,dashboard}/src/strings.js`. Keys are given as `screen.key`.
- Numbers: the synthetic seed `backend/app/seed/demo_data.py` (Route 4, lots, selling rates) and the story in `design/screens/dashboard/DESIGN.md`.
- Hindi and Punjabi still need native review (same rule as BRAND.md section 8).
- **Nothing here is new copy.** Where the master brief differs from the existing strings, the existing strings win (see the end of this file).

How to read the tables:
- **Visible** means it must be on the frame.
- **Optional** means a direction may show it if its layout has room.
- Text in `‹ ›` is an icon, not words.

---

## F1 Shop app, Counter: the one-tap question

**Size:** 412 x 915 dp. **Language:** Hindi UI. **Theme:** light (dark is drawn in step 6).

**State:**
- The counter is in Auto mode and listening.
- The customer said "ek Surf, ek Good Day de do" and paid ₹30 by UPI from Google Pay.
- Surf Excel and Good Day each come in ₹10 and ₹20 packs, so two bills fit ₹30.
- A bottom sheet asks one question. Nothing is saved yet.

| Element | English | Hindi | Key |
|---|---|---|---|
| Status bar time | 10:42 | 10:42 | (mock-up) |
| App bar title | Counter | काउंटर | `counter.title` |
| Mode switch (Auto selected) | Auto · Manual | ऑटो · मैनुअल | `home.auto`, `home.manual` |
| Listening row ‹mic› | Listening | सुन रहा है | `counter.listening` |
| Listening sub-line | Say the items. Audio is not stored. | सामान बोलिए। आवाज़ रखी नहीं जाती। | `counter.listening_sub` |
| What was heard | “ek Surf, ek Good Day de do” | “एक सर्फ़, एक गुड डे दे दो” | `counter.heard_text2` |
| Heard line 1 | 1× Surf Excel · ₹10 or ₹20? · ? | 1× सर्फ़ एक्सेल · ₹10 या ₹20? · ? | `item.surf`, `item.pack_unsure` |
| Heard line 2 | 1× Good Day · ₹10 or ₹20? · ? | 1× गुड डे · ₹10 या ₹20? · ? | `item.goodday`, `item.pack_unsure` |
| **Sheet:** amount received ‹speaker button› | ₹30 received | ₹30 मिले | `counter.q_title` |
| Sheet: the question | Surf Excel ₹10 or ₹20? | सर्फ़ एक्सेल ₹10 वाला या ₹20 वाला? | `counter.q_ask` |
| Answer A (big number + line) | ₹10 · Good Day ₹20 with it | ₹10 · साथ में गुड डे ₹20 वाला | `counter.q_opt_a` |
| Answer B (big number + line) | ₹20 · Good Day ₹10 with it | ₹20 · साथ में गुड डे ₹10 वाला | `counter.q_opt_b` |
| Small line | Two bills add up to ₹30. We never save a guess. | ₹30 दो तरह से बनता है। अंदाज़े से बिल नहीं बनाते। | `counter.q_why` |
| Text button | Answer later | बाद में | `counter.q_later` |
| Nav bar (Counter selected; Requests badge 2) | Home · Counter · Requests · Stock · Bills | होम · काउंटर · अनुरोध · स्टॉक · बिल | `nav.*` |
| Optional: payment source | Google Pay · 10:42 | Google Pay · 10:42 | `counter.via` |
| Optional: shop name | Sharma General Store | शर्मा जनरल स्टोर | `common.shop` |

**Rules for this frame:**
- The two answers carry equal weight: neither is a recommendation, so neither is the filled primary.
- The sheet's 48 dp minimum is exceeded: the answer buttons were 112 dp tall in v1.

---

## F2 Shop app, Requests inbox

**Size:** 412 x 915 dp. **Language:** Hindi UI. **Theme:** light.

**State:**
- Sharma General Store's inbox, with two requests from Gupta Distributors' agent.
- The top one is the return the agent planned.
- Nav badge on Requests: 2.

| Element | English | Hindi | Key |
|---|---|---|---|
| App bar title | Requests | अनुरोध | `req.title` |
| App bar sub-line | From Gupta Distributors | गुप्ता डिस्ट्रीब्यूटर्स से | `req.sub` |
| **Request 1** kind ‹van› | Return | वापसी | `req.give_kind` |
| Request 1 expiry tag ‹clock›, warning | 17 Jan | 17 जनवरी | (mock-up) |
| Request 1 body | 9 Horlicks 500 g expire on 17 Jan and may not sell here. Return them with Tuesday's van? | 9 हॉर्लिक्स 500 ग्राम 17 जनवरी को एक्सपायर, यहाँ शायद न बिकें। मंगलवार की गाड़ी से वापस भेजें? | `req.give_body` |
| Request 1 amount | ₹2,160 credit note | ₹2,160 का क्रेडिट नोट | `req.credit_note` |
| Request 1 primary (the one filled button on the screen) | Yes, return | हाँ, भेजें | `req.give_yes` |
| Request 1 secondary | Only some | कुछ ही भेजें | `req.give_some` |
| Request 1 text button | Not now | अभी नहीं | `req.not_now` |
| **Request 2** kind ‹tag› | Clearance | सस्ते में बेचें | `req.clear_kind` |
| Request 2 tag ‹clock›, warning | 25 days | 25 दिन | (mock-up) |
| Request 2 body | 13 Good Day ₹20 packs are past the return window. A nearby shop needs them. Sell at ₹10 each? | 13 गुड डे ₹20 पैक की वापसी का समय निकल गया। पास की एक दुकान को चाहिए। ₹10 का एक बेचें? | `req.clear_body` |
| Request 2 amount | ₹130 you get | ₹130 आपको मिलेंगे | `req.clear_you_get` |
| Request 2 buttons (none filled) | Yes, sell · Only some · Not now | हाँ, बेचें · कुछ ही बेचें · अभी नहीं | `req.clear_yes`, `req.clear_some`, `req.not_now` |
| Nav bar (Requests selected, badge 2) | Home · Counter · Requests · Stock · Bills | होम · काउंटर · अनुरोध · स्टॉक · बिल | `nav.*` |
| Optional: the refusal note ‹info› | For your information. We won't move your bread: 2 days left, it would expire at the next shop. A claim to Britannia is drafted for you. See the claim | आपकी जानकारी के लिए। आपकी ब्रेड नहीं भेजेंगे: 2 दिन बाकी हैं, अगली दुकान पर भी एक्सपायर हो जाएगी। ब्रिटानिया के लिए क्लेम तैयार है। क्लेम देखें | `req.info_kind`, `req.refused_body`, `req.see_claim` |

**Numbers:** 9 × ₹240 = ₹2,160 (`req.you_get_body`); 13 × ₹10 = ₹130.

---

## F3 Dashboard, Overview after the re-plan

**Size:** 1440 x 900 px. **Language:** English. **Theme:** light, plus the same frame in the other theme.

**State:** Tuesday 1 Dec, 10:05, the morning after the run. It shows:
- The refusal (Mon 10:02).
- The plan after Bansal said "only 3" (Mon 10:21) and School Road said yes to 4 more (Tue 9:12).
- The live route change.

Every KPI below belongs to this moment. A mid-run frame (Mon 10:26) would show different KPIs that no string has yet.

**Sidebar and header**

| Element | English | Key |
|---|---|---|
| Wordmark | Stockbridge | (logo, `design/brand/logo/`) |
| Nav (Overview selected; Approvals badge 1) | Overview · Route twin · At-risk lots · Agent run · Approvals · Documents · Delivery · What-if · Impact and evals · Settings | `nav.*` |
| Page title | Overview | `overview.title` |
| Context line | Gupta Distributors · Route 4, Patiala · Tuesday, 1 Dec, 10:05 | `common.distributor`, `common.route`, `common.today` |
| Search | Search shops, items, lots | `common.search` |
| Secondary button | What-if | `nav.whatif` |
| Primary button (the one filled button) | Run agent | `common.run_agent` |

**Refusal card** (visible without opening the trace; PRD must-have)

| Element | English | Key |
|---|---|---|
| Title ‹block› | Refused: 2 days left, would expire on the next shelf. Brand claim drafted. | `refusal.title` |
| Detail | Bread 400 g, lot 0712 at Sharma General Store · 8 units won't sell before 2 Dec · claim ₹272 | `refusal.detail` |
| Why | Moving it only moves the loss: no shop on the route can sell 8 loaves and still have 7 days to sell them. | `refusal.why` |
| Action | Open brand claim | `refusal.open_claim` |

**KPI strip** (five values, one Synthetic caption)

| Label (`overview.k_*`) | Value | Foot line |
|---|---|---|
| Stock at risk | ₹5,018 | 5 lots won't sell before expiry |
| Moving this week | 41 units | 5 moves on today's van, both owners said yes |
| Expiry avoided | ₹3,122 | At our price; ₹4,050 if Kaur says yes |
| Waiting for owners | 1 | Kaur Provision Store, asked Mon 10:26 |
| Stock-outs flagged | 2 | Bansal: Good Day, Bread |

- Synthetic tag ‹flask›: "Synthetic" (`common.synthetic`). Caption: "All numbers on this page come from the synthetic seed route." (`overview.k_note`).
- ₹5,018 = Horlicks 9 × ₹240 + Bournvita 7 × ₹232 + Dettol 19 × ₹39 + Bread 8 × ₹34 + Good Day 13 × ₹17.

**The plan after "only 3"** (from the Agent run screen; this is the hero of F3)

| Element | English | Key |
|---|---|---|
| Panel title | The plan | `agent.flow_title` |
| Sub-line | Lots on the left, receiving shops on the right. Line width is units. | `agent.flow_sub` |
| Status line | School Road said yes at 9:12. The driver's route changed live: 41 units move today, 4 more on Thursday if Kaur says yes. | `agent.bar_done` |
| Source lot | Sharma General Store · Horlicks 500 g · lot B2307 · 9 units · expires 17 Jan · take back | `agent.takeback`, seed L1 |
| Line to Bansal Kirana | 3 Horlicks (cap) · 8 Good Day. Tag: Only 3. Bansal was planned 7. | `agent.r_bansal`, `common.only_n` |
| Line to School Road Store | 6 Horlicks (was 2), Round 2 | `agent.r_school`, `agent.round2` |
| Sharma's gate | Already agreed, not asked again | `common.not_asked` |
| Rule tag | Moves only when both say yes | `agent.gate_rule` |
| Refused lot, no line out | Bread 400 g, lot 0712 · Refused, brand claim | `risk.refused` |

**Trace** (newest first; panel title "What the agent did", sub "Last run Mon 10:02 · route changed today 9:12", link "Full trace")

| Step | Time | Text | Key |
|---|---|---|---|
| Re-plan | 9:12 | Changed the route live while the van was on the way: Sharma pick-up 5 to 9 Horlicks, School Road drop 2 to 6. Invoice INV-2292 is now ₹1,440. | `trace.s_routeupd` |
| Answer | Tue 9:12 | School Road Store said yes to 4 more Horlicks, 6 in all. | `trace.s_school` |
| Re-plan | 10:26 | Re-planned in under a second: asked School Road Store for 4 more Horlicks and Kaur Provision Store for 4 Bournvita. Sharma and Gill already agreed, so they were not asked again. | `trace.s_replan` |
| Remember | 10:26 | Remembered: Bansal's cap is 3 Horlicks; Arora is not offered Bournvita again this week. | `trace.s_remember` |
| Answer | 10:21 | Bansal Kirana will take only 3 of 7 Horlicks, and all 8 Good Day. | `trace.s_bansal` |
| Ask | 10:03 | Asked 7 owners on their phones. Each receiver sees only its own selling rate. | `trace.s_ask` |
| Plan | 10:02 | Planned 7 moves for 4 lots within each shop's weekly budget and selling speed. | `trace.s_plan` |
| Refuse | 10:02 | Refused to move Bread 400 g at Sharma: 2 days left, it would expire on the next shelf. Drafted a brand claim for ₹272. | `trace.s_refuse` |
| Detect | Mon 10:02 | Found 5 lots on Route 4 that won't sell before expiry, worth ₹5,018. | `trace.s_detect` |

**Route map**
- Title: "The route today". Sub-line: "Godown at Sanauri Adda · drawn, not to scale · dashed line is Thursday" (`overview.map_*`).
- 8 shops, with their areas:
  - Sharma General Store (Near Sheranwala Gate)
  - Bansal Kirana (Adalat Bazaar)
  - School Road Store (School Road, Urban Estate)
  - Gill Stores (Bhupindra Road)
  - Arora Kirana (Leela Bhawan)
  - Verma Mart (Tripuri Market)
  - Sethi General Store (Model Town)
  - Kaur Provision Store (Lahori Gate)
- Godown at Sanauri Adda. The Gill to Kaur leg is dashed (Thursday).
- Pin states in v1: Sharma and Gill "Won't sell in time"; Bansal "Running out"; the rest "On track". Legend: Won't sell in time · Running out · On track · "A shop's colour shows its worst lot" (`risk.*`).
- Link: Route twin.

**Optional: Needs you**
- Kaur Provision Store has not answered: 4 Bournvita 500 g from Gill Stores for Thursday. Action: Remind.
- 3 Bournvita at Gill Stores have no taker this week. Action: Next week.
- Bansal Kirana will run out of Good Day ₹20 in 2 days. Action: Add to order.

---

## F4 Delivery app, Route: the live change arrives

**Size:** 412 x 915 dp. **Language:** Hindi UI. **Theme:** light.

**State:**
- Tuesday 1 Dec, 9:14, at the godown, before stop 1.
- The planner has just changed the route: Sharma's pick-up is 5 → 9 Horlicks and School Road's drop is 2 → 6.
- No stop is done. The driver never sees prices, sales or selling rates.

| Element | English | Hindi | Key |
|---|---|---|---|
| Status bar time | 9:14 | 9:14 | (mock-up) |
| App bar title ‹more menu› | Route | रूट | `route.title` |
| App bar sub-line | 0 of 6 done | 6 में से 0 हो गए | `route.progress` |
| Banner title ‹sync› | Route changed | रूट बदला | `replan.banner_title` |
| Banner body | School Road Store said yes to 4 more Horlicks, the ones Bansal Kirana didn't take. | स्कूल रोड स्टोर ने 4 और हॉर्लिक्स के लिए हाँ कहा, जो बंसल किराना ने नहीं लिए। | `replan.banner_body` |
| Banner action ‹speaker button› | Got it | समझ गया | `replan.got_it` |
| Map | Godown square, 6 numbered pins in stop order, van dot; pins 1 and 4 ringed as changed | | (drawn) |

**Stop list.** The arrow and word on each row are ‹↑› for pick up (Pick up / उठाना) and ‹↓› for drop (Drop / देना).

| # | Shop (Hindi) | Row text (Hindi) | English |
|---|---|---|---|
| 1 (current, expanded) | शर्मा जनरल स्टोर | ‹↑› उठाना · ~~5~~ 9 हॉर्लिक्स 500 ग्राम, 13 गुड डे ₹20 पैक · tag ‹sync› बदला | Pick up · ~~5~~ 9 Horlicks 500 g, 13 Good Day ₹20 pack · Changed |
| | | ‹clock› 7 मिनट · 2.2 किमी · शेरांवाला गेट के पास | 7 min · 2.2 km · Near Sheranwala Gate |
| | | **पहुँच गया** (the one filled button, 64 dp) · रास्ता देखें (outlined) | I've arrived · Directions |
| 2 | वर्मा मार्ट | ‹↑› उठाना · 19 डेटॉल साबुन 75 ग्राम | Pick up · 19 Dettol soap 75 g |
| 3 | सेठी जनरल स्टोर | ‹↓› देना · 19 डेटॉल साबुन 75 ग्राम | Drop · 19 Dettol soap 75 g |
| 4 (changed) | स्कूल रोड स्टोर | ‹↓› देना · ~~2~~ 6 हॉर्लिक्स 500 ग्राम · tag ‹sync› बदला | Drop · ~~2~~ 6 Horlicks 500 g · Changed |
| 5 | बंसल किराना | ‹↓› देना · 3 हॉर्लिक्स 500 ग्राम, 8 गुड डे ₹20 पैक | Drop · 3 Horlicks 500 g, 8 Good Day ₹20 pack |
| 6 | अरोड़ा किराना | ‹↓› देना · 5 गुड डे ₹20 पैक | Drop · 5 Good Day ₹20 pack |

- Keys: `shop.*`, `item.*`, `common.pickup`, `common.drop`, `replan.changed_tag`, `route.eta`, `route.arrived`, `route.navigate`.
- Optional, also in `replan`: "Changed at 9:14 by the planner, approved by both owners" / "9:14 पर बदला, दोनों मालिकों ने हाँ कहा" (`replan.at`).

---

## Where this differs from the master brief (HERO.md wins)

1. **F1 listening line.**
   - Brief: "सुन रहा है · आवाज़ रखी नहीं जाती".
   - Strings: "सुन रहा है" plus "सामान बोलिए। आवाज़ रखी नहीं जाती।"
2. **F1 shop name.** The v1 Counter screen has no shop name in its app bar (the title is "काउंटर"). The shop name is optional here.
3. **F2 primary button.** In v1 all three request buttons were tonal or outlined. The brief makes "हाँ, भेजें" the one filled primary, which the one-primary rule allows, so HERO follows the brief.
4. **F3 context line.**
   - Mock strings: "Gupta Distributors · Route 4, Patiala".
   - Built web app: "Gupta Distributors (synthetic) · Patiala Route 4".
   - Either is fine as long as the Synthetic tag is visible.
5. **F3 trace wording.** The brief's re-plan line ("Bansal said only 3. School Road can sell 4 more. Not asking Sharma again.") is not an existing string. HERO uses `trace.s_replan` and `trace.s_routeupd`.
6. **F3 state.** The brief says "during an agent run". The only state with existing values for every KPI is the morning after (Tue 10:05). The live state (Mon 10:26) has no KPI strings, so HERO uses Tue 10:05.
7. **Route-change time.** The dashboard says 9:12; the delivery mock-up says 9:14. These are two clocks two minutes apart in v1, not a conflict to fix in design.
8. **Bread count.** The dashboard says 8 units won't sell (claim ₹272, 8 × ₹34). The shop app's weekly report says "12 Britannia Bread · claim ₹408" (12 is the whole lot in the seed). F3 uses 8 and ₹272. The shop string should be checked in prompt 18.
