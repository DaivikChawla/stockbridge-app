# Final design: the paper world (final, 5 Dec 2026; ADR-021)

> **Status: final.** Daivik approved the render (`canvas-export.html`, boards in `boards/`) and the st-bridge logo on 5 Dec. Small tweaks may follow. Exact values live in `design/tokens.json` v2; where this text and the tokens differ, the tokens win.

## The idea in one line
Stockbridge looks like the **paper of the kirana trade**:
- the shop's ledger (bahi-khata);
- the chit passed between shops;
- the rubber stamp;
- the carbon copy;
- the carton and its shipping label.

Every piece below is an object from that world, drawn in **one type system and one palette**. That is what stops it from looking like a collage.

## Why this base
- **Bahi** won on look and feel three times: Daivik's 1st, Gemini's 1st (blind, no stake) and Codex's best non-own pick after Tarazu and Bol.
- **Crease** came 2nd on looks in all three. Its carton and shipping label are the same family of material as Bahi's ledger: printed paper goods of the trade. So the two join without a seam. The ledger is the shop's and the distributor's book; the carton and label belong to the stock and the van.

## The fit test (every piece had to pass it)
A piece is **in** only if:
1. it is a real object of the kirana paper trade;
2. it can be drawn in the one type system and the one palette below;
3. it does a job on screen (not decoration).

## Type: one system
| Role | Face | Rules |
|---|---|---|
| Headlines and big numbers | **Anek Latin**, wide and heavy (its width axis) | Tabular figures (`tnum`) for every ₹ and count. This carries Crease's huge calm numbers. |
| Body, labels, tables | **Anek Latin**, normal width | Sentence case. No small uppercase labels. |
| Lot and fold codes (GD-41/A) | **Anek Latin**, condensed, slashed zero (`zero`) | Replaces Crease's mono, so there is no mono anywhere. |
| The agent's voice | **Kalam** (Indian Type Foundry), in munim red | Short notes only, 12 words at most. At least 18 sp on the phone and 24 px on the web. Never body text. |

- **Hindi later:** both Anek and Kalam have Devanagari versions (Anek Devanagari, Kalam), so the Hindi switch keeps the same look.
- **What this drops from Bahi:** its Spectral serif and its cursive body text. Both reviewers named them as the legibility and "two eras" problem. The ledger feel now comes from the rules, paper, stamps and ink colours, not from a serif. This removes part of what scored high on character, on purpose.

## Colour: one palette (hex values are starting points; final values go in `design/tokens.json`)
| Token | Use | Start |
|---|---|---|
| Paper | App ground. Lighter than Bahi's cream so it never reads as "AI cream". | `#F7F3EA` |
| White | The delivery app (sunlight) and cards | `#FFFFFF` |
| Kraft | Carton objects only, never a page ground | `#E6D3B3` |
| Ink | Text: ledger blue-black | `#1E2230` |
| Rule | The ledger's ruled lines | `#C9D3E3` |
| Munim red | The agent's voice, refusals, the page margin rule. Bahi's red and Crease's vermilion merged into one red. | `#D2401E` |
| Stamp green | Paid, yes, sells in time | `#1E7A4C` |
| Haldi | Cutting close, waiting, the "this changed" highlight | `#D99A1E` |
| Carbon | Claim drafts (carbon-copy blue-violet) | `#3B3F8F` |

**The four fates.** Barni's idea, in this palette. Every pack carries one, always as a word plus an icon plus a colour, never colour alone:
- sells in time: green;
- cutting close: haldi;
- will expire here: munim red;
- no shop can save it, so claim: carbon.

**Dark theme ("carbon sheet"):** an ink ground `#1E2230` (raised `#2A2F42`), paper-coloured text, the same accents lifted for contrast. The delivery app defaults to light.

## The objects (what's in, and where it came from)
**Carried on every surface**
1. **The rubber stamp** (Bahi). It shows Paid, Yes, Only 6, Waiting (dashed outline) and Refused.
   - **The landing:** scale 1.8 → 0.94 → 1, rotated −14°.
   - **Android:** MotionScheme expressive spatial spring plus a confirm haptic.
   - **Web:** a Motion spring.
   - **Stamp text:** title case, in Anek wide bold.
2. **The agent's red hand** (Bahi's "two hands"). Printed facts are in ink, and the agent's judgement is in Kalam red. You always know which is which.
3. **Strike and rewrite** (Bahi's refusal, Kaanch's plan versions). A change is a red line through the old entry with the new one written beside it, which is how a ledger is corrected. A haldi highlight sweeps the changed line and fades; nothing else moves (the behaviour Pados showed).
4. **The four fates**, as above.

