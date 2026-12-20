# DEMO_SCRIPT: 3-minute live demo and 5-minute finale

**Status:** v1, 26 Nov 2026 (prompt 01); numbers matched to the seed on 7 Dec (task 31); set in Bengaluru (Jayanagar to JP Nagar) and the projector removed on 5 Dec (task c2). Scope and numbers come from `docs/PRD.md`. Criteria ids are from `playbook/CRITERIA.md`; **C-1…C-7** are its section C demo moments.
Numbers on screen come from the seed (`backend/app/seed/demo_data.py`) and are labelled **Synthetic** where the UI shows them.

## Devices and people

There is no projector. The judges stand at the table and look at the phones and the laptop themselves.

| Device | Runs | Held by |
|---|---|---|
| **Samsung Galaxy S24** | Shop app as **Sri Sai Super Mart** (counter; starts in Manual, mic off) | Daivik (presenter), on a stand at the "counter" |
| **Phone 2** | Shop app as **Manjunatha Provisions** (there is no shop picker: New Hira answers through the dashboard's Simulated sheet, or a fourth phone signed in as New Hira if one is available) | Parv |
| **Phone 3** | Delivery app (driver) | Amogh, after he plays the customer |
| **Laptop** | Dashboard (deployed URL), turned towards the judges | Parv drives; Daivik points |
| **Customer's phone** | Any UPI app, unlocked, payee saved, ₹50 ready | Amogh (customer) |

**Before the judges arrive:** the owner checks the shop's consents in Settings on the S24; seed reset with `scripts/demo-reset.sh` (it checks `/v1/readyz`: database reachable and migrations at head); all phones charged, on the venue Wi-Fi plus a hotspot as backup; UPI app unlocked; the S24 on the counter in **Manual** (the mic is off; Auto starts only on the owner's own Start tap, never by itself); the dashboard signed in again that day (a sign-in lasts 12 hours) and open on the Route book.
**Every fallback is labelled.** If the real UPI payment doesn't arrive in 5 s, Daivik first asks Amogh whether he sent it. **If he did, wait for that real alert** (never add a Simulated bill for a basket that was really paid; if it never lands, say so and reconcile after the demo). **Only if no transfer was made**, Daivik opens the demo panel, picks the matching demo line and taps **Send as a Simulated bill**; the bill shows the "Simulated" tag. Say so out loud. **The next customer waits until that bill shows:** the Simulated bill takes every word heard so far.

---

## The 3-minute live demo (prototype round video and live judging)

Three acts. Times are cumulative. The whole script proves **A7**: the agent acts across shops, a van and documents, and a person approves every step.

### Act 1: the counter (0:00–1:00)

| Time | Who / device | What is said | What appears on screen | Criteria |
|---|---|---|---|---|
| 0:00 | Daivik | "Walk down any road in Jayanagar and you pass kiranas. Each sits on stock that will expire while the shop 1 km away runs out. Nobody sees both shelves. Stockbridge does, starting at the counter." | S24: counter in Manual, mic off | E1 |
| 0:12 | Amogh (customer) → S24 | Daivik: "Can the shop listen while you order?" Amogh: "Yes." Daivik switches to Auto and taps **Start**. Amogh: "Bhaiya, teen Parle-G ek Surf dena." | Chips appear live: Parle-G ×3, Surf Excel ×1 | C1, T2, C-1 |
| 0:20 | Amogh pays ₹50 by UPI | Daivik: "No typing. The UPI payment is the checksum." | Notification lands; bill card **Saved ₹50**: 3 × Parle-G ₹10 + Surf Excel ₹20 | T2, T3, T4, C-1 |
| 0:30 | Parv, laptop | "And the distributor sees it at once." | Dashboard Twin: the new sale line for Sri Sai and Parle-G's batch count drops (selling rates use whole past days, so the rate does not tick) | T1 |
| 0:38 | Amogh → S24 | "Ek Surf, ek Good Day de do." Pays ₹30 | Two fits. One question: **"Surf ₹10 or ₹20?"** with two large buttons | T2, A5, C2, C-2 |
| 0:48 | Daivik taps **₹20** | "Two combinations add up to ₹30, so it asks one tap instead of guessing. On 224 synthetic test bills the checksum cut silently wrong bills from 53 to 1 with our rule parser. That's synthetic data; the eval page says so, and real-clip results appear there once the team's clips are measured." | **Saved ₹30**. Then Daivik taps **Stop**: the mic indicator goes off before anyone else talks | T2, A5, C-2 |

### Act 2: the agent (1:00–1:50)

