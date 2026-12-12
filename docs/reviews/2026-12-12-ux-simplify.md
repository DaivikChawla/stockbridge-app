# Judge-first UX review: make Stockbridge easy to understand cold (12 Dec 2026)

**Branch:** `p33c-judge-ux`. Review only: no app code was changed.

**Brief from Daivik:** on first use the product is too hard to understand. There are too many options, too much text, and "Simulated" tags everywhere. Make it friendly to a hackathon judge with 2 minutes. **No feature may be removed:** hide, group, move behind navigation, shorten or reorder instead.

**Three reviews went in:**
- **Mine:** I walked the dashboard on a private local copy (localhost:3000 and :8000, own Postgres) at 1440 px and 390 px. I reset that local copy, ran the agent and answered the owners. I reviewed the Android apps from `strings.xml`, the Compose code and the repo screenshots, because there is no emulator on this Mac.
- **Codex:** ran with the screenshots and the repo. Saved to `docs/reviews/2026-12-12-ux-simplify-codex.md`.
- **Gemini:** the first run produced nothing. Headless mode refused a shell command it wanted to run. A second run, given the visible text of every page instead, worked. Saved to `docs/reviews/2026-12-12-ux-simplify-gemini.md`; treat it as a text-only review.

**Screenshots** are in `docs/reviews/ux-2026-12-12/`:
- `00` to `11`: every page at 1440 px, in the state the copy was in when I arrived (waiting for owners);
- `12` to `16`: the story from a fresh reset (cold start, after Run agent, the "Answer for owners" sheet, then the pages after the answers);
- `m-*`: 390 px.

---

## Top 5 problems, in plain words

1. **Nothing says what Stockbridge is or what to press first.**
   - The landing page is titled "Route 4, Jayanagar to JP Nagar book".
   - Before a run it offers two equal buttons, "Answer for owners [Simulated]" and "Run agent". After a run, the dark, primary-looking button is a disabled "Waiting for owners' answers", and the one real next step ("Answer for owners") is a secondary outline button. A judge sees ₹0 approved and does not know why or what to do.
   - The one page that explains the product at a glance is Overview: stock at risk, the map, and the refused bread lot. It is hidden under "More".
2. **"Simulated" and "Synthetic" are everywhere.** Most of it comes from a few repeated elements:
   - **Synthetic:** about 42 instances across 11 pages before a run. Three elements cause most of them, shown on every page: a header chip, a sidebar chip, and "(synthetic)" in the distributor's name.
   - **Simulated, before the owners answer:** about 29, mostly one fact (the WhatsApp fallback) repeated per row: 10 on Approvals, 9 on Day book and 6 on Overview.
   - **Simulated, after the owners answer through the demo sheet:** **76 inside page content.** Day book has 30, Documents 12 (one per draft), Approvals 10, Route book 9 (one per stamp), Overview 7 and Delivery 7 (one per stop).
3. **Too much text and repetition.**
   - Day book is 4,646 px tall with 30 entries, 27 of them "Asked". The reminders and the WhatsApp escalations each repeat once per owner.
   - At-risk lots repeats the same 19-word return-window sentence on each row.
   - Approvals repeats "App · WhatsApp · Simulated" and "No answer yet" on nine rows.
4. **Jargon from the paper metaphor and internal names.**
   - Paper metaphor: "book", "Fold A / Fold B", "Unfold again", "Cutting close", "stamps".
   - Internal names: "Without and with", "Route twin", "Day book" and "Recoveries".
   - A judge must decode the words before seeing the idea.
5. **Visible rough edges, and a long click path to the outcome.**
   - Day book's Recoveries section shows nine rows of "Recovered from to .", with empty values (`daybook.recovered` in `en.json`).
   - The "Answer for owners" sheet needs nine separate taps before anything happens, so the payoff is hidden behind a chore: plan v2, credit notes, invoices and the van route.
   - The shop app's Home is still the placeholder. Its code comment reads "Prompt 20 builds the real one". It shows a static card and five links, not what the owner needs to do.

## The first 2 minutes for a judge

The live site is shared, so its state moves as judges click. Every piece of guidance below must make sense in all three states: **before a run**, **waiting for owners**, and **plan done**.

