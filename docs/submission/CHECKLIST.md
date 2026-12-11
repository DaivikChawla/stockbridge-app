# CHECKLIST: the prototype-round submission form

**Deadline:** 15 Dec 2026, 11:59 PM IST. **Internal target:** 14 Dec. **Who submits:** Daivik.
**The form:** `docs/round2_requirements.md` (pasted by Daivik on 12 Dec). No length limits were shown; each answer below is about 150 words or fewer.
**Consistency:** every number below is also in the deck (`docs/submission/stockbridge-deck.pdf`) and the README, with the same label. If you change one, change all three. The source of each number is in brackets in the answer, so the judges see it too.

## Before you open the form
- [ ] The video is on YouTube (unlisted is fine: anyone with the link can watch it) and its link replaces `<YOUTUBE_URL>` in the README, the deck (slide 12, `docs/submission/deck/deck.html`) and field 11.
- [ ] The dashboard is deployed and `<LIVE_DASHBOARD_URL>` is replaced in the README, the deck and field 10. Sign in on it once from a private window with Nanda Kumar, 9000000001, and the code the sign-in page shows.
- [ ] The two APKs are uploaded somewhere a judge can open without a login (a Drive link set to "anyone with the link"), and `<SHOP_APK_URL>` and `<DELIVERY_APK_URL>` are replaced in the README and the deck. A release on a private GitHub repository is **not** reachable by judges.
- [ ] Field 9 decided (options below) and `<REPO_LINK>` filled in.
- [ ] The deck rebuilt after the placeholders change (`docs/submission/deck/README.md`), and the PDF opened once to check.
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
Kiranas tie up cash in stock that expires on their shelf while a shop 1 km away on the same distributor route runs out of it. Nobody sees both shelves: shop apps know what sold but not batches or expiry, and distributor software knows batches but not what each shop sells this week.

Stockbridge joins the two. An old phone at the counter hears the order, and the UPI payment checks it, so item-level sales cost the owner no typing. An agent then watches every batch on the route, finds stock that won't sell in time, and moves it to a nearby shop that will sell it, on the van that already visits, with both owners' approval.

India has 1.3 to 1.4 crore kiranas (AICPDF; DPIIT/ONDC). In April 2026, distributors in Kerala alone had about Rs 5 crore of expired and damaged stock lying uncollected (AICPDF, reported by Madhyamam and South First).
```

## 4. Describe your proposed solution and what makes it innovative*
```
Three surfaces, one agent, and a person approves every step.
- Shop app (Android): hears the order. The UPI amount is a checksum: a bill is saved only when the items add up to what was paid; if two baskets fit, the owner taps one.
- Distributor dashboard (web): a live route twin of every shop's stock by batch and expiry, plus each shop's selling rate.
- Delivery app (Android): the route in order, re-planned live; the driver counts and the owner confirms.

The agent detects at-risk lots, refuses to move stock that would expire on the next shelf (it drafts a brand claim instead), plans moves with an optimiser (OR-Tools CP-SAT) within each shop's budget and selling speed, asks both owners, remembers every no, re-plans, drafts the credit note and invoice for the accountant, and hands the route to the driver.

What is new: payment as a checksum for voice billing, a batch-level route twin joined to shop sales, the refusal rule, and shop-to-shop clearance on the existing van.
```

## 5. What tech stacks, tools and dataset did you use?*
```
Android: Kotlin, Jetpack Compose (Material 3 Expressive), Hilt, Ktor, Room (start-up cache and offline outbox), NotificationListenerService for UPI alerts, on-device speech recognition, Firebase push.
Web: Next.js, TypeScript, Tailwind, shadcn/ui, TanStack Query, MapLibre.
Backend: Python, FastAPI, SQLModel on Postgres, Alembic, WebSockets, OR-Tools CP-SAT for planning.
AI: an LLM on NVIDIA NIM to parse speech into catalogue items (a rule parser takes over when it is slow or down); Sarvam Saaras speech to text with catalogue keyterms; Sarvam Bulbul text to speech. Built with Claude Code; plans and code reviewed with Codex and Gemini.