| Time | Who / device | What is said | What appears on screen | Criteria |
|---|---|---|---|---|
| 1:00 | Parv, laptop | "Now the route. Ten shops from Jayanagar to JP Nagar, one distributor." Clicks **Run agent** | Twin by batch and expiry; "5 lots won't sell before expiry, ₹5,018 at risk" (Synthetic; the total is on **Overview** and in the **Day book**, not on the route book) | A1, T1 |
| 1:10 | Daivik | "First, what it refuses to do. Sri Sai's bread has 2 days left. Moving it just moves the loss. So it refuses, and drafts a claim to the brand instead." | **Refusal card**: "Refused: 2 days left, would expire on the next shelf. Brand claim drafted." | A1, A5, T4, C-3 |
| 1:25 | Parv | "It plans the rest with an optimiser: each shop's budget, selling speed and expiry." | Planner: 9 Horlicks from Sri Sai → 6 Manjunatha, 3 New Hira; Good Day ₹20 as a clearance sale to Manjunatha (and 2 other lots) | A2, T2 |
| 1:35 | S24 and phone 2 | Daivik: "Both owners are asked on their own phones. Manjunatha only sees his own sales, never Sri Sai's." | S24 inbox: "9 × Horlicks 500 g won't sell here before expiry. Return them on Tuesday's visit? Credit note ₹2,160." Phone 2: "6 × Horlicks 500 g… You sell about 3 a week." | A6, C5, A3 |
| 1:45 | Daivik taps **Approve** on the S24 | — | Trace: "Sri Sai Super Mart agreed to give 9 × Horlicks 500 g." | A6 |

### Act 3: the answer, the re-plan, the van (1:50–3:00)

