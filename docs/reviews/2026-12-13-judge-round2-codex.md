Stockbridge captures kirana sales, predicts batch-level expiry risk, gets both owners’ approval to move stock, then gives the approved pickups and drops to the delivery van.

I used the live dashboard and the connected Galaxy S24; no Android emulator was attached. Most important findings first:

1. **Bug — dashboard owner-answer flow:** after clicking **“Say yes to all 9”**, the panel changed to **“Say yes to all 7”** but the button was disabled while seven unanswered-looking rows remained. It eventually completed, but gave no progress explanation. Show a blocking **“Re-planning 7 remaining answers…”** state and disable/hide stale rows.

2. **Bug — dashboard console:** the live dashboard emitted seven 404s for `.../api/v1/routes/.../plan` during the run. The UI eventually completed, but this is risky in a judge demo. Eliminate the stale-plan fetch/retry or handle it without console errors.

3. **Stuck/confused — shop offer:** after the dashboard answers, Shop Home said **“Stock offers — None waiting”**. I found the sent offers only through the icon labelled **“Recent offers”** on Requests. Add a Home card such as **“Offers settled today — View 3 offers”** and a visible **“Recent offers”** text button on the empty Requests screen.

4. **Confusing route copy — dashboard and delivery:** Stop 1 says **“Pick up 6 Horlicks 500 g, 3 Horlicks 500 g”**; the stop detail shows both as **“Batch B2307.”** A driver cannot tell why these are separate. Group as **“Pick up 9 Horlicks 500 g (B2307): 6 for Manjunatha, 3 for New Hira.”**

5. **Extra first-run step — Shop app:** before sign-in, Shop requires **“Choose your language”**, with two card-like options but no explicit continuation instruction. Make the selected card visibly advance, or add **“Continue in English”**.

6. **Permission timing — Delivery app:** immediately after sign-in, the system asks **“Allow Stockbridge Delivery to send you notifications?”**, before a judge can see the route. Delay this until after the first route view or after a contextual notification-related action.

7. **Permission timing — Delivery app:** the route then presents **“Show where you are”** above the map. This is privacy-respectful, but it delays the first route impression. Keep **“Not now”**, but shorten the explanation and place it as a smaller contextual card after the route summary.

8. **Dashboard wording:** **“Answer for owners”** is clear, but **“For a demo without the owners’ phones. Each answer is recorded as yours”** creates a moment of concern. Rename the action to **“Simulate owner answers”** and make the consequence one short line: **“Demo-only answers; marked Simulated.”**

9. **Dashboard navigation:** the first-time sidebar exposes ten destinations, including **“At-risk lots,” “Agent log,” “Stock by shop,” “What-if,”** and **“Results.”** Keep all features, but collapse **More** by default and expose it after the main five screens.

10. **Naming mismatch:** the deck repeatedly calls the trace a **“day book,”** while the dashboard calls it **“Agent log.”** Use one term consistently, e.g. **“Day book”** with a small descriptor **“Agent log.”**

11. **Route reassurance:** the dashboard ends with **“Approved. The van route and the drafts are ready.”** This is excellent. Add a one-line outcome beneath it: **“7 stops: 3 pick-ups, then 4 drops.”** It connects the agent outcome to the delivery work immediately.

12. **Shop request wording:** **“Stock offers”** sounds like a promotional price offer, not a stock-transfer decision. Rename it to **“Stock requests”** or **“Move-stock requests.”**

13. **Information density:** the dashboard’s **“Lots in this run”** and individual lot detail compete for attention on the same screen. Open the selected lot as a focused drawer/full panel, leaving the list as the overview.

14. **To score higher on T2/C1:** replace the deck’s visible **“Speech on real recorded clips — Pending”** with measured, consented real-shop or realistic field-recording results, including code-mixed speech and latency.

15. **To score higher on T3:** show the complete same-day chain in the video or demo: spoken sale → UPI checksum → twin update → offer on the actual shop phone → delivery confirmation → dashboard update. The current surfaces are strong, but the judge pass did not demonstrate the spoken-sale beginning.

16. **To score higher on E1–E5:** the criteria explicitly expect field evidence. Add consented kirana/distributor interviews, quantified willingness-to-pay or pilot feedback, route-level market sizing, and a measured per-shop operating-cost model. Do not substitute invented testimonials.

17. **Positive first impression:** the dashboard’s **“Start here”** panel worked well. It told me what to press at each state: **“Run agent,” “Answer for owners,”** then **“See the van route.”** Preserve this pattern across the Android apps.