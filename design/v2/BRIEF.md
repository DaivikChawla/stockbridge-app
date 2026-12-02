# Stockbridge design v2: brief

## The product
An AI agent that moves stock between kirana shops on one distributor's route before it expires.
A counter phone hears the customer's order, and the UPI amount checks the bill: it saves itself or asks one tap.
The agent sees every shop's stock by batch and expiry, refuses moves that only shift the loss, plans the rest, asks both owners, re-plans and sends the route to the van.

## The people
- **Kirana owner** (Sharma General Store): reads numbers well and text slowly; Hindi and Punjabi mixed with English product names.
- **Counter helper:** young; uses Manual mode when busy and answers the one-tap question.
- **Distributor owner** (Gupta Distributors, Route 4): wants at-risk lots, owners' answers and rupees saved.
- **Accountant:** posts draft credit notes, invoices and claims in Tally.
- **Delivery partner:** outdoors, low literacy; follows stops in order and confirms each with a count and the owner's tap.
- **JanAI Café helper:** onboards a shop with the owner's consent and does a weekly stock check.

## The devices
- **Shop app:** a Galaxy S24 on the counter in daylight, mirrored by scrcpy to a projector.
- **Delivery app:** a phone outdoors.
- **Dashboard:** a laptop and a projector.

## The demo moments (CRITERIA.md section C)
1. A customer speaks, the UPI alert arrives, and the bill saves itself.
2. "Surf ₹10 ya ₹20?" is answered in one tap.
3. The agent refuses to move bread with 2 days left and drafts a brand claim.
4. Bansal Kirana accepts "only 3"; the agent re-plans in under a second without asking Sharma again.
5. The delivery app re-orders live; the driver confirms a drop and the dashboard updates.

## Rules we keep
- **Voice:** a trusted munim. Polite, exact numbers, simple words. Lead with the item, then the money, then the question.
- **Languages:** every string in English, Hindi and Punjabi. Latin digits in all three.
- **Money:** tabular figures, Indian grouping (₹2,160).
- **Touch targets:** 48 dp everywhere, 64 dp for the delivery main action.
- **Text sizes:** body 16 sp in the shop app. Hindi and Punjabi never below 14 sp, line height 1.5.
- **Status:** an icon and words, never colour alone.
- **Actions:** one filled primary button per screen.
- **Labels:** "Synthetic" on seeded numbers, "Simulated" on anything mocked.
- **Themes:** light and dark.

## Banned (AGENTS.md section 6)
Coloured accent bars on cards. Glow or gradient highlights. Purple or blue gradients. Pill rows of tags as decoration. Uppercase eyebrow labels. Numbered circles and tick bubbles as decoration. Emoji as icons. Generic 3-card feature rows. Lorem ipsum. Placeholder avatars. Em dashes in UI copy.