| Time | Who / device | What is said | What appears on screen | Criteria |
|---|---|---|---|---|
| 1:50 | Parv on phone 2 taps **Only N**, enters 3; then on the laptop opens **Answer for owners** (Simulated) and answers the other offers of round 1: Mahaveer **No** to Bournvita, everyone else Yes (New Hira's first 3 Horlicks included) | Parv (as Manjunatha): "Only three." Then: "The other owners answer on their own phones; here I answer for them, and the screen says Simulated. Mahaveer says no." | Phone 2: "Accepted 3"; dashboard approvals all answered, each tagged Simulated | A4 |
| 1:58 | Laptop | Daivik: "Once every owner in the round has answered, it re-plans at once (the trace shows the solve time). New Hira can sell 3 more. And it does **not** ask Sri Sai again; it remembers he already agreed." | Planner round 2; trace: "Re-planning round 2 around the answers", "Sri Sai Super Mart already agreed… not asking again." Request to New Hira for 3 more; Mahaveer's no remembered, Bournvita offered to Raghavendra instead | A4, A5, A1, C-4 |
| 2:10 | Parv answers every round-2 offer on the laptop's **Answer for owners** sheet (Simulated, said out loud): New Hira Yes to 3 more Horlicks, Raghavendra Yes to 4 Bournvita, nothing left pending (or New Hira taps **Approve** on a fourth phone) | "New Hira says yes, so nothing moves without the receiver's yes either." | Commit: draft credit note + fresh invoices in the Documents tab | A6, A3 |
| 2:22 | Phone 3 (Amogh) | Daivik: "The route goes to the driver, and it changes live." | Delivery app: stop list re-orders; New Hira drop highlighted | T1, A3, C-5 |
| 2:35 | Amogh at stop 1 (Sri Sai): ticks the batch and counts each Horlicks line, 3, 3 and 3 (9 in all, one line per move after the re-plan); Daivik taps **Confirm** on the S24 | "Count on the driver's phone, tap from the owner." | Dashboard twin: Sri Sai's Horlicks lot drops; trace "picked up" | T3, T1, C-5 |
| 2:48 | Daivik | "In a separate simulation of a 200-shop distributor over a full year, it cut expired stock by 96% (synthetic backtest). Our proposed pricing: two plans. The distributor pays per connected shop after 2 free months; shops get billing and offers free, and Shop Pro after 2 free months. Stockbridge." | Impact line on the dashboard, **Synthetic** label | T2, E3, C-7 |
| 3:00 | — | end | — | — |

**When to record:** use a plain reset (today). Offers close at the start of the van day, so don't run act 2 in the last hour before a Tuesday or a Thursday.

**If short on time:** drop the 0:30 dashboard tick and the 1:25 planner line. Never drop the refusal, the "only 3" re-plan or the driver confirm.

---

## The 5-minute finale demo (27 Dec, Bangalore Palace)

Same cast and devices. Beats F1–F4 are acts 1–3 above, slightly faster (about 2:30). Then F5–F10.

| Beat | Time | Who / device | What is said | What appears on screen | Criteria |
|---|---|---|---|---|---|
| **F1** | 0:00–0:35 | Amogh → S24 | Hook, then the spoken sale with real UPI (Act 1, 0:00–0:30) | Saved ₹50; dashboard tick | C1, T2, T3, T4, C-1 |
| **F2** | 0:35–0:55 | Amogh → S24 | "Surf ₹10 or ₹20?" one tap | Saved ₹30 | T2, A5, C2, C-2 |
| **F3** | 0:55–1:30 | Parv, laptop | Run agent, refusal card, plan, owners asked | Refusal card; inboxes on S24 and phone 2 | A1, A2, A5, A6, T4, C5, C-3 |
| **F4** | 1:30–2:30 | Phone 2, laptop, phone 3 | "Only 3" → re-plan → New Hira approves → driver re-order and confirm | Planner round 2; delivery re-order; twin update | A3, A4, A5, T1, T3, C-4, C-5 |
| **F5** | 2:30–2:50 | Daivik on S24 | "Every screen is in Hindi too." Switches language in settings | Counter and inbox in हिन्दी | C1, C2 |
| **F6** | 2:50–3:25 | Amogh (now the counter helper) on S24 | "The network drops. The shop doesn't stop." Turns airplane mode on, switches to **Manual**, taps Tata Salt, **Cash ₹28**, confirms. Then airplane mode off | "Offline" banner; bill "Waiting to send"; then "Sent"; dashboard shows the sale | C3, A5, T1, C-6 |
| **F7** | 3:25–3:45 | Parv, laptop | "The accountant gets drafts, never automatic postings." | Documents tab: credit note to Sri Sai, invoices to Manjunatha and New Hira, brand claim for the bread, each "Draft for the accountant"; Tally export tagged Simulated (if built) | A3, A6, C6 |
| **F8** | 3:45–4:10 | Parv on phone 2, signed in as the JanAI Café helper (Shalini M, +919000000004; signed in before the demo) | "A JanAI Café helper can set a shop up." Picks **Sri Venkateshwara Provisions** (seeded, not set up yet), Assisted setup toggle, consent screens read out to its owner (Amogh plays Prakash Nayak and says yes himself), **Load catalogue** (Simulated), then a weekly stock check on one batch | Consent screens with "audio is never stored"; stock check corrects the twin | C4, C5, A6, E5, C6 |
| **F9** | 4:10–4:35 | Parv, laptop | "How good is it? We measured." | Eval page: the parser on the clip-script text, the synthetic capture eval and the backtest, each labelled; real-clip speech results (item F1, silent-wrong rate, sample size) only once they are measured, otherwise shown as pending | T2, C-7 |
| **F10** | 4:35–5:00 | Daivik | "Our proposed pricing: two plans. Distributors above ₹10 crore pay per connected shop after 2 free months; shops get the core free and pay a small fee for Shop Pro once they have saved; helpers earn per shop they onboard." (problem and price lines from `docs/research/MARKET.md`, each cited) | **Impact and evals** page (Synthetic); one market line, **spoken** (the dashboard does not show it): ₹702 Cr a year across India (our estimate, MARKET.md §8) | E1, E2, E3, E4, E5, C-7 |

**Finale rules:** reset the seed between runs. If Lyzr or Bulbul were cut, don't mention them.

---

## Rehearsal checklist (for prompts 31, 32 and 34)
- [x] Seed reset script brings back the exact state above (bread with 2 days left, Manjunatha budget ₹6,240 of ₹8,000 spent): `scripts/demo-reset.sh`; every beat checked by `backend/tests/test_demo_story.py`.
- [x] The demo sale transcripts use "ek surf ek good day" word order, so the one-tap question is about Surf (task 31).
- [ ] A real UPI notification run on the S24 recorded with scrcpy, kept for the video as proof the listener is real.
- [ ] 5 runs of the 3-minute script in a row with no crash (PRD §0).
- [ ] Airplane-mode beat tested on the S24 (the bill waits, then sends). Known: Manual keeps showing "Waiting to send" after the row is sent (follow-up); cue the sync from the dashboard's sale line (Recoveries lists an outbox sale only when it arrives over 2 minutes late, so not in this 35-second beat).
- [ ] The open-mic cue: the S24 starts in Manual; Auto starts only on Daivik's Start tap after the customer says yes; Daivik taps Stop right after "Saved ₹30".
- [ ] Every "Simulated" and "Synthetic" tag readable on the phones and the laptop from where the judges stand.
