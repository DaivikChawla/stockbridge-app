# CHECKLIST: the prototype-round submission form

**Who submits:** Daivik. Use the current cutoff shown in the submission portal.
**The form:** `docs/round2_requirements.md` (pasted by Daivik on 12 Dec). No length limits were shown; each answer below is about 150 words or fewer.
**Consistency:** every number below is also in the deck (`docs/submission/stockbridge-deck.pdf`) and the README, with the same label. If you change one, change all three. The source of each number is in brackets in the answer, so the judges see it too.

## Before you open the form
- [x] The video is on YouTube (unlisted is fine: anyone with the link can watch it) and its link replaces `<YOUTUBE_URL>` in the README, the deck (slide 12, `docs/submission/deck/deck.html`) and field 11.
- [x] The dashboard is deployed (12 Dec) and its link, https://stockbridge-three.vercel.app, is in the README, the deck and field 10. On submission day, sign in on it once from a private window with Nanda Kumar, 9000000001, code 123456, and check https://stockbridge-api-ur2b.azurewebsites.net/v1/readyz answers `{"status":"ok",...}`.
- [x] The two APKs are uploaded to Google Drive ("anyone with the link"), and the links are filled in the README, the deck (slide 12), and below:
  - Shop APK: https://drive.google.com/file/d/175mPtNpkd84dcJrngC8xJQbm3lJ-o-tB/view?usp=sharing
  - Delivery APK: https://drive.google.com/file/d/15fKk7BplnX4hc1JH1WAXNfQnes_l8es7/view?usp=sharing
- [ ] Daivik makes `https://github.com/DaivikChawla/stockbridge-app` public after reviewing personal email addresses in the historical review transcript. The history scan found no leaked credentials. Open the repo signed out before submitting.
- [x] The deck rebuilt with S24 light-mode screenshots and updated links (`docs/submission/stockbridge-deck.pdf`). Rebuild once more after `<YOUTUBE_URL>` is pasted.
- [ ] Nothing anywhere points to `DaivikChawla/stockbridge` (the frozen Homingo repo) as this project's code.

---

## 1. Theme* (select)
Pick the option for **problem statement 5.1, "Kiranas tie up cash in dead stock while running out of what sells", tagged Agentic AI**. The label probably starts with "5.1" or quotes that title. If the dropdown lists themes rather than problem statements, pick the one that contains 5.1 (or **Agentic AI** if that is how the themes are named).

## 2. Project Title*
```
Stockbridge
```

## 3. Brief Explanation of the Idea*
```
A kirana's stock expires on its shelf while a shop 1 km away, on the same distributor's delivery route, runs out of the same item. Nobody sees both shelves: shop billing apps know what sold but not batches or expiry dates, and distributor software knows batches but not what each shop is selling this week.

Stockbridge is an AI agent that tracks kirana stock just by listening at the counter, and moves stock that would expire unsold to a nearby shop that can sell it in time. A basic Android phone on the counter hears what the customer asks for, once the owner turns listening on with consent (or the owner says or taps the items); the UPI payment confirms the bill, so the owner types nothing. The agent then watches every batch on the route, finds what won't sell in time, and moves it on the van that already visits, after both owners say yes.

India has 1.3 to 1.4 crore kiranas (AICPDF; DPIIT/ONDC). One mid-size distributor (Rs 15 crore of sales a year) loses about Rs 22 to 45 lakh a year to expired stock (vendor estimate: ShelfLifePro, SpireStock), out of a margin of only Rs 3.5 to 5 on every Rs 100 sold (AICPDF).
```

