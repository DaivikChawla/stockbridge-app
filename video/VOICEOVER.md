# VOICEOVER: the 3-minute prototype video

**Status:** script v2, 14 Dec 2026 (task p47). v2 rewrites beat 1 as a hook plus the product loop, slows beat 3 from about 160 to about 133 words a minute and makes it match the recorded dashboard (New Hira says no; two more shops take the stock), and trims rows in beats 2, 5 and 6 that ran faster than 150 words a minute. The customer's two lines and the counter timing are unchanged, so the F02 take (FOOTAGE.md) still fits. History: v1 12 Dec (33a), 14 Dec (42, 45).
**Length:** 3:00 (our own cap; no official limit was found). 334 narrated words plus the customer's 13.
**Voice:** one team member, calm and plain. Aim for about 135 words a minute; no line is written faster than 150. Leave the pauses marked below: the customer speaks in them.
**Clips:** the IDs (F02, F04 to F09) are in `video/FOOTAGE.md`. The counter is one S24 screen recording with the mic on (F02).

## How to record
- One WAV per beat, named `beat1.wav` to `beat6.wav`, in `video/public/voice/`. Each file starts at the beat's start time below (beat 1 at 0:01.9, after the title card). Or one file for the whole video, `voiceover.wav`, starting at 0:00.
- Read each line in its window. The window's end is a limit, not a target: finishing a little early is fine.
- `pnpm -C video check -- --pace` prints the words a minute of every beat.

## Rules for the cut
- Every number on screen carries its label, as in the deck: its source, **Our estimate** or **Synthetic**. The numbers below are the same as in `docs/submission/stockbridge-deck.pdf` and the README; change all three together.
- The counter scene is **staged** by the team. "Staged: team members play the customer and the owner" shows for the whole of beat 2.
- Anything answered from the dashboard's demo panel carries the app's own "Simulated" tag; the voice-over says so once.
- Overlays use the deck's look: paper ground, ink text, one red accent for what the voice is pointing at. No glow, no gradients, no em dashes.

---

## Final script for recording

### Beat 1 · The hook and the loop · 0:00 to 0:20 · 42 words, about 17 s of speech
| Window | Say |
|---|---|
| 0:00 to 0:01.8 | **Silence:** the title card (logo and the one-line promise), then it lifts off. |
| 0:01.9 to 0:06.4 | On one shelf, stock expires. A kilometre away, it runs out. |
| 0:06.6 to 0:08.2 | Nobody sees both shelves. |
| 0:08.4 to 0:09.2 | Stockbridge does. |
| 0:09.4 to 0:13.1 | A phone at the counter turns sales into bills. |
| 0:13.3 to 0:19.9 | An AI agent sends expiring stock to a shop that sells it, on the van's route. |

**On screen:** the dark title card for the first 1.5 seconds, then two shelf cards, Horlicks expiring on one and sold out on the other, a kilometre apart; "~₹5 crore of expired and damaged stock uncollected in Kerala, April 2026" with its source. Then the loop, one node per phrase: counter sale, stock updates itself, the agent finds stock that will expire, it moves to a shop that sells it, the van already on the route carries it; then the loop closes back to the counter.

### Beat 2 · The sale at the counter · 0:20 to 1:05 · 65 words of narration, 13 of the customer
| Window | Say |
|---|---|
| 0:20.3 to 0:27.6 | At the counter, the phone listens only when the owner turns it on. Audio is never stored. |
| 0:28.2 to 0:34.6 | **Pause: the customer speaks (on the F02 recording):** "Three Parle-G and one Surf, please." |
| 0:35.0 to 0:46.6 | He pays fifty rupees by UPI. Nobody types. The payment is the checksum: the items must add up to the amount paid. |
| 0:47.2 to 0:51.8 | **Pause: the second customer speaks:** "One Surf and one Good Day, please." |
| 0:52.0 to 1:01.6 | Two baskets make thirty rupees. So it doesn't guess. It asks one question, and the owner answers with one tap. |
| 1:02.0 to 1:04.8 | Cash sales take one tap too. |

**On screen:** the S24 screen (F02), "Staged" label. Callouts: "Turned on by the owner, with consent", "Heard: Parle-G × 3, Surf Excel × 1", "Real UPI notification" (only over real F02), "Saved ₹50: 3 × Parle-G ₹10 + Surf Excel ₹20", "Surf ₹10 or ₹20?", the Paid stamp, "Saved ₹30", "Mic off".

### Beat 3 · One run of the agent · 1:05 to 1:55 · 111 words, about 133 a minute
| Window | Say |
|---|---|
| 1:05.2 to 1:09.8 | This is the distributor's dashboard. One click, and the agent runs. |
| 1:10.0 to 1:16.2 | It finds five batches that won't sell in time: about five thousand rupees at risk. |
| 1:16.4 to 1:25.8 | First, what it refuses. This bread has two days left. Moving it only moves the loss, so it drafts a brand claim instead. |
| 1:26.0 to 1:33.4 | The rest it plans with an optimiser: nine jars of Horlicks, six to Manjunatha, three to New Hira. |
| 1:33.6 to 1:39.8 | Both owners are asked on their phones. Neither sees the other's sales. |
| 1:40.0 to 1:42.2 | Manjunatha says: only three. |
| 1:42.4 to 1:48.4 | We answer for the other owners from the dashboard, marked Simulated. One says no. |
| 1:48.6 to 1:54.8 | It re-plans at once and finds two more shops, without asking Sri Sai again. |