**Sign-in (0:00 to 0:15)**
- One line under the form: "Demo data. Sign in as Nanda (distributor) with 9000000001, code 123456."
- One "Continue as Nanda (distributor)" button that fills both steps. The demo OTP still runs underneath.
- The accountant moves under "Other demo sign-ins".

**Dashboard, first screen (0:15 to 1:30)**

The route book stays the landing page.
- Under the title, one sentence says what the product is: "Stockbridge finds stock that will expire on this route and moves it to a shop that will sell it, with both owners' yes."
- Below it, a "Start here" line that changes with the state. It is one sentence and one primary button. It has no numbered circles, pills or eyebrow labels (AGENTS.md section 6).

| State | Sentence | Primary button |
|---|---|---|
| Before a run | "5 lots worth ₹5,018 won't sell in time. Let the agent plan." | **Run agent** |
| Waiting for owners | "The agent asked 7 owners. In the demo you answer for them." | **Answer for owners** (Simulated) |
| Plan done | "Approved. The van and the drafts are ready." | **See the van route**, with a text link "See the drafts" |

- The disabled "Waiting…" button disappears; the state is in the sentence instead.
- In the "Answer for owners" sheet, two choices sit at the top: **"Say yes to all"** and **"One shop takes fewer (shows the re-plan)"**. All nine per-question controls stay below.

**After answers (1:30 to 2:00)**
- The route book shows the stamps and "How the plan changed".
- The primary button leads to Delivery (stops in order) and Documents (credit note, invoice and brand claim drafts).
- Impact and evals is one click away for the proof.

**Shop app (judge signs in as 9000000101)**
- Onboarding keeps its consent pages; they are a product rule.
- The judge then lands on a Home that answers "what do I do now":
  - an offers waiting line, for example "2 stock offers from Nandi Distributors", that opens Requests;
  - today's bills;
  - one **Start counter** button.
- Khata, Reorder, Weekly report, Manual mode and Settings stay in a "More tools" group below.

**Delivery app (judge signs in as 9000000003)**
- The Today screen is already clear.
- Lead the plan-change banner with the change ("Sri Sai Super Mart: Horlicks now 5, was 6"), and put "Route v5 is in" in the details.

---

## Change list

**Size:** S is under half a day, M is about a day, L is more.

**Priority and timing:**
- **must** fits before the 14 Dec submit target. It is strings, nav config, seed or a small component change.
- **should / could** waits until after 15 Dec or before the 27 Dec finale. This follows the "polish after selection" priority.
- No motion changes are proposed (ADR-039 and the Glide choice stand).

### Dashboard (web)

