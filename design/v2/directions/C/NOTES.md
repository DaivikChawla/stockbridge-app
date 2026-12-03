# Direction C: Control room

**Idea:** the agent is a precise instrument you can watch at work. The dashboard is graphite and 1 px rules, with a live trace and plan lines; the phones are the same system in daylight white.

## Palette

The signal colour is **mint**. Amber is shown on the style sheet but not used, because amber already means "warning" on the expiry tags (17 जनवरी, 25 दिन). Red appears only for "Running out".

| Role | Dark (dashboard) | Light (phones, light dashboard) |
|---|---|---|
| Page | `#0E1116` | `#F3F5F7` phone, `#E9EDF1` web |
| Panel / card | `#161B22` | `#FFFFFF` |
| Raised / inset step | `#1C2330` | `#F3F5F7` |
| Rule | `#262D36` | `#D0D7DE` phone, `#CBD2DA` web |
| Rule strong | `#30363D` | `#AFB8C1`; `#8C959F` for outlined buttons |
| Text | `#E6EDF3` | `#0E1116` |
| Text 2 | `#8B949E` | `#57606A` |
| Signal fill (graphite text on it, 11:1) | `#2BD9A0` | `#2BD9A0` |
| Signal as text, icon or line | `#2BD9A0` | `#087F5B` (5.0:1 on white); `#065E44` on the mint tint |
| Signal tint | `#12352B` | `#DDF8EE` |
| Warning | `#D29922` | `#7A5200` on `#FFF4D6` (tag), `#9A6700` (icon) |
| Danger | `#F85149` | `#CF222E` |
| Alternative signal (not used) | `#FFB020` | |

## Type

- **Text:** Noto Sans, Noto Sans Devanagari and Noto Sans Gurmukhi.
- **Numbers:** Noto Sans Mono for every number, time and lot id, including numbers inside sentences.
- **Loading:** all four families come from one Google Fonts `css2` link. Verified in headless Chrome: Devanagari renders in Noto Sans Devanagari (compared against the serif fallback), and ₹ renders in Noto Sans Mono.

| Style | Spec |
|---|---|
| Key number | Mono 500, 30/40 (₹5,018), 36 (₹2,160) |
| Answer number | Mono 600, 44/50 (₹10, ₹20) |
| Phone title | 700, 26/40 |
| Phone question | 600, 20/30 |
| Phone body | 16/24 |
| Phone small (floor) | 14/21 |
| Page title | 600, 22/28 |
| Panel title | 600, 15/20 ("The plan" is 17/22) |
| Dashboard body | 13/19 |
| Caption | 12/17 |
| Data | Mono 12/17 |

## 5 bullets

1. **The agent's work is the figure, not the frame.** On F3, the re-plan is drawn twice in the same signal colour:
   - as a flow, where Bansal's band is 3 units and School Road's is 6, with a dashed bracket for the planned 7;
   - on the route map, where only the two Horlicks lines are full mint and every other move is muted.

   The eye goes straight to "Only 3". The previous mocks hid it in trace text.
2. **One signal colour means one thing everywhere.** Mint marks "the agent is acting / your action":
   - Run agent;
   - the current trace step;
   - the listening mic;
   - हाँ, भेजें and पहुँच गया;
   - रूट बदला and बदला.

   Status colours stay separate and always come with an icon and words. A judge learns the grammar in one look, on both the projector and the phone.
3. **Mono numerals make it feel like an instrument, and they survive Hindi.**
   - Every ₹, count, time and lot id is in Noto Sans Mono, so columns align and rolling counts don't jitter.
   - Devanagari keeps Noto Sans Devanagari at 16/24 around them.
   - The big numbers (₹30, ₹10, ₹20, 9, 3, 6) carry the phones for an owner who reads numbers faster than text.
4. **Depth from surface steps and 1 px rules, with no shadows, glows or gradients.** It reads as a shipped 2026 product: Linear and flight-tracker calm, not a template.
   - The light F3 is a true twin generated from the same tokens, with grey page, white panels and dark rules. It holds up if the projector washes out the dark one.
   - The phones reuse the same grammar: a graphite edge marks the current item, white cards sit on grey, and the counter reads as a trace (time, heard, paid).
5. **Biggest risk: it can read as cold and "for engineers".** That cuts two ways:
   - a kirana owner may not feel the warmth of the trusted munim;
   - judges may see a generic dev-tool dark theme if the motion isn't shown live.

   The dark dashboard also depends on the projector. If the venue projector is weak, we must switch to the light F3, which is drawn for exactly that. The control-room idea lives in motion, so a static screenshot undersells it.

## The three follow-ups

### 1. "Make the hierarchy twice as obvious"

What to see first, second and third on each frame, and what changed:

- **F1:** (1) the two answers, (2) ₹30 मिले and the question, (3) what was heard.
  - Answers grew to 124 px with 44 px mono numbers and a 2 px graphite edge.
  - The heard tape dropped from a white card to the grey surface step, and the quote dropped from 19 to 18 px in a softer graphite.
- **F2:** (1) the return request and हाँ, भेजें, (2) ₹2,160, (3) the clearance request.
  - The return card took the 1.5 px graphite "current item" edge.
  - ₹2,160 went from 30 to 36 px.
  - The clearance card got quieter: softer body text and ₹130 at 26 px.
- **F3:** (1) the plan after "only 3", (2) the refusal, (3) the trace's current step, then the KPIs.
  - Plan bands went to 72% opacity, the counts 3 and 6 to 28 px mono, and the panel title to 17 px.
  - On the map, the non-Horlicks flows were muted to 40%, and the two Horlicks labels went to mint and bold.
  - The secondary KPI values dropped to 20 px.
