# VOICEOVER: the 3-minute prototype video

**Status:** script v3, 14 Dec 2026 (task p47, revision 3: the phone hears the sale; "check" for checksum; the giver named; the re-plan line matches the footage; plain glosses for judges outside India). v2 v2 rewrites beat 1 as a hook plus the product loop, slows beat 3 from about 160 to about 133 words a minute and makes it match the recorded dashboard (New Hira says no; two more shops take the stock), and trims rows in beats 2, 5 and 6 that ran faster than 150 words a minute. The customer's two lines and the counter timing are unchanged, so the F02 take (FOOTAGE.md) still fits. History: v1 12 Dec (33a), 14 Dec (42, 45).
**Length:** 3:00 (our own cap; no official limit was found). 337 narrated words plus the customer's 13.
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

### Beat 1 · The hook and the loop · 0:00 to 0:20 · 41 words, about 17 s of speech
| Window | Say |
|---|---|
| 0:00 to 0:01.8 | **Silence:** the title card (logo and the one-line promise), then it lifts off. |
| 0:01.9 to 0:06.3 | On one shelf, stock expires. A kilometre away, it runs out. |
| 0:06.5 to 0:08.1 | Nobody sees both shelves. |
| 0:08.2 to 0:09.0 | Stockbridge does. |
| 0:09.2 to 0:12.8 | A counter phone hears each sale and bills it. |
| 0:13.0 to 0:19.9 | An AI agent sends expiring stock where it sells, on the van that already visits. |

**On screen:** the dark title card for the first 1.5 seconds, then two shelf cards, Horlicks expiring on one and sold out on the other, a kilometre apart; "~₹5 crore of expired and damaged stock lying uncollected at distributors in Kerala, April 2026" with its source. Then the loop, one node per phrase, each landing on its words: the counter phone hears the sale (0:09.2), stock updates itself, the agent finds stock that will expire (0:13.0), it moves to a shop that sells it (0:14.8), the van that already visits carries it (0:16.6, lit before the voice says "van"); the loop runs back to the counter (0:18.2), which lights again.

### Beat 2 · The sale at the counter · 0:20 to 1:05 · 68 words of narration, 13 of the customer
| Window | Say |
|---|---|
| 0:20.3 to 0:27.6 | At the counter, the phone listens only when the owner turns it on. Audio is never stored. |
| 0:28.2 to 0:34.6 | **Pause: the customer speaks (on the F02 recording):** "Three Parle-G and one Surf, please." |
| 0:35.0 to 0:46.6 | He pays fifty rupees by UPI. Nobody types. The payment is the check: the items must add up to what was paid. |
| 0:47.2 to 0:51.8 | **Pause: the second customer speaks:** "One Surf and one Good Day, please." |
| 0:52.0 to 1:01.6 | Two different baskets both come to thirty rupees. So it doesn't guess. It asks one question, and the owner answers with one tap. |
| 1:02.0 to 1:04.8 | Cash sales take one tap too. |

**On screen:** the S24 screen (F02), "Staged" label. Callouts: "Turned on by the owner, with consent", "Heard: Parle-G × 3, Surf Excel × 1", "Paid ₹50 by UPI" (with "Real UPI notification" only over real F02), then the check card "₹50 by UPI = 3 × ₹10 + ₹20 ✓" with Parle-G ₹10 each and Surf Excel ₹20, "Surf ₹10 or ₹20?", the Paid stamp, "Saved ₹30", "Mic off". Under the caption, once: "UPI: India's instant bank payment".

### Beat 3 · One run of the agent · 1:05 to 1:55 · 111 words
| Window | Say |
|---|---|
| 1:05.2 to 1:09.8 | This is the distributor's dashboard. One click, and the agent runs. |
| 1:10.0 to 1:16.0 | It finds five batches that won't sell in time: about five thousand rupees at risk. |
| 1:16.2 to 1:26.0 | First, what it refuses: bread with two days left. Moving it only moves the loss, so it drafts a refund claim to the brand. |
| 1:26.2 to 1:33.4 | The optimiser plans: nine Horlicks jars from Sri Sai, six to Manjunatha, three to New Hira. |
| 1:33.6 to 1:38.6 | Each owner is asked on their phone. No shop sees another's sales. |
| 1:40.0 to 1:42.2 | Manjunatha says: only three. |
| 1:42.4 to 1:48.6 | In this demo we tap the other answers ourselves, marked Simulated. New Hira says no. |
| 1:48.8 to 1:54.9 | It re-plans at once: two more shops step in, without asking Sri Sai again. |

**On screen:** the dashboard, cropped to the part the voice names (F04): the Run agent button; the Overview tiles with "Stock at risk ₹5,018"; the Agent log's Refused row; the Horlicks carton, 6 and 3. Beside it one ledger card, "The agent's run", written in row by row: Saw (₹5,018 at risk, Synthetic), Refused (brand claim: a claim to the maker for the loss), Planned, Asked (other owners' answers: Simulated), Re-planned ("8 of 9 placed, 1 still to place", and "Remembers: Sri Sai already said yes"). The two phones (F05, F06): "Credit note ₹2,160, a refund slip for the 9 jars it gives back", "You sell about 3 a week", "Only 3". The dashboard again (F07): the Answer for owners panel (Simulated) and One shop says No, then the carton: Sri Sai's yes and the new splits, 3 + 1 + 4 = 8 of 9 placed, as the footage shows.