| # | Where | Change | Why | Size | Priority | Feature kept: how |
|---|---|---|---|---|---|---|
| D1 | Shell header and sidebar footer | Remove the per-page "Synthetic" chip and the sidebar "Synthetic" chip. Add one quiet "Demo data" note in the header that links to Settings → Simulated (that tab already exists). | About 33 repeated chips; the label still shows on every page, once. | S | must | The data label stays visible on every page, and the full list is one click away. |
| D2 | Seed `backend/app/seed/load.py:189` | Rename "Nandi Distributors (synthetic)" to "Nandi Distributors". | It repeats in the sidebar, Overview, Settings and the PDFs. Checked: the seed's safety guard reads `distributor.is_synthetic` (`load.py:164-169`), not the name, so the rename is safe. Update the assertion in `test_seed_twin.py:76`. | S | must | Same tenant, same data, and the D1 header note says it is demo data. |
| D3 | Approvals table, Channel column | Drop the per-row "Simulated" chip after "WhatsApp". Label the column header once: "Channel (WhatsApp is simulated)". | Nine identical tags. | S | must | WhatsApp is still shown on each row and still labelled. |
| D4 | Day book, Overview "What the agent did", and the approval history | Drop "(Simulated: no message leaves the server)" from each entry. One line above the feed: "WhatsApp messages are simulated; none leave the server." | 9 repeats on Day book and 6 on Overview. | S | must | Every escalation entry remains. |
| D5 | Route book stamps, Delivery stops, Documents list | Remove the per-stamp, per-stop and per-draft "Simulated" chips. Keep one note on the "Approved to move" figure ("includes demo answers"). Keep one line on each draft PDF ("Made from demo answers"). | 28 tags after one demo answer round. Provenance stays where a number or a document could be mistaken for real. | S–M | must | Stamps, stops and drafts are unchanged. Provenance moves to the total and the document. |
| D6 | Route book, top | Add the one-sentence product line and the state-aware "Start here" sentence. The next action becomes the primary button; the disabled "Waiting…" button goes. | A judge cannot tell what to do or what happened. | M | must | Run agent and Answer for owners both stay. Only which one looks primary changes. |
| D7 | "Answer for owners" sheet | Add "Say yes to all" at the top. | Nine taps before any payoff. | S | must | Every per-question Yes / Only N / No stays. |
| D8 | Day book, Recoveries | Fix the empty `{from}`/`{to}` values, or hide rows with no endpoints. | "Recovered from to ." reads as broken. | S | must | The Recoveries section stays. |
| D9 | Sidebar labels (`web/messages/en.json` `nav`) | Rename:<br>- "Without and with" → "What-if";<br>- "Day book" → "Agent log";<br>- "Route twin" → "Stock by shop";<br>- "Impact and evals" → "Results". | Decodable at a glance. | S | must | Same pages and routes; only the labels change. |
| D10 | Sidebar grouping (`nav.ts`) | Main group follows the story: Route book, Approvals, Documents, Delivery. "More" holds At-risk lots, Agent log, Overview, Stock by shop, What-if and Results. | The story (plan → approve → paperwork → van) is visible in the nav. At-risk lots is already listed on the route book. | S | should | Every page stays in the sidebar. |
| D11 | Sign-in | Merge the "Simulated OTP" chip and the "Demo: …" line into one line. Add "Continue as Nanda (distributor)". The accountant moves under "Other demo sign-ins". | Typing two numbers is a cold-start hurdle. | S–M | should | The OTP form and the accountant sign-in stay. |
| D12 | "Answer for owners" sheet | Add "One shop takes fewer (shows the re-plan)". | Shows the agent's memory and re-plan in one tap. | M | should | The per-question controls stay. |
| D13 | Day book feed | Group each outreach batch into one row that expands: "Asked 7 owners · 9 questions", "Reminded 9", "WhatsApp 9". | 27 of 30 entries are "Asked"; it buries Saw, Refused and Planned. | M | should | Every entry is still there when the row is expanded, and the filter tabs stay. |
| D14 | At-risk lots, "What the agent does" column | Keep the short action ("Take back", "Clearance", "Brand claim"). Put the explanation once, in a legend above the table or a tooltip. | The same sentence repeats on each row. | S | should | The explanation stays, once. |
| D15 | Route book wording | Rename:<br>- "Fold A / Fold B" → "6 to Manjunatha", "3 to New Hira";<br>- "Unfold again" → "Replay";<br>- "Cutting close" → "Near expiry";<br>- the title → "Route 4 plan" (route name in the header). | The paper look stays; the words stop needing decoding. | S | should | The visuals and the replay control are unchanged. |
| D16 | Counts | Use one phrase everywhere: "9 questions to 7 shops". Today Route book says "7 owners" and Overview says "9 waiting". | Mismatched counts undermine trust (Codex). | S | should | Same data. |
| D17 | What-if | Put the "Without vs With" totals first. Collapse "Shop closed" into a select, and put the demand, van-late and shop-closed controls under "Change assumptions". | The 11-shop chip list pushes the result below the fold. | M | could | All three levers stay. |
| D18 | Stock by shop (Route twin) | Default to "Needs action" rows, with an "All items" toggle. Fix the clipped last column at 1440 px. | A wide grid; the last column is cut off. | M | could | The full grid stays, one click away. |
| D19 | Results (evals) | Lead with "−96.4% expired stock (synthetic 40-shop route, 90 days, 5 seeds)". Put "How it was measured" in an expander. | The proof is buried in text. | S | could | Every figure and its source stays. |
| D20 | "Approved to move" provenance | Mark only the moves whose yes was a demo answer, not the whole total (Codex). | Honesty with less noise. | M | could | Same figure, more precise label. |

### Shop app (Android)

