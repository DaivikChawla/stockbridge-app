I played it as a judge would, with one change: there's no emulator connected, so I used the Galaxy S24 (RZCX10BLLGH). Screenshots are in `docs/reviews/judge-round3/`.

The story mostly holds together. The best moment was turning one shop down: the agent re-planned within seconds and asked a new shop, Raghavendra Stores. But the most important issues are at the joins between the dashboard and the apps.

**Before you rely on the demo:** my answers changed the live data. The run is approved and the shop app's offers are already answered, so you may want to reset the demo. The dashboard was already signed in, so I couldn't test the web sign-in page.

**(a) What I think it does:** Stockbridge watches which batches in kirana shops won't sell before they expire, plans moves to nearby shops that will sell them, gets both owners' yes, drafts the paperwork, and puts the moves on the distributor's van.

**(b) Where I was confused or stuck, (c) what to rename or hide, (e) bugs**

1. **Dead end in step 3 (worst).** After I used "Answer for owners" on the dashboard, the shop app Home said "Stock offers: None waiting. The agent sends one when stock can move." A judge following the steps in order finds no offer. The past offers are only under a small clock icon on the Requests tab. Fix: leave one shop's offer for the phone, or add "Or answer on the shop app (9000000101)" to "Start here". Also show "3 answered today" on the Home card, linking to Recent offers.
2. **Bug: Recent offers don't match the paperwork.** One card says "Horlicks 500 g · Return 3 · Yes to 0" but carries "Credit note CN-104 · ₹720". Another says "Return 9 · Yes to 9" with "CN-101 · ₹1,440", which is 6 × ₹240, not 9. The re-planned yes shows as 0, and the original offer still says 9.
3. **"Return" is the wrong word.** Sri Sai isn't returning stock to the distributor; it's giving it to nearby shops. The dashboard says "give 9 ×". Use "Give 6 to Manjunatha Provisions", the same way "Sell 13 to a nearby shop" is written.
4. **"Say yes to all" is slow and doesn't explain itself.** Answers take about 10 seconds with only a spinner. My final "Say yes to all 1" click seemed to do nothing, then finished on its own. Once everything is answered, the drawer stays open on top of the new "See the van route" button. Disable the button while it works, then close the drawer with a short "Approved" message.
5. **The re-plan is easy to miss.** If a judge clicks "Say yes to all 9" straight away, they never see refuse → re-plan → new shop. Add a hint to "Start here", such as "Try No on one answer to watch it re-plan."
6. **No map for "the van route".** Both the dashboard Delivery page and the delivery app show only a list. MapLibre is already in the stack; a map from Jayanagar to JP Nagar with numbered stops would make this step memorable.
7. **Horlicks is listed twice at stop 1** (dashboard and delivery app): "6 × Horlicks 500 g, 13 × Good Day ₹20 pack, 3 × Horlicks 500 g". Combine it as "9 × Horlicks (6 for Manjunatha, 3 for Raghavendra)".
8. **Plan versions don't match.** The Route book shows v1 and v2, but Delivery says "plan version 5". Use one counter, or drop the version from Delivery.
9. **Jargon on the Route book:**
   - "Fold A / Fold B / Fold C · new in v2" → the shop's name, or "Receiving shop".
   - "Unfold again" → "Replay".
   - "Cutting close" → "Won't sell in time".
   - "Not asked again: Owners who already said yes kept their stamp" → "Yeses kept after re-plan".
10. **Awkward heading.** "Route 4, Jayanagar to JP Nagar book" reads oddly, and the route name appears three times on screen (top bar, heading, sidebar footer). Use "Route book" with the route as a subtitle.
11. **Empty money tiles.** Before anything is approved, the big "₹0 Approved to move" tile is just noise. Hide it until it has a value.
12. **Cryptic draft codes.** The draft codes "INV-101 · CN-101 · CLR-101" mean nothing at a glance. Show "Invoice", "Credit note", "Clearance bill". The "Claim drafted" line on Bread 400 g should link to the claim.
13. **Bug (accessibility):** in the Answer drawer, the − and + buttons are read out as "Only 8" and "Only 9", and the disabled + is also read as "Only 9". Label them "Fewer" and "More".
14. **Bug:** `GET /api/v1/routes/{id}/plan` returns 404 on every load and refresh before a run (7 console errors). Return an empty plan instead.
15. **Three names for one thing in the shop app:** "Stock offers" (Home), "Requests" (tab) and "Recent offers" (history). Pick "Offers".
16. **Too many "Simulated" chips.** Every Recent offers card has its own chip, which ADR-042 rules out ("No per-row or per-page chips"). Label the list once.
17. **The shop app Home never says which shop you are.** Put the shop name under the logo. I assumed 9000000101 is Sri Sai Super Mart only because the offers matched.
18. **Sign-in details (both apps):**
    - "Sent to +919000000101" should be formatted "+91 90000 00101".
    - The code field isn't focused automatically and doesn't sign in at 6 digits.
19. **Delivery app first launch:** it asks for notification permission straight away, with no explanation. The shop app does this well with an "Allow notifications" card. Also, the shop app opened dark and the delivery app light on the same phone.
20. **Delivery app line wrapping and noise:**
    - Units break across lines ("Bournvita 500 / g"); use a non-breaking space.
    - The "Later" chip on every stop except the next one adds nothing.
    - "48 Units to pick up / 48 Units to drop" says the same thing twice; use one "48 units moving".

**(d) What would make me score it higher**

21. **Working prototype (T3):** the 5-minute path never shows the capture half: a spoken or UPI sale becoming a bill and changing a lot. Add one "Simulate a sale" step to "Start here", or a 20-second clip.
22. **Quality of AI (T2):** link "Results" (the eval numbers) from the finished state, for example "How accurate is it? See results". Right now it sits under "More" and a judge won't find it.
23. **Agentic (A1, A4):** make the refusal step visible in the story: "Bread 400 g: refused, it would expire at the next shop too; brand claim drafted". Name the memory too: "Remembered: New Hira said no to Horlicks."
24. **Agentic (A3):** show the actual message the owner received, as text, next to each yes or no on the dashboard.
25. **Problem relevance (E1):** even 3 or 4 quoted kirana conversations would lift this score; today it rests on desk research only.
