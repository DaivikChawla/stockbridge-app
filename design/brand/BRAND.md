# Stockbridge brand

> **Superseded (5 Dec 2026, ADR-021).** This is the p06 "Bahi v1" brand. The logo is now the st-bridge wordmark (`design/brand/logo/`), and the look is design v2 (`design/v2/README.md`). The old logo and icons were removed; they are in git history.

**Status:** v1, 27 Nov 2026 (prompt 06). Chosen direction: **Bahi**. Owner: Parv (acting lead).
Made as files in this repo (Markdown, SVG, HTML previews). The Claude Design `/design` command was not available in this session, so nothing here lives in a design tool yet; prompt 07 turns it into `design/tokens.json`.

What is in this folder:

| Path | What |
|---|---|
| `BRAND.md` | This file: directions, the choice, logo, colour, type, icons, voice and tone, motion |
| `directions.json` | All three palettes (light and dark), fonts, icon style, shapes. `chosen` names the live one |
| `directions.html`, `previews/direction-*.png` | The three directions side by side: Shop app home with a pending approval in English, Hindi and Punjabi |
| `CONTRAST.md` | WCAG contrast for every text and background pair in every direction (generated) |
| `tools/build.py` | Rebuilds `CONTRAST.md` and `directions.html` from `directions.json`. Standard library only |
| `logo/` | `mark.svg`, `mark-mono.svg`, `mark-reversed.svg`, `wordmark.svg` (and their mono and reversed versions), `app-icon.svg`. The old `lockup.svg` was removed with the Bahi v1 logo |
| `app-icons/shop/`, `app-icons/delivery/` | Adaptive icon layers as SVG (108 × 108 canvas) |
| `app-icons/android/` | The same layers as Android vector drawables, plus monochrome layers for themed icons |
| `web/favicon.svg`, `web/og.png` (source `og.html`) | Favicon and the 1200 × 630 share image (both redrawn in design v2 on 5 Dec) |
| `assets.html`, `previews/assets.png` | History: the Bahi v1 mark, lockup and app icons (superseded) |

**To switch direction:** set `"chosen"` in `directions.json` to `dhoop` or `tijori`, run `python3 design/brand/tools/build.py`, and re-run prompt 07. The logo and icons use only the primary, brand and surface colours, so they recolour with a find-and-replace of three hex values.

---

## 1. The three directions

Each was judged against the people who will look at it (`docs/PRD.md` §1): kirana owners in Patiala who read numbers well and text slowly, on a mid-range or old Android phone on a counter, often in daylight; delivery partners outdoors; distributors on a laptop; judges on an S24 and a projector. The brief: trustworthy, warm, local, precise. "Like a good ledger, not a tech toy."

| | **Bahi** (chosen) | **Dhoop** | **Tijori** |
|---|---|---|---|
| Idea | The bahi-khata: cream paper, blue-black ink, the red cloth binding | Midday sun on the counter: white, near-black, signboard green, turmeric yellow | The steel cash safe: cool grey steel and a brass handle |
| Moodboard | A red cloth bahi opened on Diwali; a fountain-pen ledger in blue ink; a printed kacchi parchi; a cream shop register with ruled columns | Painted green shop boards on a Patiala bazaar street; black stencilled prices; a yellow "SALE" board; a phone screen in direct sun | A Godrej almirah; brass weights on a weighing scale; a bank passbook; cool tube light at night |
| Primary | Ink blue `#1F3A75` | Signboard green `#00664A` | Steel `#2F4550` |
| Surface | Paper `#F6F0E4` | White `#FFFFFF` | Steel grey `#F2F4F5` |
| Brand accent | Bahi red `#9C2A1F` (logo only) | Same green | Brass `#8A5E12` |
| Type | Fraunces (Latin display), Inter (Latin text), Noto Sans Devanagari, Noto Sans Gurmukhi | Anek Latin, Anek Devanagari, Anek Gurmukhi (one family, three scripts) | Noto Sans, Noto Sans Devanagari, Noto Sans Gurmukhi |
| Icons | Material Symbols Rounded, weight 500; outlined at rest, filled when selected | Material Symbols Sharp, weight 600, always filled | Material Symbols Outlined, weight 400 |
| Shape | Cards 16 dp, buttons fully round, chips 8 dp | Cards 8 dp, buttons 12 dp, chips 4 dp | Cards 12 dp, buttons 12 dp, chips 8 dp |
| Strength | Warmest and most local; the team already liked this palette and Fraunces in the deck; the ledger is a symbol of trust every kirana owner knows | Best raw legibility in sunlight; one font family across all three scripts | Most "precise instrument"; best for a dense distributor dashboard |
| Weakness | Cream surface needs care so it does not look dated; Fraunces has no Indic scripts | Looks like many payment and grocery apps; least warm; yellow and green are crowded on Indian phones | Cold for an owner at a counter; grey on grey can look unfinished on a cheap screen |
| Preview | `previews/direction-bahi.png` | `previews/direction-dhoop.png` | `previews/direction-tijori.png` |

