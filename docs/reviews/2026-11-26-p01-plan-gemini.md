# Gemini review: p01-plan (2026-11-26)

**Question:** Does this PRD scope give the strongest possible score on playbook/CRITERIA.md within 14 days for 3 builders using AI agents? What is missing, what is over-scoped, and which demo moments are weak?

**Input:** the prompt 01 plan (first draft) as context, plus AGENTS.md, playbook/CRITERIA.md, playbook/MASTER_WORKFLOW.md and docs/research/MARKET.md read by the reviewer. Run through the Antigravity CLI in plan mode.

**Verdict:** The PRD scope is **over-packed for 14 days** (nothing in Android or Next.js exists yet, and Parv/Amogh only have 7-day Claude trials), while **three high-value judging lines (E3, T2 speech eval, C3)** are currently under-armed.

---

### 1. Critical: Over-Scoped MUST Items Threatening T3 (Working Prototype)

1. **Two movement types in MUST (Journeys `e` and `f`)**
   - **Why it matters:** `T3` (2 pts) requires a crash-free end-to-end flow on the S24. Journey `e` (Sharma → Bansal → School Road, with refusal + re-plan) already proves `A1–A7` and `T4`. Adding a second flow (`f`: shop-to-shop clearance Verma → Sethi with a separate clearance bill) doubles document types, approval UI states, and delivery edge cases.
   - **Change:** Move Journey `f` (clearance) to **SHOULD**. Keep one rock-solid reallocation flow in MUST.

2. **Full JanAI Café onboarding + Tally import in MUST (Journey `h`)**
   - **Why it matters:** `C4` is not in the 3-minute live demo (`C1–C5, C7`), yet building a separate helper onboarding branch + simulated Tally import in Prompt 19 delays Auto/Manual counter mode (`20–21`).
   - **Change:** In MUST, reduce `C4` to a single **"Assisted setup (JanAI Café)"** toggle during onboarding + a one-click **"Load sample catalogue (Simulated)"** button. Keep weekly stock check in COULD.

3. **Running dual STT (`SpeechRecognizer` + Sarvam streaming) in MUST**
   - **Why it matters:** Chaining Android `SpeechRecognizer` into Sarvam streaming in a foreground mic service invites audio-focus conflicts and latency spikes on `C1`/`T3`.
   - **Change:** Commit to **one** primary path in MUST (Sarvam streaming with catalogue keyterms, with **Manual mode** as the `A5` fallback). Remove the dual-engine handoff from MUST.

4. **Non-MUST journeys (`f`, `h`, `j`) written as full PRD tables**
   - **Why it matters:** Journey `j` (reorder within budget) is listed as SHOULD in §2, yet spec'd as a full journey in §3. That creates ambiguity for builders.
   - **Change:** Only write full step/event/failure tables for MUST journeys (`a–e, g, i`). Move `f, h, j` to a 3-line SHOULD appendix.

---

### 2. High: Criteria Gaps (E3, T2, C3, E5)

1. **E3 (Business model) ignores `MARKET.md` §4's own warning**
   - **Why it matters:** `MARKET.md` shows ₹150/shop/month **fails** for ₹2.4 Cr distributors (₹2.7L fee vs. ₹1.2–4.8L total expiry loss) and eats 6–12% of net profit for ₹15 Cr distributors. Leaving this as an "open question" risks `1/2` on `E3`.
   - **Change:** Make **outcome-based pricing** (e.g., % of recovered stock value) or **tiered pricing (>₹10 Cr distributors + brand co-pay per ONDC's ₹200–250/kirana benchmark)** the primary model in the PRD, and validate it in Prompt 05.

2. **T2 (Speech eval) has a calendar deadlock in `MASTER_WORKFLOW.md`**
   - **Why it matters:** Parv's `evals v2` (Prompt 17) is scheduled for **Sat 5 Dec** (his last Claude trial day), but recording real shop speech clips is scheduled for **Sun 6 Dec**. Without real clips by Dec 5, `T2` lacks real-audio eval evidence.
   - **Change:** Record 10–15 noisy Patiala shop clips during **Interviews 1–6 (Fri 27–Sat 28 Nov)** so `evals v2` runs on real audio before Parv's trial ends. Also add an explicit **item F1** target to §5.

3. **C3 (Entry-level Android) settles for 1 point**
   - **Why it matters:** `CRITERIA.md` states: *"Only claim low-end support if tested."* Saying "claim only graceful degradation" caps `C3`.
   - **Change:** Add a mandatory QA check in §5: run the Shop APK on a 3–4 GB RAM budget device (or constrained emulator profile) with throttled network, plus payload-size budget.

4. **E5 (Job creation) leaves `MARKET.md` §9 on the table**
   - **Why it matters:** The PRD flags helper pay as a weak line, even though `MARKET.md` §9 already calculated **₹100 onboard + ₹150 activation = ₹250 CAC, ₹12,750/month part-time** (benchmarked against Paytm Service Agent).
   - **Change:** Pull those exact `ESTIMATE` numbers into the PRD now, then refine them in Prompt 05.

---

### 3. Medium: Weak Demo Moments (`DEMO_SCRIPT.md`)

1. **Beat `C6` (Airplane mode in 5-min finale) can kill screen mirroring**
   - **Why it matters:** Toggling Airplane mode on the S24 during a live demo can drop Wi-Fi ADB/`scrcpy` or confuse the presenter's connection.
   - **Change:** Mandate **USB `scrcpy`** for the finale, and test whether Airplane mode disables any local demo dependencies; keep an in-app simulated network-drop toggle as backup.

2. **Beat `C1` (Live UPI notification) is fragile on stage**
   - **Why it matters:** Real UPI transfers + `NotificationListenerService` parsing can stall on bank OTPs or app lock.
   - **Change:** Practice with a pre-unlocked UPI app on Amogh's phone, and put the labelled **"Simulated payment"** button one tap away in the Shop app's debug/demo drawer so a failure costs < 2 seconds.

3. **Beat `C3` (Refuse bread + brand claim) needs visual punch**
   - **Change:** Don't bury the refusal in an agent trace log. Show a distinct **"Refused — 2 days left (would expire on next shelf) → Brand claim drafted"** card on the dashboard so `T4` and `A1` read in 2 seconds.

4. **Cut-order alignment:** `reorder` is SHOULD in the PRD but missing from `MASTER_WORKFLOW.md` §7's cut order (`weekly report → khata → Lyzr → Bulbul → Punjabi → what-if polish`). Place `reorder` explicitly in that order (recommended: cut before `what-if polish`).
