# Claude Design prompt: the final direction (5 Dec)

## How to run it
- **Where:** a new Claude Design project. Pick the **newest Opus** at the **highest** effort.
- **Attach** the 7 files in `design/v2/final/refs/`:
  - `bahi-1-identity`, `bahi-2-counter`, `bahi-3-chit`, `bahi-4-book`;
  - `crease-1-split`, `crease-2-label`, `crease-3-counter`.
- **Also attach** the 5 product photos in `design/v2/final/refs/packs/`. They are the approved pack shots that the real app will use.
- **Attach nothing else.** No HTML exports and no other directions, because Opus copies attachments closely; the other directions are described in words.
- **Paste** the text between the rules.
- **Follow-ups:** at most two, from the list at the end.

---

Design the final Stockbridge. My team explored nineteen directions; this is the one we're building, and I want it to feel like it was always one idea, finished and beautiful, not a collage.

**The product.** Stockbridge is an AI agent for small Indian grocery shops (kiranas) and the distributors who supply them.
- **The problem:** the same item can sit on one shop's shelf until it expires while a shop a few streets away keeps selling out of it.
- **What the agent knows:** every shelf on a distributor's van route, when each batch expires and how fast each shop sells it.
- **What it does:**
  - It plans moves between shops before the stock dies.
  - When stock would expire on the next shelf too, it refuses the move and drafts a claim to the brand instead.
  - Owners accept, decline or offer a different quantity. The agent re-plans in under a second without re-asking anyone who already agreed, then updates the driver's route.
- **At the counter:** an old Android phone listens to what the customer asks for. The UPI payment checks the bill. If two baskets could make the amount, the owner settles it with one tap.
- **The demo:** live, in English, in Bengaluru. The shop app runs on a Samsung Galaxy S24, and the dashboard runs on a laptop.

**The world: the paper of the kirana trade.** Everything on screen is an object from that world:
- the shop's ledger (bahi-khata);
- the chit passed between shops;
- the rubber stamp;
- the carbon copy;
- the carton and its shipping label.

The attached Bahi boards are the base. Keep their warmth, ledger rules, stamps, chits and carbon copy. The attached Crease boards bring the carton, the shipping label, real pack photos and huge calm numbers. Join the two into one world and redraw both. Don't paste either one in.

**One type system.**
- **Anek Latin for everything printed:**
  - wide and heavy for headlines and big numbers, with tabular figures;
  - normal width for text, in sentence case;
  - condensed with slashed zero for lot codes like GD-41/A.
- **The agent's own voice:** Kalam, in munim red, for short notes of 12 words at most, large enough to read at a glance.
- **The rule this sets:** printed facts in ink, the agent's judgement in red hand. You always know which is which.
- **Not allowed:** no serif, no cursive body text, no monospace, no small uppercase labels.

**One palette.**
- **Grounds:**
  - paper `#F7F3EA`, lighter than cream;
  - white for the delivery app and for cards;
  - kraft `#E6D3B3`, only on carton objects.
- **Ink and lines:** ledger ink `#1E2230`; rule blue `#C9D3E3`.
- **Accents:**
  - munim red `#D2401E` for the agent's voice, refusals and the one margin rule per page;
  - stamp green `#1E7A4C`;
  - haldi `#D99A1E`;
  - carbon `#3B3F8F` for claim drafts.
- **The four fates.** Every pack carries one, always as a word plus an icon plus a colour:
  - sells in time (green);
  - cutting close (haldi);
  - will expire here (red);
  - no shop can save it, claim (carbon).
- **Dark theme:** a carbon sheet, an ink ground with paper-coloured text.

**What runs through every surface.**
- **The rubber stamp:** Paid, Yes, Only 6, Waiting and Refused. It lands with a spring (scale 1.8 to 0.94 to 1, rotated −14°).
- **The agent's red hand.**
- **Strike and rewrite.** A change is a red line through the old entry with the new one written beside it. A haldi highlight sweeps the changed line and fades; nothing else moves.

