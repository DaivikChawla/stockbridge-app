# CHECKLIST: the prototype-round submission form

**Deadline:** 15 Dec 2026, 11:59 PM IST. **Internal target:** 14 Dec. **Who submits:** Daivik.
**The form:** `docs/round2_requirements.md` (pasted by Daivik on 12 Dec). No length limits were shown; each answer below is about 150 words or fewer.
**Consistency:** every number below is also in the deck (`docs/submission/stockbridge-deck.pdf`) and the README, with the same label. If you change one, change all three. The source of each number is in brackets in the answer, so the judges see it too.

## Before you open the form
- [ ] The video is on YouTube (unlisted is fine: anyone with the link can watch it) and its link replaces `<YOUTUBE_URL>` in the README, the deck (slide 12, `docs/submission/deck/deck.html`) and field 11.
- [x] The dashboard is deployed (12 Dec) and its link, https://stockbridge-three.vercel.app, is in the README, the deck and field 10. On submission day, sign in on it once from a private window with Nanda Kumar, 9000000001, code 123456, and check https://stockbridge-api-ur2b.azurewebsites.net/v1/readyz answers `{"status":"ok",...}`.
- [x] The two APKs are uploaded to Google Drive ("anyone with the link"), and the links are filled in the README, the deck (slide 12), and below:
  - Shop APK: https://drive.google.com/file/d/175mPtNpkd84dcJrngC8xJQbm3lJ-o-tB/view?usp=sharing
  - Delivery APK: https://drive.google.com/file/d/15fKk7BplnX4hc1JH1WAXNfQnes_l8es7/view?usp=sharing
- [x] Repo decision updated (16 Dec): flip `https://github.com/DaivikChawla/stockbridge-app` to Public (full commit history is proof of work; full git-history secret scan passed with zero real keys). Link filled in README, deck slide 12, and field 9.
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
- Shop app (Android): listens at the counter only after the owner turns it on with consent, and turns the spoken order (Hindi, English or codemix via Sarvam Saaras v4 with automatic on-device speech fallback) into a live itemized bill showing each item's price, running total, and quick `+`/`-`/remove controls (plus cross-utterance voice cancellations like "Maggi rehne do"). Audio is never stored. The UPI payment amount checks the bill: it saves on its own only when the items add up exactly to what was paid. Pause-cluster matching separates back-to-back customers, a swipeable payment deck keeps recent bills visible when multiple UPI alerts arrive, and cash sales confirm in one tap. Every key screen includes a clean `i` info guide so first-time owners understand it immediately.
- Distributor dashboard (web): every shop's stock on the route, by batch and expiry date, with how fast each shop sells it.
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
AI: an LLM on NVIDIA NIM that understands spoken orders, paired with a deterministic rule parser (handling Hindi/English quantities, pack prices, and cross-utterance cancellations) that checks quantities and takes over automatically if the model is slow or unavailable. Speech: Sarvam Saaras v4 streaming speech to text (Hindi-English codemix, seeded with the shop's own product names) by default in the prototype, with automatic zero-cost fallback to the phone's built-in speech recogniser and live hot-switch in Settings. The phone's built-in text to speech reads offers and reports aloud.

Data (all synthetic, labelled in the apps): a 10-shop demo route in Bengaluru (Jayanagar to JP Nagar); 300 generated counter conversations for the capture eval; a simulated distributor with 200 shops on 6 routes over a year for the waste test. The catalogue uses real Indian product names with indicative MRPs; pack pictures are AI-generated look-alikes. Market figures come from cited public sources (AICPDF, ONDC, CareEdge and others). No real shop's data is used.
```

## 6. How would this scale or sustain itself beyond the hackathon (business model, scalability)?*
```
Business model (our estimate): the distributor pays about Rs 150 per active shop a month; shops use it free. Brands already spend Rs 200 to 250 per kirana a month to get shops onto digital ordering and billing (ONDC). For a Rs 15 crore distributor with 200 shops, the fee is Rs 3.6 lakh a year against Rs 22 to 45 lakh lost to expiry (vendor estimate: ShelfLifePro, SpireStock), so cutting that loss by just 8 to 16% pays for it; in our simulation of this distributor the saving was about Rs 22 lakh a year net of clearance discounts, 6 times the fee (synthetic). We start with distributors selling over Rs 10 crore a year, where the saving is largest; smaller ones can pay a share of the stock actually moved. If 30% of India's kiranas join, that is about Rs 702 crore a year in fees (our estimate).

Scale: it grows one delivery route at a time. Each plan covers one route, so 1,000 routes is about 30,000 shops, with more servers added as routes join. Speech costs us nothing: the phone's own free speech recogniser turns the counter talk into text, so the main running cost is servers (about Rs 1 a shop a month at 1,000 shops, indicative). JanAI Cafe helpers can set up shops for a per-shop fee, which creates local part-time work.
```

## 7. Did you talk to any MSME owners or users while building? What did you learn and how did it contribute? (NA if no)*
```
NA. We have not interviewed MSME owners yet; the problem framing comes from desk research: the official problem-statement booklet (5.1) and public statements by the All India Consumer Products Distributors Federation (AICPDF) as reported by KNN, Outlook Business, Madhyamam and South First, plus ONDC's FY25-26 newsletter. We plan to speak with kirana owners in Bengaluru before the finale.
```
Honest on purpose: the team has not interviewed owners yet. Never add interviews, quotes or counts here that did not happen. Sources: `docs/research/MARKET.md`.

## 8. Presentation upload (PPT/PDF)
Upload `docs/submission/stockbridge-deck.pdf` (12 slides, about 1.6 MB). Use the PDF, not the PPTX: the PPTX is pictures of the slides, so the PDF is sharper and its text can be searched.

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
<YOUTUBE_URL>
```
Unlisted counts as accessible by link. Before pasting, open it in a private window, signed out, to check it plays.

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
