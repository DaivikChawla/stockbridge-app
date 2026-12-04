# Independent visual review: 19 design directions for Stockbridge

You are an independent senior brand and visual designer on a review panel.
- **The question is look and feel only:** which visual languages are the most beautiful, distinctive and right for this product?
- **These designs are references,** not finished products. The team will rebuild the screens and features themselves.
- **So ignore function:** missing screens, missing features, buttons that do nothing, how complete the flow is, and how hard it is to build. None of these count for or against a direction.

Nobody has told you which directions the team prefers. Use only the files in this folder.

## The product (for context only)
- **Who it's for:** Stockbridge is an AI agent for small Indian grocery shops (kiranas) and the distributors who supply them.
- **What it does:** it moves stock that is about to expire to the nearby shops that will sell it in time. When no shop can sell it in time, it refuses the move and drafts a claim to the brand instead. The shop owners approve every move.
- **Where it's used:**
  - an Android shop app on a busy counter;
  - an Android delivery app used outdoors;
  - a distributor dashboard on the web.
- **Where it's shown:** a live demo to judges at a national hackathon in Bengaluru.

## What's here
- `boards/<direction>/*.png`: a still image of every board of every direction (19 directions). `MANIFEST.md` lists every file.
- `html/`: the live designs, where the motion shows.
  - `set-1.html`, `set-2.html` and `set-3.html` each hold five directions as boards.
  - `set-4/` holds four directions, one folder each.
- `tools/play.mjs`: run it with `node` to open a design, tap things and capture frames over time. Read the comment at the top for how to use it. Use it to judge **motion and feel**: how things move, land, fade and respond to a tap.
- Write any captures under `shots/`.

## What to do
1. **Look at every direction.** Look at all its boards, and play its motion where there is any.
2. **Score each direction from 1 to 10, on look and feel only:**
   - **Typography:** choice, pairing, hierarchy, how good the numbers look.
   - **Colour and material:** palette, surfaces, texture, light and dark.
   - **Composition:** layout, space, rhythm, balance, how calm or busy it is.
   - **Motion and feel:** how taps, transitions and moments feel. If there's no motion, judge how alive the stills feel.
   - **Character and distinctiveness:** a world of its own that no other entry will have, and whether it feels right for Indian kiranas and distributors without being a cliché.
   - **Logo and identity.**

   Use the whole scale. Don't bunch the scores; separate the great from the good.
3. **Rank all 19** with one line each on why the look and feel ranks there.
4. **Name the best visual elements across all directions:** a type pairing, a palette, a surface, a motion moment, a layout device or an illustration style. Be specific: direction, board and element. Say why each one is beautiful or fitting.
5. **Propose one combined visual language.** Name the base look and what to borrow from which directions. Say where two looks would clash and how to make them one.
6. **Note looks that read as generic AI design** (cream backgrounds, serif with italic accents, small uppercase monospace labels, pill buttons and similar), and say whether each instance earns its place or is a cliché.

Be direct and critical. State what you saw moving in the browser and what you judged from stills only.