All three pass AA for every text pair in light and dark (`CONTRAST.md`, 0 failures).

## 2. Why Bahi

Parv waived approval for this prompt, so the choice was made here and is recorded so it can be reversed with one line.

1. **It says what the product does.** Stockbridge keeps the shop's books straight: sales, stock, khata, credit notes. The bahi-khata is the object every kirana owner already trusts for that. A judge sees "ledger", not "fintech app". (Brief: "like a good ledger".)
2. **It is local without being a costume.** No rangoli, no tricolour, no truck art. Paper, ink and a red cloth binding are things on the actual counter.
3. **The team already liked it.** The earlier deck used warm paper with Fraunces and Inter. Keeping it makes the deck, video and apps one family (pitch and T3).
4. **Ink blue is the safest primary for one-tap approvals.** An approve button must not look like danger (red) or like "already done" (green). Blue ink stays neutral and reads as "your action". Bahi red is kept for the logo only, so red in the app always means a problem.
5. **Legibility is not traded away.** Body text on paper is 15.2:1 (light) and 15.0:1 (dark). Every text pair passes AA and most reach AAA (`CONTRAST.md`). Hindi and Punjabi use Noto Sans, which Android already ships, so Devanagari and Gurmukhi render the same on an old phone without downloading a font.

What we took from the other two: Dhoop's sunlight rule (body text aims for 7:1, buttons are big and solid) and Tijori's quiet, tabular numbers for the dashboard.

## 3. Logo

