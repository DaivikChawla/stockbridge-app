# p45 Judge round 4 fixes: what was applied and why

Source: a blind judge review (judge 4) of the form, deck, README and video script. Text and deck layout only; no backend, web or Android code changed.

**Review:** Codex was rate-limited until about 07:29 IST, and this ran at about 06:10, so the blockers-only pass was skipped, as the task allowed. Gemini was not run (lean task). Checks run instead: an automated overflow check on every slide (content bottom vs the footer top, and right edge), all 12 rendered slides looked at, PDF pages rendered to a contact sheet, `pnpm -C video test`, and Remotion stills of the changed overlays.

## Applied
1. Speech: slide 7's Shop app box says speech to text runs on the phone, free, by default; the right box is "Sarvam speech to text (option)". README diagram: the default sits in the SHOP node; SARVAM is a dashed "option" edge via the server. Verified: `OnboardingStore.kt` defaults to `SpeechEngineChoice.Device`.
2. Slide 7 footer: 582 server tests (14 Dec, p39), 7 of 7 failure drills (8 Dec, p31a), 26 of 26 browser tests on the production web build (11 Dec). Each with its own date; no PROGRESS.md reference. README Tests section 576 -> 582 to match.
3. Planner speed: the 99 ms on the slide 4/5 screens is `solve_ms` from `service.solve()`, which times the optimiser call alone, the same quantity `docs/PERF.md` measures (p95 4 ms, slowest 46 ms, laptop). It is **not** a full planning round on the live server, and PERF.md says nothing was measured on Azure, so the judge's "about 0.1 s on the live server" is not stated anywhere. Slide 6 row and slide 11 now say "the optimiser alone ... Local laptop"; slide 6's footer says the speed figure is 40 timed runs on an Apple M2 laptop, and the 99 ms on slides 4 and 5 is one other run shown in the dashboard, not one of the 40; the target is under 2 seconds. The README Tests line says the same.
4. Consent: video voice line 0:20 and its caption row, the Counter callout ("Turned on by the owner, with consent"), VOICEOVER.md, FOOTAGE.md (Daivik, as the owner, taps Start; telling the customer first is a courtesy). Form and deck already said the owner.
5. "Spoken" vs text: slide 6 title "We tested how accurately it turns counter orders into bills"; form 4 "224 synthetic counter conversations paid by UPI"; video beat 5 voice the same; the on-screen card says "of 224 synthetic UPI sales" (the longer wording wrapped into the caption box).
6. Slide 9: "soon" dropped; row reads "Shops that could join: we assume 30% (on UPI, on a route whose distributor pays)". PayNearby line added to Why now with its source in the footer (MARKET.md lists it as VERIFIED, via Angel One, Jun 2026; README already cites it).
7. One name: "Agent log" (`web/messages/en.json` nav.daybook) in README (step 6, Run it, simulated table), VOICEOVER 1:18, FOOTAGE F04/F07, video/README, the trace overlay comment. The twin page is "Stock by shop" (nav.twin), used in FOOTAGE F08 and video/README. README intro and diagram say "live stock view of the route" (section 2 notes the code calls it the route twin). Beat 3 voice and overlay "five lots" -> "five batches".
8. Slide 3 subtitle adds the manual path; the title shortened to one line so the three screenshots now show whole (no cut rows); no image files changed.
9. Slide 8 "No product we found does both"; slide 5 adds "Money decisions come from an optimiser and fixed rules, so every move can be checked and repeated." and shows a larger crop (CSS only) of the Agent log's Refused and Planned rows.
10. "Industry estimate" -> "Vendor estimate" for the Rs 22-45 lakh (deck slides 2 and 10, form 3 and 6, deck README label list, VOICEOVER rules). MARKET.md: the Rs 22-45 lakh figure is ShelfLifePro's; SpireStock gives 0.5-3% of purchases. Footers name both as vendors. The two calibration lines (slide 6 footer, README backtest) say "vendor estimates". AICPDF's figures stay where they were (margins on slide 2; form 3).
11. "Old phone" -> "a basic Android phone" (slide 3, form 3, README; README adds Android 10 or newer, min SDK 29). No low-end phone test exists.
12. Slogans kept on slides 1, 2, 6 (a result) and 12; removed from 8, 9 and 11. No label chip types added; "Industry estimate" renamed, not added.
13. Footers name publications, not repo paths; slide 12 ends "Sources, tests and data: see the GitHub repo".
14. Empty bottom space: larger body text on slides 2, 6, 8, 9, 10, 11, 12 (28-32 px), larger captions on slide 4, slide 7 diagram rebuilt larger. Overflow check: every slide's content ends at least 53 px above its footer or the slide edge.
15. Form 6 "with more servers added as routes join". README table "30 to 90". Kerala: slide 2 now "expired and damaged" (MARKET.md row 4: "expired/damaged"), as the video already said; VOICEOVER's number table too.
16. Narration counted from `timeline.ts` voice rows: 366 words + 13 customer words = 379 (about 2:55 at 130 wpm). "Nothing is posted by itself" cut. Header, beat headings and the budget table carry the counted numbers. `pnpm -C video test`: 23 caption rows match.

## Skipped, and why
- Live-server planning time (item 3): no log or PERF figure supports it.
- "Papers to hand over" and "CLM-101": only inside screenshots, not our text. Fresh S24 captures are coming separately.
- Slide 3 night timestamps, slide 4 Good Day offer phone: inside screenshots; not replaced (task rule).
- Form 7: stays an honest NA.
- Kerala added to form 3: not done; the task said to keep AICPDF's figure beside the vendor one only where already present.