**On screen:** the dashboard (F04): Run agent; the Overview's "Stock at risk ₹5,018" (Synthetic); the Agent log's Refused line; the Horlicks carton, 6 and 3. The two phones (F05, F06): "Credit note ₹2,160", "You sell about 3 a week", the "Only 3" stamp. The dashboard again (F07): Answer for owners (Simulated), then the carton with New Hira refused and two new splits. One agent-step card beside the dashboard: Saw, Refused, Planned, Asked, Re-planned.

### Beat 4 · The van · 1:55 to 2:25 · 46 words
| Window | Say |
|---|---|
| 1:55.2 to 2:02.8 | When both owners say yes, it drafts the credit note and invoices for the accountant. |
| 2:03.2 to 2:11.6 | The move rides the van that already visits. The driver's route changes live. |
| 2:12.2 to 2:24.6 | At the first shop the driver counts, the owner taps confirm, and the distributor's live stock view updates. |

**On screen:** Documents (F07): a draft for the accountant. The delivery app (F08): stop 1's pick-up, then the count, "3 of 3 agreed". Stock by shop (F08-twin).

### Beat 5 · What we measured · 2:25 to 2:45 · 41 words
| Window | Say |
|---|---|
| 2:25.0 to 2:33.2 | We measured it. On 224 synthetic UPI sales, reading the words alone saved 46 bills wrong without warning. |
| 2:33.4 to 2:36.9 | Checking them against the UPI amount: zero. |
| 2:37.1 to 2:44.7 | In a year-long simulation of a distributor with 200 shops, expired stock fell by 96 percent. |

**On screen:** "Bills saved wrong without warning", with **Synthetic: 224 UPI sales**, then two big numbers side by side: "Words only: 46" and "With the UPI check: 0", under the two checksum rows of the Results page (F09), cropped full width. "Expired stock: −96%, 200 shops, 1 year", ₹24.9 lakh to ₹0.94 lakh, with **Synthetic**.

### Beat 6 · Business model and close · 2:45 to 3:00 · 30 words
| Window | Say |
|---|---|
| 2:45.2 to 2:50.6 | Our proposed model: the distributor pays per active shop; shops use it free. |
| 2:50.8 to 2:54.2 | JanAI Café helpers earn by setting shops up. |
| 2:54.4 to 2:57.0 | We're Team Terra, from Thapar Institute. |
| 2:57.2 to 2:59.4 | This is Stockbridge. |

**On screen:** "₹150 per active shop a month, paid by the distributor" with **Our estimate**; "1.3 to 1.4 crore kirana stores in India" with its source. The Team Terra card (Daivik Chawla, Amogh Anand, Parv Dua; Thapar Institute of Engineering and Technology, Patiala). The final card, on the same dark sheet as the opening: "Less stock expires. People still decide." and stockbridge-three.vercel.app, held 3.6 s.

---

## Word budget check
Counted from the voice rows in `video/src/timeline.ts` (a number such as 224 counts as one word). `pnpm -C video check -- --pace` prints the same table.

| Beat | Time | Words | Words a minute over the beat |
|---|---|---|---|
| 1 Hook | 0:20 | 42 | 126 |
| 2 Counter | 0:45 | 65 + 13 (customer) | 87 (plus the customer) |
| 3 Agent | 0:50 | 111 | 133 |
| 4 Van | 0:30 | 46 | 92 |
| 5 Evals | 0:20 | 41 | 123 |
| 6 Close | 0:15 | 30 | 120 |
| **Total** | **3:00** | **334 + 13 = 347** | |

## Every number in the voice-over or on screen, and its source
| Number | Label | Source |
|---|---|---|
| 1.3 to 1.4 crore kirana shops (on screen, beat 6) | Source cited | `docs/research/MARKET.md`, deck number 1 |
| about ₹5 crore of expired and damaged stock uncollected in Kerala, April 2026 (on screen, beat 1) | Source cited | MARKET.md, deck number 4 |
| ₹50, ₹30, ₹10 or ₹20 | Real prices in the staged sale | `docs/DEMO_SCRIPT.md` act 1 |
| five batches; ₹5,018 at risk; 9 = 6 + 3 Horlicks; credit note ₹2,160; "only three" | Synthetic seed | `backend/tests/test_demo_story.py`, DEMO_SCRIPT act 2 |
| 46 to 0 of 224; 216 of 224 saved right with no tap | Synthetic | `backend/evals/results/REPORT.md`, sale capture (after #96, 14 Dec) |
| −96% expired stock (₹24.9 lakh to ₹0.94 lakh), 200 shops, 365 days, 6 runs | Synthetic | REPORT.md, calibrated distributor backtest (#92) |
| ₹150 per active shop a month | Our estimate | MARKET.md sections 4 and 8 |