**One hero moment per surface. Bring each to life so we can click through it.**
1. **Shop counter.** Two basket chits for one ₹ payment, with the item that differs circled in red pen. Tap one:
   - PAID lands on it;
   - the other slides back and fades;
   - the shelf counts tick down;
   - "Wrong one? Reopen" undoes it.
2. **Shop offer.** A stock chit with a perforated tear edge, the pack photo and a big "How many will you take?" stepper. The button rewrites itself ("Take only 9"), and one red-hand line gives the consequence.
3. **Delivery.** The shipping label:
   - a light ground;
   - a huge quantity;
   - the fold ID and the next stop.
   When the plan changes, the line is struck and rewritten, and the label says what changed in route v3.
4. **Dashboard.** The route as the distributor's master book.
   - **Click a lot and the carton unfolds** into its panels (for example 12 · 8 · 4). Make it beautiful: kraft card, die-cut score lines, a corrugated edge, a short staggered spring with a firm stop. Each owner's stamp lands on its panel after the fold settles. This is the moment the judges should photograph.
   - **On the same paper:**
     - why it refused, as two ruled bars ("15 to clear" against "5 can sell in time", with the rest written in red as "10 to claim") and a carbon-copy claim slip with "Sign and send";
     - the re-plan, as the page revised v1 to v3, the stamps already given staying put, and a total of "Owners asked twice: 0";
     - a side day-book of what the agent saw, decided, refused, asked, heard and re-planned, with "What it remembers about you" (each line removable) and "Plans it crossed out" (each with its reason);
     - a Without and With Stockbridge toggle, with a day stepper that turns the page from Thursday to Sunday and ends on a ledger total.

**How we'll build it, so design for it.**
- **Android:** the shop app and the delivery app, in Jetpack Compose with Material 3 Expressive. Design phones at 360 × 800 dp. The demo phone is a Galaxy S24.
- **Web:** the dashboard, in Next.js with Tailwind and shadcn/ui. Design at 1440 × 900.
- Draw things that map to real components (cards, lists, steppers, toggles, sheets), so every screen can be rebuilt in code and every value becomes a token.
- **Our product rules:**
  - The owner approves every move, order and claim. Documents are drafts until the owner signs.
  - A shop receiving stock never sees another shop's sales.
  - Mocked inputs (UPI in demo mode, WhatsApp) carry a visible "Simulated" tag.
  - Any statistic that isn't from real data is labelled "synthetic".
- **Use the attached pack photos** for the products. Add others in the same style only if you need them.

> **Superseded:** the logo is the st-bridge wordmark (s and t joined by one stroke), not this stamp mark (ADR-021). If you re-run this prompt, replace this paragraph with: "Use the attached st-bridge wordmark from `design/brand/logo/` as the logo; don't design a new one."

**The logo.** Develop Bahi's stamp mark (a bridge arch on the ledger's double total rule) into the final Stockbridge logo. It must work as a stamp, an Android app icon and a favicon.

**House rules.**
- No em dashes in UI copy.
- No pill buttons. Use rounded rectangles that morph slightly squarer when pressed.
- Touch targets of 48 dp or more.
- Never show a state by colour alone.
- Tag simulated inputs "Simulated".
- Use realistic Indian shops, products and rupee amounts of your own.

Also show a small sheet of the type scale, the colours, the stamp set and the four fates, so we can build it.

---

## Follow-ups (at most two)
- **If it drifts toward a collage:** "The [X] still looks like a different product. Redraw it as paper from the same ledger and carton world."
- **If AI default looks creep in:** name the exact one: "Replace the [cream / serif / small uppercase label / pill] in [screen] with the system above."
- **Self-check:** "Look at the dashboard as a judge at the back of a hall, and at the delivery label in midday sun. Fix whatever can't be read."