**One hero moment per surface**
| Surface | Hero | From |
|---|---|---|
| Shop: counter | **Two basket chits for one payment.** The item that differs is already circled in red pen. Tapping a chit makes the PAID stamp land, the other chit slides back and fades, and the shelf counts tick. "Wrong one? Reopen" undoes it. Real pack photos sit on the chits. | Bahi counter; Crease pack photos |
| Shop: an offer from the agent | **The stock chit**, with a perforated tear edge, the pack photo and a big stepper ("How many will you take?"). The button rewrites itself ("Take only 9"). One red-hand line gives the arithmetic and the consequence. | Bahi chit; Barni stepper with its consequence |
| Delivery | **The shipping label.** Light ground, a huge quantity, the fold ID, the next stop. When the plan changes, the line is struck and rewritten in red with a haldi sweep, and the label shows "Route v3: what changed". | Crease label; Kaanch versioned route |
| Dashboard | **The master book plus the carton.** The route is a ledger page. Click a lot and **the carton unfolds** into its panels (12 · 8 · 4), and each owner's stamp lands on its panel. | Bahi book; **Crease unfold** |

**The carton unfold** (Daivik asked): **in, refined.**
- **The surface:** kraft card with die-cut score lines and a real corrugated edge.
- **The motion:** the panels unfold in a short stagger on a spring with a firm stop. Each consent stamp lands on its panel after the fold settles.
- **Reduced motion:** the panels appear already open.
- **Where it lives:** it is the dashboard's hero and appears nowhere else, so it stays special.

**On the dashboard, drawn in the same paper**
- **Why it refused:** two ruled ledger bars, "15 to clear" against "5 can sell in time", with the remainder written in red as "10 to claim". A carbon-copy claim slip follows, with "Sign and send". This is Mandi's bars, without Mandi's look.
- **The re-plan:** the page revised v1 → v2 → v3 by strike and rewrite. The stamps already given stay where they are. A ledger total reads "Owners asked twice: 0". This is Mandi's re-clear.
- **The day book:** a side page logging what the agent saw, decided, refused, asked, heard and re-planned, with the verbs in red hand.
  - **Memory:** "What it remembers about you", each line with Remove.
  - **Crossed out:** the plans it crossed out, each with its reason.
  - This is Kaanch's structure, without Kaanch's look.
- **Without and with Stockbridge:** a toggle, with a day stepper that turns the page from Thursday to Sunday. It ends on a ledger total: ₹ that would have expired against ₹ saved and ₹ claimed. This is Almari's toggle.

**The logo (final):** the **st-bridge** wordmark: one pen stroke runs from the s, over the top and down into the t, so the bridge is built into the name. The app icon is "st" in ink on a haldi tile. Files: `design/brand/logo/`, `design/brand/app-icons/`, `design/brand/web/favicon.svg`. The arch-stamp logo still drawn in the export is superseded.

## What is cut, and why
| Cut | Why |
|---|---|
| Bahi's Spectral serif and cursive body text | Hard to read on a big screen and outdoors, and it clashes in era with the heavy sans |
| Crease's ivory ground and mono labels | The AI-default cream and small mono; replaced by lighter paper and Anek condensed |
| Crease's landing-page headline style ("Split the carton.") | Reads as marketing, not as a tool |
| Barni's jars and beads | A cartoon illustration world that clashes with paper. Kept: the four fates and the stepper. |
| Kaanch's graph paper, mono and dev-tool look | Kept: the log, memory and crossed-out plans as structures |
| Mandi's terminal look, ASK and BID jargon, ticker | Kept: the bars and "held, not asked again" (as stamps) |
| Almari's camera recognition and route shelf grid | It promises what the prototype can't do, and the grid was too busy. Kept: the toggle and the day stepper |
| Panel-only ideas outside Daivik's six picks (Bol's yellow, Loop's navy and teal, Fuse's chart) | Not from the chosen six, and a third material would break the paper world |

## The house rules this meets (AGENTS.md §6)
- No em dash in UI copy ("Wrong one? Reopen", not "Wrong one — reopen").
- No uppercase eyebrow labels. Stamps are state, not decoration, and are set in title case.
- The red margin rule appears once per page (the ledger margin), never as an accent bar on cards.
- Buttons are not pills. M3 Expressive shape tokens give rounded rectangles at rest that morph squarer when pressed. Selecting a basket chit uses shape morphing.
- Every state is shown as a word plus an icon, never by colour alone. Touch targets are 48 dp or more. Font scaling to 200% must not break the chit.
- Light and dark themes. The delivery app defaults to light.
- Every simulated input carries a visible "Simulated" tag. Timings are only those the planner really measures.

## Status and what follows
- Done: rendered in Claude Design (one follow-up, `FOLLOWUP-1.md`), exported, logo chosen, tokens written (`design/tokens.json` v2.0.0), ADR-021 written.
- Next: prompt 18 bundles the fonts and builds the launcher icons; every screen prompt (19 to 30) builds to the boards.