**Idea:** an arch (the bridge, and a shop's doorway) over a ruled line (the shelf, the ledger rule), with one red box of stock standing in the doorway. Stock that moves between shops, along a route, written in a book.

- Files: `logo/mark.svg` (colour), `logo/mark-mono.svg` (one colour, uses `currentColor`), `logo/mark-reversed.svg` (on ink blue), `logo/wordmark.svg`, and `logo/lockup.svg` (removed with the v1 logo; history only).
- Built on a 48-unit grid: 6-unit arch stroke, 10-unit box, 5-unit base. At 24 px the strokes are 3 px and the box 5 px, so it holds at 24 px and down to 16 px (`previews/assets.png`).
- Clear space: the height of the box (10 units) on every side.
- Minimum size: 24 px for the full-colour mark, 96 px wide for the lockup. Below 24 px (favicon, tab) use `web/favicon.svg`, a heavier variant: thicker arch, bigger box, no base line.
- Wordmark: "Stockbridge" in Fraunces SemiBold, ink blue, tracking −0.5. The SVG uses live text that loads Fraunces; **outline it before it ships in an app or print** (prompt 07). In Hindi and Punjabi screens the wordmark stays in Latin; the product name is not translated.
- Don't: put the mark on a photo, add a shadow or glow, recolour the box anything but bahi red (or its dark-mode tint `#E8907F`), or stretch it.

## 4. App icons

Same family, told apart by colour and by the base line:

| App | Background | Mark | Base |
|---|---|---|---|
| **Shop** | Darker paper `#ECE3D2` (keeps an edge on light wallpapers) | Ink-blue arch, bahi-red box of stock | Solid shelf line |
| **Delivery** | Ink blue `#1F3A75` | Paper arch, light red arrow pointing right | Dashed line: the road |

The two differ in background, in the shape inside the arch (box vs arrow) and in the base, so they stay apart in the monochrome themed icons too. The artwork is 60 dp wide on the 108 dp canvas, inside the 66 dp safe circle.

- Layers: `app-icons/android/ic_launcher_{shop,delivery}_{background,foreground,monochrome}.xml`. The artwork sits inside the 66 dp safe zone of the 108 dp canvas, so circle, squircle and rounded-square masks never crop it.
- Monochrome layers are for Android 13+ themed icons.
- Copy them into `android/app-shop` and `android/app-delivery` `res/drawable/` with `mipmap-anydpi-v26/ic_launcher.xml` when those modules adopt the brand (prompt 07 or 18).

## 5. Colour

Roles follow M3 colour roles so they drop into `MaterialExpressiveTheme`. Full values for both modes are in `directions.json` (`bahi.light`, `bahi.dark`).

| Role | Light | Dark | Used for |
|---|---|---|---|
| surface | `#F6F0E4` paper | `#17140F` | Screen background |
| surfaceContainer | `#ECE3D2` | `#241F19` | Cards, nav bar |
| onSurface | `#1E1A16` ink | `#EFE7DA` | Body text |
| onSurfaceVariant | `#4E463C` | `#C9BEAE` | Secondary text |
| outline | `#7A7062` | `#978C7D` | Borders, outlined buttons |
| primary | `#1F3A75` ink blue | `#AFC2F2` | The one main action on a screen, selected nav |
| brand | `#9C2A1F` bahi red | `#E8907F` | **Logo only.** Never a button, never a status |
| success | `#1E6B3A` | `#8FD3A2` | Saved, delivered, Auto mode on |
| warning | `#875100` | `#F2C063` | Expiring soon, needs an answer |
| danger | `#B3261E` | `#F2A69E` | Failed, expired, does not add up |
| info | `#1F5F6B` | `#8ED0DC` | Neutral facts: refused moves, Simulated tags |

Each status role also has a container and on-container pair for banners and chips.

Rules:
- One filled primary button per screen. Everything else is outlined or text.
- Colour never carries meaning alone: every status has an icon and words ("2 days left", not just an amber dot). The selected nav item is shown by its filled icon and bold label as well as the pill, which by itself is under 3:1.
- No gradients, glows or tinted shadows. Flat fills only.
- The dashboard uses the same roles. Charts get their own palette in prompt 07, checked against `surface`.

## 6. Type

> **Amended in prompt 07 (27 Nov 2026).** The UI no longer uses Inter or Fraunces. Text and headings in all three languages use **Noto Sans + Noto Sans Devanagari + Noto Sans Gurmukhi**, headings at SemiBold. Fraunces stays only in the wordmark (outlined to paths) and in deck and video titles. Colours and the ledger idea are unchanged. Why:
> 1. **Code-mixed lines.** Owners' text mixes scripts in one line ("9 हॉर्लिक्स 500 ग्राम", "Surf Excel ₹10 वाला"). Noto's Latin, Devanagari and Gurmukhi were drawn as one system with matched weight and vertical metrics, so a Latin product name or price inside a Hindi line keeps the same weight and size. Inter next to Noto Devanagari does not: Inter's tall x-height and tighter spacing make the Latin part look bolder and bigger.
> 2. **One heading style in every language.** With a Latin serif and an Indic sans, the same screen changed character when the owner switched language. Sans headings everywhere keep en, hi and pa consistent.
> 3. **Low-end phones.** Two fewer font families to bundle, and a missing glyph falls back to the system's Noto, which is the same design.
> 4. **Overused faces.** The repo's design checker flags Inter and Fraunces as the default "tasteful AI" pair. Noto is plain, but it is a safe, legible choice for slow readers on any phone.
>
> Noto Sans has tabular figures for money. Alternatives considered: Mukta / Mukta Mahee (Ek Type; good Hindi and Punjabi, but two separate families and tabular figures not confirmed) and Anek (the Dhoop direction's face; one family for all three scripts, but too condensed and signboard-like for long owner messages). Tokens: `design/tokens.json` `type`.
>
> The table and rules below are the prompt 06 original; where they name Fraunces or Inter for the UI, read Noto Sans SemiBold and Noto Sans.


| Use | Latin | Devanagari (hi) | Gurmukhi (pa) |
|---|---|---|---|
| Display: shop name, big headings, the deck | Fraunces SemiBold | Noto Sans Devanagari SemiBold | Noto Sans Gurmukhi SemiBold |
| Text: everything else | Inter | Noto Sans Devanagari | Noto Sans Gurmukhi |
| Numbers: money, counts | Inter with tabular figures | Inter (Latin digits) | Inter (Latin digits) |

- All are on Google Fonts under the SIL Open Font License. Fraunces and Inter are Latin only (Fraunces also has Vietnamese; Inter has Cyrillic, Greek and Vietnamese); the Noto pair covers Devanagari and Gurmukhi.
- **Hindi and Punjabi minimum is 14 sp everywhere, labels and nav included** (M3's 12 sp label sizes are raised to 14 sp in hi/pa, with line height 1.5).
- **Serif is for Latin only.** A serif Devanagari or Gurmukhi at small sizes is harder for a slow reader. In Hindi and Punjabi the headings are Noto Sans SemiBold.
- **Digits are Latin (0–9) in all three languages**, the way prices are printed on packs and UPI apps show amounts. Money uses tabular figures so columns line up.
- Indic text needs more line height: 1.5 for body text (Latin 1.4). Never set Devanagari or Gurmukhi below 14 sp, and keep the matra and the line above clear (no tight line height on headings in hi/pa).
- Android: bundle Fraunces and Inter (variable, subset to Latin) **and Noto Sans Devanagari and Gurmukhi at 400 and 600, subset**. Older Android versions and OEM ROMs often ship only Regular and Bold of the system Noto fonts, so a SemiBold heading would be synthesised; bundling keeps hi/pa headings the same on every phone (a few hundred KB). Web: load all four from Google Fonts with `display=swap`.
- Sizes follow the M3 type scale; prompt 07 sets the exact scale. Shop app body text starts at 16 sp, not 14.

## 7. Icons

- Material Symbols **Rounded**, weight 500, grade 0, optical size 24. Outlined at rest, filled when selected (nav, toggles).
- Icons always sit next to words in the shop app, for owners who read slowly; icon-only buttons need a content description in all three languages.
- 24 dp icons inside 48 dp touch targets.
- No emoji as icons, no custom illustrated icon sets, no numbered circles or tick bubbles as decoration.

## 8. Voice and tone

How Stockbridge speaks to a shop owner. This is the reference for re-toning `backend/messaging/templates.json` (prompt 16 marked every string "needs brand review").

### Principles

1. **Like a trusted munim, not a machine.** Polite, brief, sure of the numbers. Uses "aap" / "ਤੁਸੀਂ", never "tu".
2. **Lead with the thing, then the money, then the question.** "9 Horlicks 500 g … Return them on Tuesday? Credit note ₹2,160." One question per message, and it can be answered with one tap.
3. **Numbers exact, words simple.** Always the count, the item, the date and the rupees. No percentages to owners, no "optimise", "AI", "algorithm", "SKU", "batch-level twin".
4. **Never blame.** "The bill doesn't add up" not "You entered the wrong amount". "No network. Saved on this phone" not "Error: request failed".
5. **Say what happens next.** Every warning ends with what we did or what they can do.
6. **The owner decides.** We ask, we never tell. "Return them?" not "Returning 9 items". After a no, we don't ask again in the same cycle.
7. **Short.** A push notification fits in two lines on a 6-inch screen: about 90 characters in English, a little more in Hindi and Punjabi.
8. **Code-mixed is fine.** Product names stay as on the pack (Horlicks, Surf Excel, Parle-G). Common English loanwords that owners use (stock, bill, credit note, expire, van) stay in English or in transliteration, not formal Hindi (no "समाप्ति तिथि" for expiry).
9. **Honest about simulation.** Anything simulated says "Simulated" in every language.

### Words we use and avoid

| Use | Avoid |
|---|---|
| Return them? / वापस भेजें? / ਵਾਪਸ ਭੇਜੀਏ? | Initiate return, process take-back |
| Doesn't add up / जोड़ नहीं मिल रहा / ਜੋੜ ਨਹੀਂ ਮਿਲ ਰਿਹਾ | Checksum failed, mismatch, error |
| Expires on 12 Dec / 12 दिसंबर को एक्सपायर | Expiry date breach, समाप्ति तिथि |
| Van / गाड़ी / ਗੱਡੀ | Logistics, fleet, vehicle |
| Not now / अभी नहीं / ਹਾਲੇ ਨਹੀਂ | Reject, decline, deny |
| Saved on this phone / इस फ़ोन में सेव है | Queued in outbox, cached |
| ₹2,160 | Rs. 2160, INR 2,160.00, 2.16K |

### Ten example strings in each language

Hindi and Punjabi below **need native review** before they ship (same rule as prompt 16).

| # | Moment | English | Hindi | Punjabi |
|---|---|---|---|---|
| 1 | Approve request (give back) | 9 Horlicks 500 g expire on 12 Dec and may not sell here. Return them with Tuesday's van? Credit note ₹2,160. | 9 हॉर्लिक्स 500 ग्राम 12 दिसंबर को एक्सपायर, यहाँ शायद न बिकें। मंगलवार की गाड़ी से वापस भेजें? ₹2,160 का क्रेडिट नोट। | 9 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ 12 ਦਸੰਬਰ ਨੂੰ ਐਕਸਪਾਇਰ, ਇੱਥੇ ਸ਼ਾਇਦ ਨਾ ਵਿਕਣ। ਮੰਗਲਵਾਰ ਦੀ ਗੱਡੀ ਨਾਲ ਵਾਪਸ ਭੇਜੀਏ? ₹2,160 ਦਾ ਕ੍ਰੈਡਿਟ ਨੋਟ। |
| 2 | Approve request (take) | 7 Horlicks 500 g, expiry 12 Dec. You sell about 3 a week. Add them to Tuesday's delivery at ₹240 each? | 7 हॉर्लिक्स 500 ग्राम, एक्सपायरी 12 दिसंबर। आप हफ़्ते में लगभग 3 बेचते हैं। मंगलवार की डिलीवरी में ₹240 का एक, जोड़ दें? | 7 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ, ਐਕਸਪਾਇਰੀ 12 ਦਸੰਬਰ। ਤੁਸੀਂ ਹਫ਼ਤੇ ਵਿੱਚ ਲਗਭਗ 3 ਵੇਚਦੇ ਹੋ। ਮੰਗਲਵਾਰ ਦੀ ਡਿਲੀਵਰੀ ਵਿੱਚ ₹240 ਦਾ ਇੱਕ, ਜੋੜ ਦੇਈਏ? |
| 3 | Buttons on a request | Give: Yes, return · Not now · Only some. Take: Yes, add · Not now · Fewer | देना: हाँ, भेजें · अभी नहीं · कुछ ही भेजें. लेना: हाँ, मँगाएँ · अभी नहीं · कम मँगाएँ | ਦੇਣਾ: ਹਾਂ, ਭੇਜੋ · ਹਾਲੇ ਨਹੀਂ · ਕੁਝ ਹੀ ਭੇਜੋ. ਲੈਣਾ: ਹਾਂ, ਮੰਗਵਾਓ · ਹਾਲੇ ਨਹੀਂ · ਘੱਟ ਮੰਗਵਾਓ |
| 4 | Bill doesn't add up (one tap) | ₹30 received. Surf Excel ₹10 or ₹20? | ₹30 मिले। सर्फ़ एक्सेल ₹10 वाला या ₹20 वाला? | ₹30 ਮਿਲੇ। ਸਰਫ਼ ਐਕਸਲ ₹10 ਵਾਲਾ ਜਾਂ ₹20 ਵਾਲਾ? |
| 5 | Bill doesn't add up (nothing fits) | ₹50 received, but the items heard come to ₹40. Check the bill? | ₹50 मिले, पर सुने गए सामान का जोड़ ₹40 है। बिल देख लें? | ₹50 ਮਿਲੇ, ਪਰ ਸੁਣੇ ਸਾਮਾਨ ਦਾ ਜੋੜ ₹40 ਹੈ। ਬਿੱਲ ਵੇਖ ਲਓ? |
| 6 | Bill saved | Saved ₹50: 3 Parle-G, 1 Surf Excel. | ₹50 का बिल सेव: 3 पारले-जी, 1 सर्फ़ एक्सेल। | ₹50 ਦਾ ਬਿੱਲ ਸੇਵ: 3 ਪਾਰਲੇ-ਜੀ, 1 ਸਰਫ਼ ਐਕਸਲ। |
| 7 | Stock expiring | 6 Amul Taaza 1 L expire in 2 days. Put them at the front of the shelf. | 6 अमूल ताज़ा 1 लीटर 2 दिन में एक्सपायर होंगे। इन्हें आगे रख दें। | 6 ਅਮੂਲ ਤਾਜ਼ਾ 1 ਲੀਟਰ 2 ਦਿਨਾਂ ਵਿੱਚ ਐਕਸਪਾਇਰ ਹੋਣਗੇ। ਇਹਨਾਂ ਨੂੰ ਅੱਗੇ ਰੱਖ ਦਿਓ। |
| 8 | Move refused, claim drafted | We won't move your bread: 2 days left, it would expire at the next shop. A claim to Britannia is drafted for you. | आपकी ब्रेड नहीं भेजेंगे: 2 दिन बाकी हैं, अगली दुकान पर भी एक्सपायर हो जाएगी। ब्रिटानिया के लिए क्लेम तैयार है। | ਤੁਹਾਡੀ ਬ੍ਰੈੱਡ ਨਹੀਂ ਭੇਜਾਂਗੇ: 2 ਦਿਨ ਬਾਕੀ ਹਨ, ਅਗਲੀ ਦੁਕਾਨ 'ਤੇ ਵੀ ਐਕਸਪਾਇਰ ਹੋ ਜਾਵੇਗੀ। ਬ੍ਰਿਟਾਨੀਆ ਲਈ ਕਲੇਮ ਤਿਆਰ ਹੈ। |
| 9 | Network lost | No network. Your bills are saved on this phone and will be sent when it's back. | नेटवर्क नहीं है। आपके बिल इस फ़ोन में सेव हैं, नेटवर्क आते ही भेज देंगे। | ਨੈੱਟਵਰਕ ਨਹੀਂ ਹੈ। ਤੁਹਾਡੇ ਬਿੱਲ ਇਸ ਫ਼ੋਨ ਵਿੱਚ ਸੇਵ ਹਨ, ਨੈੱਟਵਰਕ ਆਉਂਦੇ ਹੀ ਭੇਜ ਦਿਆਂਗੇ। |
| 10 | Back online | Back online. 4 bills sent. | नेटवर्क आ गया। 4 बिल भेज दिए। | ਨੈੱਟਵਰਕ ਆ ਗਿਆ। 4 ਬਿੱਲ ਭੇਜ ਦਿੱਤੇ। |
| 11 | After the owner says yes | Done. The van will pick up 9 Horlicks on Tuesday. | हो गया। मंगलवार को गाड़ी 9 हॉर्लिक्स ले जाएगी। | ਹੋ ਗਿਆ। ਮੰਗਲਵਾਰ ਨੂੰ ਗੱਡੀ 9 ਹੌਰਲਿਕਸ ਲੈ ਜਾਵੇਗੀ। |
| 12 | Microphone consent | To make bills by itself, this phone listens at the counter. Voices become text; the audio is never stored. Allow? | बिल अपने-आप बनाने के लिए यह फ़ोन काउंटर पर सुनता है। आवाज़ से सिर्फ़ टेक्स्ट बनता है, आवाज़ रखी नहीं जाती। इजाज़त दें? | ਬਿੱਲ ਆਪਣੇ-ਆਪ ਬਣਾਉਣ ਲਈ ਇਹ ਫ਼ੋਨ ਕਾਊਂਟਰ 'ਤੇ ਸੁਣਦਾ ਹੈ। ਆਵਾਜ਼ ਤੋਂ ਸਿਰਫ਼ ਟੈਕਸਟ ਬਣਦਾ ਹੈ, ਆਵਾਜ਼ ਰੱਖੀ ਨਹੀਂ ਜਾਂਦੀ। ਇਜਾਜ਼ਤ ਦਿਓ? |

(The prompt asked for ten; rows 11 and 12 cover the confirmation and the consent screen, which judges check under C5.) The "·" in row 3 separates button labels; it is not UI copy. **The approve button repeats the verb of the question** ("Return them?" → "Yes, return"), so a give request and a take request never share a label; if a screen needs one generic label, use "ठीक है" / "ਠੀਕ ਹੈ" / "OK".

### Re-toning the prompt 16 templates

Checked against the principles above, the current English templates are close. Changes to make when the templates are next edited (not done in this PR, which is brand only):
- Lead with the count and item, drop "pcs of" → "9 Horlicks 500 g", matching row 1.
- Drop the batch code from owner messages (owners don't use batch codes; keep it in the dashboard and documents).
- "may not sell here in time" → "may not sell here" (shorter; the date already says "in time").
- Hindi: "क्या … भेज दें?" → "… भेजें?" (shorter, still polite); keep "गाड़ी" for van.

## 9. Motion

Motion explains a change; it never decorates. AGENTS.md §6 applies: M3 Expressive `MotionScheme` springs on Android, Motion (`motion/react`) on the web, `prefers-reduced-motion` respected, no animation cut for offline support.

### What moves and why

| Moment | What moves | Spring | Why |
|---|---|---|---|
| A new approval arrives | The card slides in from the top of the list; others move down | Default spatial | The owner sees where it came from |
| Owner taps Approve | Button morphs to a "Done" state (check icon plus the word); card collapses out | Fast spatial (morph), default effects (colour) + a confirm haptic | Confirms the tap was heard, then gets out of the way |
| Chips appear as a customer speaks | Each item chip pops in where it will stay | Fast spatial | Shows the phone is listening, live |
| Bill saved | The amount settles; a success colour fades in | Default effects | Money never bounces |
| One-tap question ("₹10 or ₹20?") | Sheet rises from the bottom | Default spatial | Bottom sheets are where answers live |
| Selection (nav, segmented buttons, chips) | Shape morphs (round ↔ squircle) | Fast spatial | M3 Expressive selection |
| Delivery route re-orders | Stops slide to their new places | Slow spatial | The driver can follow which stop moved |
| Dashboard plan updates, numbers change | Rows re-order; numbers count to the new value | Default spatial (rows), default effects (numbers) | The distributor sees what changed |
| Screen to screen | Shared element where content moves (approval card → detail); otherwise fade-through | Default spatial | Continuity |
| Predictive back | Screen scales and follows the gesture | System | Android 14+ behaviour |

**Never animate:** money values with overshoot, error text, the checksum result, anything while the owner is mid-tap. Nothing loops except the listening indicator, and that stops when the mic stops.

### Springs

Android uses `MotionScheme.expressive()` in the shop and delivery apps (springs with a little overshoot for containers) and `MotionScheme.standard()` for the dashboard's web equivalents. Values are the M3 motion tokens (damping ratio, stiffness); **confirm them against `MotionTokens` in material3 1.5.x when prompt 07 writes the theme.**

The web uses Motion's physical spring: `damping = 2 × ratio × √stiffness` (mass 1).

| Token | Use | Android (ratio / stiffness) | Motion web (`stiffness`, `damping`, `mass: 1`) |
|---|---|---|---|
| spatial.fast | Chips, toggles, shape morph | 0.6 / 800 (expressive) | `{ type: "spring", stiffness: 800, damping: 34 }` |
| spatial.default | Cards, sheets, list moves | 0.8 / 380 (expressive) | `{ type: "spring", stiffness: 380, damping: 31 }` |
| spatial.slow | Route re-order, large panels | 0.8 / 200 (expressive) | `{ type: "spring", stiffness: 200, damping: 23 }` |
| effects.fast | Colour and opacity on press | 1.0 / 3800 | `{ type: "spring", stiffness: 3800, damping: 123 }` |
| effects.default | Colour, numbers, fades | 1.0 / 1600 | `{ type: "spring", stiffness: 1600, damping: 80 }` |
| effects.slow | Long fades | 1.0 / 800 | `{ type: "spring", stiffness: 800, damping: 57 }` |
| dashboard spatial.default | Web dashboard rows (standard scheme, no overshoot) | 0.9 / 700 (standard) | `{ type: "spring", stiffness: 700, damping: 48 }` |
| dashboard spatial.fast | Web dashboard small moves | 0.9 / 1400 (standard) | `{ type: "spring", stiffness: 1400, damping: 67 }` |
| dashboard spatial.slow | Web dashboard large panels | 0.9 / 300 (standard) | `{ type: "spring", stiffness: 300, damping: 31 }` |

Reduced motion: spatial springs become a 150 ms opacity fade; effects stay (they don't move anything).

Haptics (Android): `CONFIRM` on approve and on a saved bill, `REJECT` on a failed action, nothing on scroll or navigation.

## 10. Contrast

`CONTRAST.md` checks 29 pairs per mode per direction (174 in all): on-surface and on-surface-variant text, every role colour used as text on surface and surface-container, every on-role on its role and on its container, and the outline (3:1). **Result: 0 failures in all three directions, light and dark.** Bahi body text: 15.2:1 light, 15.0:1 dark; the lowest Bahi text pair is 5.1:1. Rebuild with `python3 design/brand/tools/build.py` after any palette change.

## 11. AI-slop check (AGENTS.md §6)

| Banned pattern | Status |
|---|---|
| Coloured accent bars on cards | None. Cards are flat containers |
| Glow or gradient highlights; purple or blue gradients | None. All fills flat |
| Pill rows of tags as decoration | None. The only tag is "Synthetic"/"Simulated", which is required |
| Uppercase eyebrow labels | None. Sentence case everywhere |
| Numbered circles, tick bubbles as decoration | None. The approve "Done" state is a functional confirmation |
| Emoji as icons | None. Material Symbols only |
| Generic 3-card feature rows | None |
| Lorem ipsum, placeholder avatars | None. Real products, MRPs and shop names from the seed |
| Em dashes in UI copy | None in any example string |

## 12. Open items

- Check the paper surface in direct sun on a real S24 and a cheap phone before prompt 07 freezes the tokens; if it washes out, raise `surface` towards white (Dhoop's rule).
- **Native review** of every Hindi and Punjabi string in §8 and in the previews (Parv to arrange, same reviewer as the prompt 16 templates).
- **Blocker for any shipped use of the wordmark:** outline it (Fraunces text → paths). As `<img>` or in an OG renderer the font `@import` does not load and it falls back to Georgia. (History: the v1 `og.png` used Fraunces; the design v2 `web/og.png` uses Anek Latin and Kalam from `og.html`.)
- ~~Prompt 07: tokens, springs, type scale, chart colours~~ Done in prompt 07 (`design/tokens.json`, `design/DESIGN.md`). UI type changed to Noto (§6).
- Prompt 07 or 18: copy the adaptive icon layers into the app modules.
- Apply the §8 re-toning to `backend/messaging/templates.json` and clear the `brand` review flags.
