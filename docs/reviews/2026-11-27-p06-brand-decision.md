# p06 brand: second-opinion decision (27 Nov 2026)

**Asked:** a design critique of the chosen direction, Bahi: top 8 problems against AGENTS.md §6, accessibility, the hi/pa voice strings, the logo and app icons, and the spring values. Also: would Dhoop or Tijori serve the users better?

**Who answered:**
- Codex (`2026-11-27-p06-brand-codex.md`): no answer; the CLI exited with an error (out of ChatGPT Plus usage until 26 Dec, as in p16).
- Gemini via agy (`2026-11-27-p06-brand-gemini.md`): ran but printed nothing, as in p15.
- A fresh reviewer subagent with the same question: answered. Its points are below.

## Accepted and changed

| # | Point | Change |
|---|---|---|
| 1 | "हाँ, भेजें" / "ਹਾਂ, ਭੇਜੋ" (yes, send) is wrong on a *take* request; "कुछ ही" reads as a statement | §8 row 3 now gives separate give and take labels; new rule: the approve button repeats the verb of the question, generic fallback "ठीक है" / "ਠੀਕ ਹੈ" |
| 2 | "लिखाई" means handwriting; consent string too long | Row 12 rewritten in all three languages, shorter |
| 3 | Punjabi "ਤੇ" should be "'ਤੇ"; "प्रति पीस" is formal; row 1 too long for a push | Fixed in BRAND.md and `web/og.svg`/`og.png`; "₹240 का एक" / "₹240 ਦਾ ਇੱਕ"; row 1 shortened |
| 4 | hi/pa labels at 12 sp break the "never below 14 sp" rule; system Noto may lack SemiBold on older phones | §6: 14 sp minimum in hi/pa including nav; bundle subset Noto Sans Devanagari and Gurmukhi at 400 and 600. Preview CSS raised to 14 px for hi/pa |
| 5 | Shop and Delivery icons too alike and too small; cream icon has no edge on light wallpaper | Artwork scaled 1.25× (inside the 66 dp safe zone); Delivery has an arrow instead of the box; Shop background is the darker paper `#ECE3D2`; monochrome layers differ too |
| 6 | Mark at 16 px is a blob | Minimum 24 px for the full mark; heavier `web/favicon.svg` (thicker arch, bigger box, no base) for 16 to 32 px |
| 7 | Wordmark SVG depends on a font import | Marked as a blocker for any shipped use in §12 |
| 8 | Nav pill is under 3:1; "block" icon for a refused move reads as an error | §5 names the exception (filled icon and bold label carry it); preview uses the "info" icon |
| - | Standard slow spring (0.9 / 300) missing | Added to §9 |

## Checked and confirmed by the reviewer
- Spring values match the M3 Expressive and standard tokens, and the Motion damping conversions (2·ζ·√k) are right.
- All Android vector drawables parse (also checked here with `xmllint`).
- No banned slop pattern.

## Not changed, with reasons
- **Switch to Dhoop.** The reviewer would keep Bahi for warmth but adopt Dhoop's 7:1 body-text rule (already in BRAND.md §2) and test the paper surface in direct sun. Added as an open item in §12: check on a real S24 and a cheap phone before prompt 07 freezes tokens; if it washes out, move `surface` toward white.
- **One font family across scripts (Anek).** Kept Noto for Devanagari and Gurmukhi: it is the most complete and best-hinted Indic coverage, and it matches what Android falls back to anyway. Revisit if the sunlight test or the native reviewer flags it.