## 4. Describe your proposed solution and what makes it innovative*
```
One agent, three apps, and a person approves every step.
- Shop app (Android): listens at the counter only after the owner turns it on with consent, and turns the spoken order (Hindi, English or a mix, with the phone's own speech recogniser, or Sarvam Saaras v4 as an option in Settings) into a live itemized bill showing each item's price, running total, and quick plus, minus and remove buttons (plus cross-utterance voice cancellations like "Maggi rehne do"). Audio is never stored. The UPI payment amount checks the bill: it saves on its own only when the items add up exactly to what was paid. Pause-cluster matching separates back-to-back customers, a swipeable payment deck keeps recent bills visible when multiple UPI alerts arrive, and cash sales confirm in one tap. Every key screen includes a short "i" info guide so first-time owners understand it immediately.
- Distributor dashboard (web): the distributor's control room for one delivery route. The overview shows the route on a map, each shop coloured by its worst lot, with stock at risk, moves agreed for the next 7 days, owner questions still open and items running out, plus a Run agent button. Stock by shop lists every lot at every shop by batch and expiry, with that shop's selling rate. At-risk lots shows what won't sell in time and what the agent will do with it (take back, clearance or brand claim). Approvals shows who was asked, how, and what each owner answered. Documents holds the drafted credit notes, invoices, clearance bills and brand claims for the accountant to check. What-if compares expiry without and with Stockbridge as demand changes. The agent log shows every step the agent took, and Delivery shows the van's stops in order. Screens update live, and the accountant's login never sees a shop's selling rates.
- Delivery app (Android): the day's pick-ups and drops in order, updated live. The driver counts, the owner confirms.

The agent finds batches that won't sell in time, refuses to move stock that would expire on the next shelf too (it drafts a refund claim to the brand instead), plans the moves with an optimiser (OR-Tools CP-SAT), asks both owners (a receiving shop never sees another shop's sales), remembers every no, re-plans, drafts the credit note and invoice for the accountant, and hands the route to the driver.

What is new: the UPI payment as a check on voice billing (with pause-cluster multi-customer matching and cross-utterance voice cancellations), one view that joins each shop's sales to the distributor's batches, the refusal rule, and moving stock shop to shop on the van that already runs.

Measured: of 224 synthetic counter conversations paid by UPI, 216 became correct bills with no tap, and none was saved wrong without warning (46 would have been without the UPI check). In a one-year synthetic simulation of a distributor with 200 shops, expired stock fell 96% (Rs 24.9 lakh to Rs 0.94 lakh).

Try it: https://stockbridge-three.vercel.app (demo sign-in shown on the login page) | Shop APK: https://drive.google.com/file/d/175mPtNpkd84dcJrngC8xJQbm3lJ-o-tB/view?usp=sharing | Delivery APK: https://drive.google.com/file/d/15fKk7BplnX4hc1JH1WAXNfQnes_l8es7/view?usp=sharing
```

## 5. What tech stacks, tools and dataset did you use?*
```
Android: Kotlin, Jetpack Compose (Material 3 Expressive), Hilt, Ktor, Room (start-up cache and offline outbox), NotificationListenerService for UPI alerts, Firebase push.
Web: Next.js, TypeScript, Tailwind, shadcn/ui, TanStack Query, MapLibre.
Backend: Python, FastAPI, SQLModel on Postgres, Alembic, WebSockets, OR-Tools CP-SAT for planning.
AI: an LLM on NVIDIA NIM that understands spoken orders, paired with a deterministic rule parser (handling Hindi/English quantities, pack prices, and cross-utterance cancellations) that checks quantities and takes over automatically if the model is slow or unavailable. Speech: the phone's built-in speech recogniser by default (free, no per-bill fee), with Sarvam Saaras v4 streaming speech to text (Hindi-English codemix, seeded with the shop's own product names) as an option in Settings that switches live and falls back to the phone's recogniser on its own. The phone's built-in text to speech reads offers and reports aloud.

Data (all synthetic, labelled in the apps): a Bengaluru route (Jayanagar to JP Nagar) with 10 onboarded shops and one onboarding example, 300 generated counter conversations for the capture evaluation, and a one-year simulation of 200 shops on 6 routes. The demo catalogue has 18 Indian products at their pack MRPs, with illustrative pack images. Market figures come from cited public sources including AICPDF, ONDC and CareEdge.
```

