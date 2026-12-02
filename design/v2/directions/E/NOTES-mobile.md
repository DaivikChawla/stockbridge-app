# Akhbaar · Stockbridge mobile

The three 412 × 915 Android screens use a double masthead rule and one black halftone illustration each. The counter shows the two packs behind the ₹30 question, the inbox shows the jar being returned, and the route shows the van carrying the revised load. All route and transaction figures are synthetic demo data.

## Palette

| Role | Light | Dark |
| --- | --- | --- |
| Page | `#FAFAF8` | `#151715` |
| Surface | `#F0F1ED` | `#222522` |
| Ink | `#191B19` | `#F4F5EF` |
| Secondary ink | `#555852` | `#BDC1B8` |
| Press red | `#A22735` | `#FF9EA6` |
| Rule | `#C8CBC4` | `#4C514B` |

Use ink for body copy. Its contrast against the page is 16.58∶1 in light and 16.44∶1 in dark. Use the page colour for text on a filled press-red button. Reserve the rule colour for dividers. Use ink or secondary ink for control outlines. Pair each status with a distinct icon and a word.

## Typography and controls

**Google Sans** supplies the Latin, Devanagari and Gurmukhi faces. Use Latin digits in all three languages and turn on tabular figures (`tnum`) for amounts, times and quantities. The following values are the rebuild specifications for the image comps. [Google Fonts family metadata](https://raw.githubusercontent.com/google/fonts/main/ofl/googlesans/METADATA.pb) · [Numeral features](https://github.com/googlefonts/googlesans/blob/main/USAGE.md#tnum)

| Role | Size / line height (sp) | Weight |
| --- | --- | --- |
| Masthead | 44 / 66 | 700 |
| Amount | 36 / 54 | 700 |
| Section | 24 / 36 | 700 |
| Action | 16 / 24 | 600 |
| Body | 16 / 24 | 400 |
| Label | 14 / 21 | 500 |

Give actions at least 48 dp of touch space and the driver’s arrival action 64 dp. At larger font sizes, let answers stack and lists scroll. The counter’s two possible bills have equal outline buttons. The inbox gives the filled button to “हाँ, भेजें”. On the route, ₹20 identifies which Good Day pack to collect. Approval and settlement amounts belong to the shop.

## Motion

1. **Payment matches.** Hold the heard item lines in place. When their sum matches the UPI amount and the bill saves, crossfade the payment line to a receipt icon and “बिल सेव”. Keep the amount steady.
2. **One-tap answer.** Raise the answer sheet above the counter navigation. A tap applies both pack prices together. Confirm once with a light haptic when the bill saves, then lower the sheet. “बाद में” keeps the question in Bills.
3. **Refusal arrives.** Insert the bread decision ahead of the planned moves. Reveal the stop icon, reason and draft claim together. Keep ₹272 stationary so the distributor can read it immediately.
4. **Bansal says “only 3”.** Change Bansal’s allocation from 7 to 3. Show the extra 4 pending at School Road. When that owner agrees, change its drop from 2 to 6 and Sharma’s confirmed pickup from 5 to 9. Keep Sharma’s existing approval visible throughout.
5. **The van route changes.** Keep the open stop and the driver’s scroll position anchored. Move reordered rows into their new positions. For this six-stop plan, preserve the order and update the two changed counts in place. Keep “रूट बदला” visible until “समझ गया”. With reduced motion, apply the final positions and counts immediately.