- **F4:** (1) stop 1 and पहुँच गया, (2) the रूट बदला banner, (3) the rest of the route.
  - पहुँच गया went to 21 px.
  - Rows 2 to 6 got secondary-grey item text, so only the changed counts stand out.

### 2. "Show F3 at 50 % and fix what becomes unreadable"

Checked with `sips -Z 720` on both themes.

What was unreadable at 50%:
- the 11 px map labels;
- the 12 px plan labels;
- the KPI labels;
- the low-contrast trace body.

Fixes:
- **Map:** shop labels 12.5 px and flow labels 13 px mono. Labels were re-placed so none touches a line: Arora's flow and pin moved right, School Road moved up, and the godown moved to a single bottom row.
- **KPIs:** labels went to 13 px.
- **Plan:** the Bansal and School Road lines went to 14 px. The "Only 3" tag went to 14 px bold. The status line, the lot lines and "Already agreed, not asked again" went to 13 px, with the last one in bold.
- **Trace:** body text went to `#DDE3EA` (near-white). In light it maps to `#24292F`; a mapping bug had left it pale, and it was caught and fixed.

### 3. "Remove anything decorative that doesn't carry meaning"

Removed:
- the arbitrary ring road on the F3 map (only two faint arterials remain, as context for "drawn, not to scale");
- the road strokes on the F4 strip map;
- the bordered box behind the refusal icon (the icon is now bare and slightly larger).

Kept, because each one carries meaning:
- the pack shots, for recognition by owners and drivers who read slowly;
- the mic level bars, which show it is live;
- the dashed "was 7" bracket;
- the trace ring, which marks the current step;
- the mint dot on ऑटो, which shows Auto is listening.

## Final checks

- **Copy:** a script parses the HERO.md tables and checks every Visible string, byte for byte, against each frame's text. The nukta forms match.
- **Fonts:** Devanagari renders in Noto, not a system fallback.
- **Touch targets:**
  - phone buttons are at least 48 px, and पहुँच गया is 64 px;
  - the Auto/Manual segments were 46 px and are now 52 px.
- **Filled buttons per screen:**
  - F1: none (the brief wants the answers equal);
  - F2: हाँ, भेजें;
  - F3: Run agent;
  - F4: पहुँच गया.
- **Contrast:** "Only 3" in light uses `#065E44` on the tint, to clear AA at 14 px.
- **Linter finding "cramped padding near line 153":** this is the F3 map SVG. It was real: labels sat 8 px from the map edge (Godown, Bansal Kirana). Every map label is now at least 12 px from the edge, which fixes it in both themes.

## Assumptions

- **F2 status bar time:** HERO gives none, so it shows 10:42, the same as F1.
- **F1 shop name:** "शर्मा जनरल स्टोर" (optional) is shown, small, at the right of the app bar.
- **F1 question sheet:**
  - it is drawn as a docked sheet above the nav bar, with no scrim, so the heard lines and the nav badge stay readable (the v1 scrim was disliked);
  - the counter tape steps back to the grey surface instead.
- **F3 map flows:** these are the moves on today's van, from the F4 stop list (3 Horlicks · 8 Good Day to Bansal, and so on), plus the dashed Thursday move of 4 Bournvita from Gill to Kaur. The map shows plan lines rather than the van's driving path. HERO's "Gill to Kaur leg is dashed" is drawn as that dashed move.
- **F3 plan panel:** it shows only the Horlicks lot, because HERO defines only that lot and the refused bread. Good Day appears in Bansal's line text, as HERO gives it.
- **Mono numbers:** "Tuesday, 1 Dec" sets only its numbers in mono, which is the same rule applied everywhere.
- **Moments board:**
  - Moment 1 uses the F1 items with prices resolved (₹20 + ₹10), plus the existing strings `counter.saved_after_answer` "₹30 का बिल सेव" and `counter.saved_sub`;
  - the direction's phrase "Not asking Sharma again" appears only in the Moment 4 note, as instructed;
  - Moment 5's "old slot" frame is a motion diagram for when the order changes, not a claim about the previous order.
- **Punjabi:** it appears only on the style sheet, using the existing `pa` strings.

## Left out of HERO.md

These are all optional:
- **F2:** the refusal note ("आपकी जानकारी के लिए…"). It needs about 140 px, and it would have been clipped by the nav. The Requests list scrolls, so it sits below the fold.
- **F3:** the "Needs you" panel. It has no room at 1440 × 900 once the trace takes the full-height right rail. Its key fact (Kaur waiting since Mon 10:26) is already in the KPI strip.
- **F3:** the shop area names (Near Sheranwala Gate and so on) on the map. They are left out to keep the labels clear of lines. Sheranwala Gate appears on F4.
- **F4:** the optional `replan.at` line.

## Files

- **`canvas/project/`:**
  - `Main.dc.html`, `F2-requests.dc.html`, `F3-overview.dc.html` (dark), `F3-overview-alt.dc.html` (light), `F4-route.dc.html`, `Style-sheet.dc.html`, `Moments.dc.html`;
  - `canvas.json`.
- **PNGs:** `F1-counter.png`, `F2-requests.png`, `F3-overview.png`, `F3-overview-alt.png`, `F4-route.png`, `Style-sheet.png` (1440 × 2584), `Moments.png` (1440 × 2072).
- **Render cache:** `.render/` holds the renderer's intermediate HTML.