## 6. How would this scale or sustain itself beyond the hackathon (business model, scalability)?*
```
Business model (our estimate): the distributor pays about Rs 150 per active shop a month; shops use it free. Brands already spend Rs 200 to 250 per kirana a month to get shops onto digital ordering and billing (ONDC). For a Rs 15 crore distributor with 200 shops, the fee is Rs 3.6 lakh a year against Rs 22 to 45 lakh lost to expiry (vendor estimate: ShelfLifePro, SpireStock), so cutting that loss by just 8 to 16% pays for it; in our simulation of this distributor the saving was about Rs 22 lakh a year net of clearance discounts, 6 times the fee (synthetic). We start with distributors selling over Rs 10 crore a year, where the saving is largest; smaller ones can pay a share of the stock actually moved. If 30% of India's kiranas join, that is about Rs 702 crore a year in fees (our estimate).

Scale: each plan covers one delivery route. At 30 shops per route, 1,000 routes serve about 30,000 shops. The phone's built-in speech recogniser has no per-bill fee. Our indicative server estimate is Rs 1 per shop per month at 1,000 shops, excluding hosted speech. JanAI Café helpers can earn a per-shop fee for setup and offer ongoing support.
```

## 7. Did you talk to any MSME owners or users while building? What did you learn and how did it contribute? (NA if no)*
```
Yes. We spoke in person with 4 kirana store owners and showed them the working demo. We asked one simple question first: does stock really expire on your shelves, and does it cost you? Most said yes, it happens often. Only some brands' distributors take expired stock back and refund it; for everything else, the owner quietly absorbs the loss. That loss is exactly what Stockbridge targets, and they were keen to see it fixed. Their reactions to the product varied, which made the feedback useful. Two were sceptical of the idea until they saw the demo, and then came round. One was enthusiastic from the start and went through every feature with us. One was not convinced and turned it down. Alongside these conversations, our framing draws on the official problem-statement booklet (5.1), public statements by the All India Consumer Products Distributors Federation (AICPDF) as reported by KNN, Outlook Business, Madhyamam and South First, and ONDC's FY25-26 newsletter.
```
The team talked to 4 kirana stores (Daivik, 16 Dec). Add places, quotes or findings only as the team gives them; never invent any. Sources: `docs/research/MARKET.md`.

## 8. Presentation upload (PPT/PDF)
Upload `docs/submission/stockbridge-deck.pdf` (12 slides). The PDF has searchable text and clickable demo links.

## 9. GitHub Repository Link*
**Decided (16 Dec):** make the main repository (`DaivikChawla/stockbridge-app`) public so judges can see the full commit history, PRs, CI runs, and reviews. Full git-history secret scan passed with zero real keys. Never paste `DaivikChawla/stockbridge` (the frozen Homingo submission).
```
https://github.com/DaivikChawla/stockbridge-app
```

## 10. Deployed Application Link (optional)
```
https://stockbridge-three.vercel.app
```
Sign in as Nanda Kumar, 9000000001, code 123456 (Simulated; the sign-in page prints it). The API behind it is https://stockbridge-api-ur2b.azurewebsites.net (Azure App Service, Postgres on Supabase). Open the link signed out just before submitting and paste it only once it loads. Field 4 ends with the same link and points to the sign-in shown on the login page.

## 11. Demo Video Link (a publicly accessible YouTube URL)
```
https://youtu.be/YfO_T80Ujsg
```
One command fills it everywhere and rebuilds the deck PDF: `scripts/set-youtube-link.sh <link>`. Unlisted counts as accessible by link. Before pasting, open it in a private window, signed out, to check it plays.

---

## Open placeholders (1 blank left)
The dashboard, repo, and both APK links are filled. Only the YouTube demo video link remains:

| Placeholder | Where | Waiting on | Who |
|---|---|---|---|
| `<YOUTUBE_URL>` | README, deck slide 12, field 11 | Final `F02.mp4` + voice-over clips, Remotion `render:final`, YouTube upload | Daivik, Amogh |

## After submitting
- [ ] Save a screenshot of the confirmation in `docs/submission/`.
- [ ] Tag `v1.0-prototype-submission` on main.
- [ ] Tell the team.