### Beat 4 · The van · 1:55 to 2:25 · 45 words
| Window | Say |
|---|---|
| 1:55.2 to 2:02.8 | When both owners say yes, it drafts credit notes and invoices for the accountant. |
| 2:03.2 to 2:11.6 | The move rides the van that already visits. The driver's route changes live. |
| 2:12.2 to 2:24.6 | At the first shop the driver counts, the owner taps confirm, and the distributor's live stock view updates. |

**On screen:** Documents (F07): Sri Sai's credit note CN-105, 4 jars to Raghavendra, ₹960, a draft for the accountant; the app's demo note is replaced by a small Simulated tag. The delivery app (F08) in the order of the work: the route with stop 1's pick-up, the count "3 of 3 agreed", then "The owner taps Confirm". Stock by shop (F08-twin), cropped to the three shops, Sri Sai's Horlicks lot marked.

### Beat 5 · What we measured · 2:25 to 2:45 · 39 words
| Window | Say |
|---|---|
| 2:25.0 to 2:33.4 | We tested 224 synthetic sales. Going by the words alone, 46 bills were wrong and nobody was warned. |
| 2:33.6 to 2:36.9 | With the UPI check: none. |
| 2:37.1 to 2:44.7 | In a year-long simulation of a distributor with 200 shops, expired stock fell by 96 percent. |

**On screen:** "Bills saved wrong without warning", with **Synthetic: 224 UPI sales**, the two checksum rows of the Results page (F09), then two big numbers: "Without the UPI check: 46 wrong, no warning" and "With it: 0 wrong", with "8 became one-tap questions for the owner". "Expired stock: −96%, 200 shops, 1 year, vs. no transfers between shops", ₹24.9 lakh to ₹0.94 lakh, with **Synthetic**.

### Beat 6 · Business model and close · 2:45 to 3:00 · 33 words
| Window | Say |
|---|---|
| 2:45.2 to 2:50.0 | Proposed model: the distributor pays per active shop; shops use it free. |
| 2:50.2 to 2:54.2 | Local JanAI Café helpers earn a fee setting shops up. |
| 2:54.4 to 2:56.2 | Team Terra, Thapar Institute. |
| 2:56.5 to 2:59.6 | Stockbridge: less stock expires, people still decide. |

**On screen:** "₹150 per active shop a month, paid by the distributor" with **Our estimate** (written, never animated); "1.3 to 1.4 crore kirana stores in India" with its source and "kirana: a neighbourhood grocery". The Team Terra card (Daivik Chawla, Amogh Anand, Parv Dua; Thapar Institute of Engineering and Technology, Patiala). The final card, on the same dark sheet as the opening: "Less stock expires. People still decide." and stockbridge-three.vercel.app, held 3.6 s.

---

## Word budget check
Counted from the voice rows in `video/src/timeline.ts` (a number such as 224 counts as one word). `pnpm -C video check -- --pace` prints the same table.

| Beat | Time | Words | Words a minute over the beat |
|---|---|---|---|
| 1 Hook | 0:20 | 41 | 123 |
| 2 Counter | 0:45 | 68 + 13 (customer) | 91 (plus the customer) |
| 3 Agent | 0:50 | 111 | 133 |
| 4 Van | 0:30 | 45 | 90 |
| 5 Evals | 0:20 | 39 | 117 |
| 6 Close | 0:15 | 33 | 132 |
| **Total** | **3:00** | **337 + 13 = 350** | |

## Every number in the voice-over or on screen, and its source
| Number | Label | Source |
|---|---|---|
| 1.3 to 1.4 crore kirana shops (on screen, beat 6) | Source cited | `docs/research/MARKET.md`, deck number 1 |
| about ₹5 crore of expired and damaged stock lying uncollected at distributors in Kerala, April 2026 (on screen, beat 1) | Source cited | MARKET.md, deck number 4 |
| ₹50, ₹30, ₹10 or ₹20 | Real prices in the staged sale | `docs/DEMO_SCRIPT.md` act 1 |
| five batches; ₹5,018 at risk; 9 = 6 + 3 Horlicks; credit note ₹2,160; "only three" | Synthetic seed | `backend/tests/test_demo_story.py`, DEMO_SCRIPT act 2 |
| after the answers 3 + 1 + 4 = 8 of 9 placed; CN-105 ₹960 (4 jars); 3 of 3 counted | Synthetic seed, as recorded | F07 and F08 recordings (FOOTAGE.md) |
| 8 one-tap questions (224 − 216) | Synthetic | REPORT.md, sale capture |
| 46 to 0 of 224; 216 of 224 saved right with no tap | Synthetic | `backend/evals/results/REPORT.md`, sale capture (after #96, 14 Dec) |
| −96% expired stock (₹24.9 lakh to ₹0.94 lakh), 200 shops, 365 days, 6 runs | Synthetic | REPORT.md, calibrated distributor backtest (#92) |
| ₹150 per active shop a month | Our estimate | MARKET.md sections 4 and 8 |
