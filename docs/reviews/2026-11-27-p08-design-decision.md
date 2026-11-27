# p08 shop screens: design critique decision

Reviewer: a fresh read-only reviewer (all 17 light boards, 3 dark), against AGENTS.md §5–6, BRAND.md §5, 7, 8 and DESIGN.md §5. Codex and agy gave empty answers on the plan, so they were not asked again.

## Accepted and fixed
1. **Selected Auto/Manual segment was a second filled primary.** Segmented buttons are now outlined, and the selected one uses secondary container (M3 default). This also fixes the unselected segment disappearing in dark mode.
2. **Icons inside filled buttons took the state colour** (sheet.css `.state .icon`). Fixed with `.btn .icon { color: inherit }` in the shop CSS; sheet.css unchanged.
3. **Reorder over budget: "Send anyway" was cut off, and the budget line contradicted the red bar.** The over-budget line now reads "₹1,796 order · ₹36 over the budget" inside the budget card; the separate banner was removed.
4. **Touch targets:** reorder steppers 40 → 48 dp; banner actions 32 → 48 dp.
5. **Report used "4.2k" at 12 px.** Only today's bar is labelled, with the full ₹ figure at 14 px. Past days use the outline colour and today uses primary. Day names are written out.
6. **Batch codes shown to owners** (BRAND §8). Lots are now "17 जनवरी वाला माल"; setup lists "14 in stock".
7. **Mismatch showed only the heard total.** There are now rows for "Received (UPI) ₹50" and "Items heard come to ₹40", plus "₹10 short".
8. **Gendered first-person Hindi** (समझ गया, जोड़ूँगा, डालूँगा, बताऊँगा). Replaced with neutral forms ("ठीक है, आगे चलें", "हाथ से जोड़ें", "बाद में").
9. **The yes button was filled on one card and outlined on the next.** On list cards yes is now tonal everywhere; the filled yes is kept for the detail page only.
10. **Buttons squashed in Punjabi and English:** `.btn` has a minimum width of 88 and no longer shrinks.
11. **Manual tiles: the count collided with the name.** The count now sits on the price line ("₹14 · 2×").
12. **Home's last row was cut off.** The redundant "How bills are made" label was dropped; the switch explains itself.
13. **The loading indicator read as a stray blob.** It is now a 16-point burst shape in a tonal circle.
14. **Low stock used the info colour.** It now uses warning. "~" became "लगभग" / "about".
15. **Copy:** credit-note label on the Only-some sheet, "Saved from expiring", the offline approval card shows the answer instead of the question, a Requests-specific offline banner, Khata is a pushed screen with a back arrow, and a full synthetic phone number.

## Not changed
- **FAB shadow on Khata:** kept. DESIGN.md allows shadows on floating elements, and a FAB floats.
- **Saturated status containers in dark mode:** these are token values from prompt 07 and pass AA. Re-tuning them is a token change for the whole system, so it is left for a design-system pass. Noted in PROGRESS.