| # | Where | Change | Why | Size | Priority | Feature kept: how |
|---|---|---|---|---|---|---|
| S1 | Home (`ShopApp.kt` `HomeContent`; `home_soon_*`) | Replace the placeholder card with:<br>- the offers waiting count (opens Requests);<br>- today's bills (opens Bills);<br>- one **Start counter** button.<br>The five links go under "More tools". | Home is the first screen after onboarding, and today it says nothing about what to do. | M | must if it fits by 14 Dec, else before the finale | Khata, Reorder, Weekly report, Manual mode and Settings stay one tap away. |
| S2 | Stock (`stock_synthetic`), Weekly report (`books_report_synthetic`, `books_report_simulated`) | Drop the "Synthetic sales" chip on Stock. Keep one footer line on the report ("Demo data: sales and UPI payments are simulated"). | Per-screen chips repeat what onboarding already said. The report holds numbers a judge could take as real. | S | must | The report still says where its numbers come from. |
| S3 | Counter "Demo tools" (`counter_simulate`, `counter_send_said`, `counter_app_simulated`) | Keep the "Demo tools" header and "Simulate payment". Drop the extra "Simulated" chip on each bill row made from the panel. Keep it on the bill detail. | Tags belong on the controls that fake an outside system. | S | should | The panel and the bills are unchanged. |
| S4 | Sign-in (`ob_signin_simulated`) | Keep the line. Add a "Fill demo code" chip. | Faster cold start. | S | should | The code is still entered, by the chip. |
| S5 | Onboarding (Data, then Review) | Show "What we keep, and who sees it" as a short summary with "Read more". | Long text before the first real screen. Consent itself is not shortened. | S | could | The full text is still one tap away, and consent stays explicit. |
| S6 | Naming | Use "Stock offers" everywhere: tab "Requests", notification "offer", "Stock chit" (Codex). | One name for one thing. | S | could | Same screens. |

### Delivery app (Android)

| # | Where | Change | Why | Size | Priority | Feature kept: how |
|---|---|---|---|---|---|---|
| R1 | Today header (`rt_synthetic`) | Drop the "Synthetic route" chip from the header. The sign-in demo note and About → Simulated carry it. | One less chip on the one screen a driver uses. | S | should | The label is still at sign-in and in About. |
| R2 | Plan-change banner | Lead with the change ("Sri Sai Super Mart: Horlicks now 5, was 6"), add a "View changed stop" action, and put "Route v5 is in" in the details. | The change matters more than the version number. | S | should | The version stays visible in the details. |
| R3 | Today summary | No change. "7 stops, 3 pick-ups, 4 drops" with stops in order is already clear. | None. | – | – | – |

---

## Where the three reviews agreed and disagreed

**All three agreed:**
- Cut the per-row and per-chip tags down to one global demo label, plus tags only on the controls that fake an outside system, plus one source line per block of numbers.
- Day book is too long and should group its repeated "Asked" entries.
- "Recovered from to ." must be fixed.
- The landing page needs a clear next step.
- The shop Home is a dead end and needs a next action.
- Jargon ("Without and with", "Fold A/B", "Day book") should be renamed.

**Codex and Gemini both raised, and I had not:**
- A one-click demo sign-in.
- A preset in the owners sheet that shows the re-plan (adopted as D12; I had only "yes to all").

**Codex only:**
- Mismatched owner and question counts (adopted, D16).
- Provenance should mark only the affected moves (adopted as "could", D20).
- Retitle the landing page "Today's stock plan" (I chose "Route 4 plan" to keep the route name).
- Rename the Twin to "Stock by shop" (adopted).

**Gemini only:**
- Make **Overview** the landing page, with a 3-step progress bar across the top. **Rejected:**
  - a numbered stepper is close to the banned "numbered circles" decoration;
  - prompt 28 chose the route book as the place a judge watches the agent;
  - the state-aware sentence in D6 does the same job with less.

  Linking from the route book to Overview stays possible.
- Hide "Answer for owners" until questions exist. **Partly adopted:** D6 makes it non-primary before a run, but it stays visible. Hiding it changes the demo script.
- A date mismatch between the delivery app and the dashboard. **Rejected:** it came from an older repo screenshot (8 Dec). Both read the same server "today".

**Disagreement on nav:**
- Gemini wanted Overview, Documents and Delivery in the main group.
- Codex wanted "More" expandable.
- I propose D10: the main group follows the story, and nothing leaves the sidebar.

---

## The "Simulated" rule: lightest honest version

**Principle:** label the *data* once, label each *fake outside system* where you touch it, and label *numbers* only where they could be read as a real-world claim.

