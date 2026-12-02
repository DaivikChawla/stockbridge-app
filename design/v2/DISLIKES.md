# What is wrong with the current look

Written from the four screenshots in `design/v2/anti-refs/`:
- `shop-home-light.png`: Shop app Home boards.
- `shop-counter-outcomes-light.png`: Counter, one-tap question and outcomes.
- `dashboard-overview-mock-light.png`: dashboard Overview mock-up.
- `web-overview-1440-light.png`: the dashboard as built (prompt 27).

The team's verdict: they read as mock-ups, not a shipped product. This file explains why, specifically, so no direction repeats it.

## 1. One beige for everything
- On Shop Home, three surfaces are all cream paper a few percent apart: the page, the cards and the nav bar.
- The edge of the sales card is almost invisible. The "आपका जवाब चाहिए" card, the bread warning, Khata and the reorder row sit on the same tone as the page around them.
- With no figure and ground, the eye has nowhere to land. On a projector or a phone in daylight the whole screen becomes one flat cream rectangle.
- The dashboard does the same at 1440 px: sidebar, page, KPI strip and panels are all paper. Only thin hairlines separate them.

## 2. The most important thing is the quietest
- **The one-tap question.** The two answers (₹10 and ₹20) are pale grey-lavender boxes on a beige sheet. The scrim behind turns the counter a muddy brown-grey. The single decision the owner must make has the lowest contrast on the screen.
- **The refusal card.** This is the agent's best moment of judgement. It is a pale teal strip that looks like a default "info" alert.
- **The re-plan.** "Only 3", the wow moment, is not on the Overview at all. It lives in a column of trace text that is cut off at the bottom.

## 3. Flat type hierarchy
- One family (Noto Sans) in two weights. The sizes are close together.
- Only the rupee totals (₹4,820, ₹30, ₹5,018) have presence.
- Headings like "आपका जवाब चाहिए", "Needs you" and "What the agent did" are barely bigger than the body text, so labels, headings and sentences compete.
- In the built trace, six "Ask" steps in a row share the same heading, time and paragraph style: a wall of text.

## 4. Every card has the same weight
- On Shop Home, the request, the expiring bread, Khata and Thursday's order are four boxes with the same radius, padding, tone and text size. An urgent return and a routine link look equally important.
- On the dashboard, the five KPI cells use the same number size. ₹5,018 at risk looks no more important than "2 stock-outs".
- The refusal card, the KPIs, the map, Needs you and the trace all shout at the same volume.

## 5. It looks like a wireframe
- **Lines and rows read as form fields.** Line items (1× सर्फ़ एक्सेल ₹20) are beige boxes with text: a form, not a bill.
- **Status cards look like stock alerts.** Saved is a pale green box, "doesn't add up" is a pale pink box, the mic warning is a pale yellow box. They are generic alert components.
- **The controls look unstyled.** The Auto/Manual switch is two outlined capsules, one tinted. The only filled buttons are small navy pills.
- **The mock-up map is a diagram.** Beige streets on a grid with navy lines and tiny pins. Shop names collide with the lines ("Arora·Kirana", "Bansal·Kirana").
- **The built map is unbranded.** It is a grey OpenStreetMap with 24 px pins, and a truncated label: "Sharma General St…".

## 6. Nothing ownable
- No product imagery anywhere: Horlicks, Parle-G and Surf Excel are only words, in an app about packs on shelves.
- No graphic device, no signature shape, no memorable moment. Swap the logo and it could be any Material template.
- The only saturated colour is the red logo. Ink blue on cream reads as "old ledger", not as a confident 2026 product.

## 7. Small things that say "prototype"
- **Broken-looking button.** The built Overview's main button is a disabled, greyed blue pill ("Waiting for owners' answers"). It looks broken, not waiting.
- **Layout bug.** The built sidebar's beige stops at about 1000 px, and white shows below it.
- **Empty panel.** A large empty area sits under the built route map, inside the panel.
- **Wrong-looking times.** The built trace shows "12:55 am", a seed artefact that no real distributor would see.
- **Annotations on the boards.** The board notes (motion, states) sit beside the phones. Judges never read them, so the motion ideas never reach the product.

## What to keep
- The voice and the copy.
- The en, hi, pa rules and Latin digits.
- Tabular money.
- The 48 dp targets and the one-primary rule.
- Status as icon plus words.
- The honest Synthetic and Simulated tags.