Data (all synthetic, labelled in the apps): a 10-shop demo route in Bengaluru (Jayanagar to JP Nagar); 300 generated counter conversations for the capture eval; a simulated 40-shop, 90-day route for the backtest. The catalogue uses real Indian product names with indicative MRPs; pack pictures are AI-generated look-alikes. Market figures come from cited public sources (AICPDF, ONDC, CareEdge and others). No real shop's data is used.
```

## 6. How would this scale or sustain itself beyond the hackathon (business model, scalability)?*
```
Business model (our estimate, not yet validated with distributors): the distributor pays about Rs 150 per active shop a month; shops use it free. Brands already spend Rs 200 to 250 per kirana a month on digital enablement (ONDC's figure). For a Rs 15 crore distributor with 200 shops, the fee is Rs 3.6 lakh a year against an expiry loss of Rs 22 to 45 lakh (industry estimate), so it pays back if losses fall by 8 to 16%. For small distributors it doesn't, so we start with those above about Rs 10 crore turnover. Counting each shop once, the Indian market is about Rs 702 crore a year (our estimate: 1.3 crore shops, 30% reachable, Rs 1,800 a year).

Scale: the route is the unit of planning and locking, so routes never wait on each other; 1,000 routes is about 30,000 shops. Speech is the main running cost (about Rs 80 a shop a month, indicative), so the free on-device recogniser is the lever. JanAI Café helpers onboard shops for a per-shop fee, which creates local part-time work.
```

## 7. Did you talk to any MSME owners or users while building? What did you learn and how did it contribute? (NA if no)*
**On record:** no conversations. The team decided on 26 Nov not to do field interviews (ADR-013 in `docs/DECISIONS.md`); `docs/field/` holds only the template for a chance conversation and the speech-clip script, and no notes. So paste version A.

**Version A (paste this):**
```
NA. We did not interview MSME owners in this round; the team decided early that the time window did not allow field visits. The problem rests on cited desk research instead: the distributors' federation (AICPDF) on uncollected expired stock and thin margins, and competitors' own pricing pages. Because of that, we label our price and market size as our estimates. Talking to kirana owners and one distributor in Patiala is our first step after this round.
```

**Version B (only if a real conversation happened that is not on record):** first write it up in `docs/field/notes/` from `docs/field/notes_template.md`, the same day you paste it. Then fill this in with only what was really said; never a statistic from one conversation.
```
Yes. We spoke to [who: role and shop type, no names unless they agreed] in [locality, city] on [date]. They told us [what they said, in their words]. This changed [the feature or decision it changed]. One conversation is not a study, so we treat it as a direction, not evidence.
```

## 8. Presentation upload (PPT/PDF)
Upload `docs/submission/stockbridge-deck.pdf` (12 slides, about 1.6 MB). Use the PDF, not the PPTX: the PPTX is pictures of the slides, so the PDF is sharper and its text can be searched.

## 9. GitHub Repository Link*
**Not decided: Daivik chooses.** The repository `DaivikChawla/stockbridge-app` is private, and Daivik has decided not to publish it or a public copy, so that competitors can't see the code. The field is required. Options:

| Option | What to paste | For | Against |
|---|---|---|---|
| A. Private link, access on request | The private repo URL, and in an answer above or the README: "The repository is private; we will add the judges' GitHub accounts as read-only collaborators on request." | Code stays private; the judges see a real link | A judge who clicks it sees a 404 until access is given; they may not ask |
| B. Invite the judges' accounts now | The private repo URL, after asking the organisers for the judges' GitHub usernames and adding them as read-only collaborators | Judges see everything, including the history | Needs the usernames before the deadline; each judge must accept the invite |
| C. A docs-only public repository | A new public repo with the README, the deck, the architecture and eval reports, and no source code | Anyone can read it; no code exposed | Not "the code"; judges checking the working prototype may mark it down |

Whatever is chosen, never paste `DaivikChawla/stockbridge` (the frozen Homingo submission): it is not this project.
```
<REPO_LINK>
```

## 10. Deployed Application Link (optional)
```
<LIVE_DASHBOARD_URL>
```
If the deploy isn't up by the deadline, leave it empty rather than paste a link that doesn't load. Add the sign-in hint to field 3 or 4 only if there is room: "Sign in as Nanda Kumar, 9000000001, with the Simulated code shown on the sign-in page."

## 11. Demo Video Link (a publicly accessible YouTube URL)
```
<YOUTUBE_URL>
```
Unlisted counts as accessible by link. Before pasting, open it in a private window, signed out, to check it plays.

---

## Open placeholders
| Placeholder | Where | Waiting on |
|---|---|---|
| `<YOUTUBE_URL>` | README, deck slide 12, field 11 | The footage (`video/FOOTAGE.md`), the Remotion cut (task 33b), the upload |
| `<LIVE_DASHBOARD_URL>` | README, deck slide 12, field 10, `video/FOOTAGE.md` | The server deploy (Azure subscription, or Render as the fallback) and Vercel |
| `<SHOP_APK_URL>` | README, deck slide 12 | The release build pointed at the deployed server (`docs/DEPLOY.md` section 4) and a public download link |
| `<DELIVERY_APK_URL>` | README, deck slide 12 | Same as above |
| `<REPO_LINK>` | Field 9 | Daivik's choice of option A, B or C |

## After submitting
- [ ] Save a screenshot of the confirmation in `docs/submission/`.
- [ ] Tag `v1.0-prototype-submission` on main.
- [ ] Tell the team.
