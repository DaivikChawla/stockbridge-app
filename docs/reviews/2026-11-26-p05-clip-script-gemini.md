# Gemini review: p05-clip-script (2026-11-26 22:10)

**Question:** Do not run any tools or commands; everything you need is in the piped context (the catalogue, then the clip script). 1) Are the Hindi (Devanagari) and Punjabi (Gurmukhi) Say lines natural counter speech for a Patiala kirana, and does each romanised Reading line match its script line? List only lines you would change, with the fix. Keep item words as catalogue aliases. 2) Is any truth row wrong or ambiguous against the catalogue prices? Answer briefly.

### 1) Hindi (Devanagari) and Punjabi (Gurmukhi) `Say` & `Reading` lines

Overall, the Hindi and Punjabi lines are natural Patiala kirana counter speech, and the `Reading` lines match their scripts. Only two minor Punjabi issues are worth changing:

1. **Low — `c07` (`Say` / `Reading`, Punjabi): unnatural trailing `ਹਾਂ ਜੀ`**
   - **Current:**
     - `Say`: `ਇੱਕ ਮੈਗੀ ਚਾਰ ਵਾਲਾ ਤੇ ਇੱਕ ਕਿਸਾਨ ਜੈਮ, ਹਾਂ ਜੀ।`
     - `Reading`: `Ik maggi chaar wala te ik kissan jam, haan ji.`
   - **Why:** Tacking `ਹਾਂ ਜੀ` onto the end of a counter order sounds awkward in Punjabi (`ਹਾਂ ਜੀ` normally opens a request or answers a prompt, whereas a polite close uses `ਦੇ ਦਿਓ ਜੀ`).
   - **Fix:**
     - `Say`: `ਹਾਂ ਜੀ, ਇੱਕ ਮੈਗੀ ਚਾਰ ਵਾਲਾ ਤੇ ਇੱਕ ਕਿਸਾਨ ਜੈਮ ਦੇ ਦਿਓ।` (or `ਇੱਕ ਮੈਗੀ ਚਾਰ ਵਾਲਾ ਤੇ ਇੱਕ ਕਿਸਾਨ ਜੈਮ ਦੇ ਦਿਓ ਜੀ।`)
     - `Reading`: `Haan ji, ik maggi chaar wala te ik kissan jam de dyo.` (or `Ik maggi chaar wala te ik kissan jam de dyo ji.`)

2. **Nit — `c06` (`Say` vs `Reading`, Punjabi): `ਸਾਬਣ` vs `sabun`**
   - **Current:** `Say` uses `ਸਾਬਣ` (*saaban*), while `Reading` uses `sabun` (matching the catalogue alias `"dettol sabun"`).
   - **Why:** Minor pronunciation mismatch between Gurmukhi `ਸਾਬਣ` and romanised `sabun`.
   - **Fix:** Either keep `sabun` in `Reading` to match the catalogue alias and change `ਸਾਬਣ` to `ਸਾਬੁਣ` in `Say`, or leave as-is since both are understood at a Patiala counter.

*(All other Hindi and Punjabi `Say` and `Reading` lines — including `c01`–`c05`, `c11`–`c17`, `c21`–`c26` — are natural and aligned.)*

---

### 2) Truth rows vs catalogue prices & ambiguity

**No truth row is wrong or ambiguous.**

- All 30 `Truth` totals and `CSV` item IDs (`c01`–`c30`) match `ITEMS` retail prices × quantities exactly.
- All 4 pack-unspecified clips (`c01` `"maggi"` = ₹68, `c15` `"surf"` = ₹65, `c19` `"good day"` = ₹60, `c23` `"parle"` = ₹106) resolve uniquely to a single pack size given the total paid.