| Layer | Where | What it says |
|---|---|---|
| Data, once | Dashboard header (every page), the three sign-in screens, the shop and delivery "About" | "Demo data". It links to the full list (Settings → Simulated on web; About → Simulated in the apps). |
| Fake outside systems, at the control | "Answer for owners" button and sheet; "Simulated Tally export"; sign-in code line; shop Counter "Demo tools" and "Simulate payment"; the WhatsApp channel column header and one line above each feed that shows escalations | "Simulated" |
| Numbers that could be read as claims | Results (evals): each figure keeps its source and N. What-if keeps "Indicative: assumes every owner says yes". The "Approved to move" total notes "includes demo answers". Draft PDFs carry "Made from demo answers". The shop weekly report has one footer. | Source, or "Synthetic" / "Indicative" |
| Dropped | Per-page "Synthetic" chips, the sidebar chip, "(synthetic)" in the seed name, per-row WhatsApp tags, per-entry "(Simulated: …)" text, per-stamp, per-stop and per-draft chips, the shop Stock "Synthetic sales" chip, the delivery "Synthetic route" chip | – |

**Effect:** about 118 tags on the dashboard after one demo round (76 Simulated plus about 42 Synthetic) fall to about 8 to 10. The README "Simulated integrations" table stays the full list.

### Draft DECISIONS entry (for Daivik to approve; not added)

> ## ADR-0NN (next free number at merge): Label simulations once per surface and at the fake control, not on every row (task 33c)
>
> **Status:** proposed, needs Daivik's approval. **Amends** AGENTS.md section 5, "Label every simulation", and README lines 225 and 325 ("Each one shows a visible 'Simulated' tag where it appears").
>
> **Context.** Judges open the product cold. A 12 Dec review counted about 118 "Simulated" and "Synthetic" tags on the dashboard after one demo round: 30 on the Day book alone, 12 on Documents and one per delivery stop. They hide the product and read as noise. Everyone knows the prototype runs on demo data.
>
> **Decision.** A simulation is labelled honestly at three levels, and nowhere else:
> 1. **Data:** one "Demo data" note on every dashboard page header and on each sign-in screen. It links to the full list in the app (Settings → Simulated on web; About → Simulated on Android).
> 2. **Fake outside systems:** a "Simulated" tag on the control that fakes the system: the sign-in code, "Answer for owners", the Tally export, the shop's "Demo tools" and "Simulate payment", and the WhatsApp channel (once per table or feed, not per row).
> 3. **Numbers:** a source or a "Synthetic"/"Indicative" label wherever a figure could be read as a real-world claim: evals, what-if, the approved total and draft documents made from demo answers, and the shop's weekly report.
>
> Per-row, per-entry, per-stamp, per-stop and per-page chips are removed. The README "Simulated integrations" table remains the complete list. "Never invent numbers" is unchanged.
>
> **Consequences.** AGENTS.md section 5 changes to: "Label every simulation: each mocked integration is tagged 'Simulated' on the control that fakes it and listed in the README; demo data is labelled once per surface; numbers that could be read as real carry their source." README line 325 changes to match. No feature, control or data is removed.

---

## Counts used in this review

Measured with Playwright on the local copy, 12 Dec 2026.

**Before a run (whole page, including the sidebar):**
- Simulated: login 1, Route book 1, Approvals 10, Day book 9, Documents 1, Overview 6, Settings 1.
- Synthetic: 3 per page from the header and sidebar, plus Evals +5, Overview +2, Documents +1, Settings +1.
- Indicative: What-if 1. Measured: Evals 7.

**After one round of demo answers (page content only; the sidebar adds 2 Synthetic per page):**

| Page | Simulated | Synthetic | Other |
|---|---|---|---|
| Route book | 9 | 1 | |
| At-risk lots | 0 | 1 | |
| Approvals | 10 | 1 | |
| Day book | 30 | 1 | |
| Delivery | 7 | 1 | |
| Documents | 12 | 1 | |
| What-if | 0 | 1 | Indicative 1 |
| Evals | 0 | 6 | Measured 7 |
| Overview | 7 | 3 | |
| Route twin | 0 | 1 | |
| Settings | 1 | 2 | |

**Word counts, page content:**

| Page | Words |
|---|---|
| Day book | 913 |
| Route twin | 707 |
| Overview | 359 |
| Evals | 304 |
| Documents | 246 |
| Route book | 234 |
