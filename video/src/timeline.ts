// The whole cut in one place. Times are seconds from the start of the video (30 fps, 3:00).
// Beats and voice rows follow video/VOICEOVER.md. To re-time the cut, edit this file only.
import type { ClipId } from "./media";
import { numbers as n } from "./numbers.ts";

export const FPS = 30;
export const DURATION_S = 180;
export const DURATION_FRAMES = DURATION_S * FPS;

export type BeatId = "hook" | "counter" | "agent" | "van" | "evals" | "close";
export const beats: Record<BeatId, { start: number; end: number }> = {
  hook: { start: 0, end: 20 },
  counter: { start: 20, end: 65 },
  agent: { start: 65, end: 115 },
  van: { start: 115, end: 145 },
  evals: { start: 145, end: 165 },
  close: { start: 165, end: 180 },
};
/** The closing card on the carbon sheet starts here (Close.tsx); captions turn dark with it. */
export const FINAL_CARD_AT = 176.4;

export const beatOrder: BeatId[] = ["hook", "counter", "agent", "van", "evals", "close"];

// Per-beat voice files (voice/beat<n>.mp3) start here. voice/voiceover.mp3 starts at 0:00.
export const voiceBeatStarts = [1.9, 20, 65, 115, 145, 165] as const;

// The chapter rail, top left. Beat 1 names the hackathon problem instead of a chapter.
export type Chapter = { from: number; to: number; n?: number; label: string };
export const chapters: Chapter[] = [
  { from: 1.9, to: 20, label: "Problem statement 5.1 · Agentic AI" },
  { from: 20, to: 65, n: 1, label: "The counter" },
  { from: 65, to: 115, n: 2, label: "The agent" },
  { from: 115, to: 145, n: 3, label: "The van" },
  { from: 145, to: 165, n: 4, label: "Proof" },
  { from: 165, to: 176.4, n: 5, label: "Business" },
];

// Honesty labels that cover a whole stretch, top right (AGENTS.md section 5, ADR-042).
export const labels: Array<{ from: number; to: number; kind: "Staged" | "Synthetic"; text: string }> = [
  { from: 20, to: 65, kind: "Staged", text: "Staged: team members play the customer and the owner" },
  { from: 65, to: 145, kind: "Synthetic", text: "Synthetic demo route" },
];

export type FrameKind = "phone" | "browser";
export type Still = { src: string; until: number };
/** A UI region the narration names: box in fractions of the clip's picture [x0, y0, x1, y1]. */
export type Focus = {
  from: number;
  to: number;
  box: [number, number, number, number];
  /** Camera push on top of the framing, 1.08 to 1.15 (1 on phones: a highlight only, the screen stays whole). Default 1.1. */
  scale?: number;
  /** Framing while this focus holds, if it differs from the cut's: the camera moves there. */
  view?: View;
  what: string;
};
/** A patch over the recording, in fractions of the picture, filled with a token colour; `tag` puts a quiet label on it. */
export type Mask = { box: [number, number, number, number]; fill: "card" | "kraft"; tag?: string };
/** A crop of the recording: left, top and width, in fractions. The height follows from the frame's shape. */
export type View = [number, number, number];
export type Cut = {
  clip: ClipId;
  from: number;
  to: number;
  /** Seconds into the raw clip where this use starts. */
  trim: number;
  frame: FrameKind;
  /** Placeholder stills (public/stills), each shown until the given second. */
  stills: Still[];
  label: string;
  /** Sound of the clip. Only F02 (the counter, recorded with the mic on) has sound worth using. */
  volume?: "counter" | "quiet";
  /** Framing: show this part of the picture, scaled up to fill the frame (crop beats a tiny full window). */
  view?: View;
  /** Play the clip slower or faster (a still list can be slowed to fill the narration). Default 1. */
  rate?: number;
  /** Cover a bit of the recording: internal labels, or the app's loud demo note, replaced by a quiet tag. */
  masks?: Mask[];
  /** Push and highlight for each UI element the narration names, in this cut. */
  focus?: Focus[];
};

// F02 is one continuous S24 screen recording of the staged sale, with the microphone on; the UPI
// notification shade is pulled down inside the same take (FOOTAGE.md). One knob: the second of
// F02 that plays at 0:20. F02.mp4 is the 16 Dec take, already cut to 45.5 s (FOOTAGE.md), so it
// starts at 0: the first customer speaks at 0:28.5, the UPI banner shows 0:36 to 0:41, the ₹50 bill
// is Paid at 0:43.5, the second customer speaks at 0:47.5, the two baskets show at 0:54 and the
// owner's tap lands at 0:57, Paid by 0:58.7.
export const F02_TRIM = {
  b2: 0,
};

// Every use of every clip. Trims skip each recording's blank or loading frames and line the
// screen up with the narration (frames checked by hand, 14 Dec). Boxes were measured on frames
// extracted at the cut's clip time.
export const cuts = {
  b2Phone: {
    clip: "F02", from: 20, to: 65.5, trim: F02_TRIM.b2, frame: "phone", volume: "counter", label: "S24 counter, staged sale",
    stills: [
      { src: "shop-listening.png", until: 28 },
      { src: "shop-heard.png", until: 36 },
      { src: "shop-shade.png", until: 41 },
      { src: "shop-paid-first.png", until: 52 },
      { src: "shop-two-baskets.png", until: 57 },
      { src: "shop-basket-paid.png", until: 66 },
    ],
  },
  // Views are crops of the 1920 x 1080 recordings, measured on extracted frames (README: Framing and focus pushes).
  // The browser's picture is about 1318 x 730, so a view's height is about 0.98 x its width.
  // F04: the Route book with Run agent (clip 2.5 s on). The crop opens on the page's "Start here" line, then
// slides right to the button; the sidebar never shows.
  b3Run: {
    clip: "F04", from: 65, to: 70.2, trim: 2.5, frame: "browser", label: "dashboard, Run agent", view: [0.165, 0.07, 0.5],
    stills: [{ src: "dash-book.png", until: 70.2 }],
    focus: [{ from: 67.2, to: 70.0, box: [0.742, 0.272, 0.812, 0.318], scale: 1, view: [0.505, 0.07, 0.465], what: "Run agent button" }],
  },
  // F04 runs on from clip 13.8 s: the Overview (tiles only, never the map while it loads), then the Agent log
  // (clip 20 s on). The camera moves to each.
  b3Plan: {
    clip: "F04", from: 70, to: 86.6, trim: 13.8, frame: "browser", label: "dashboard, the plan", view: [0.155, 0.05, 0.485],
    stills: [{ src: "dash-plan.png", until: 93.6 }],
    focus: [
      { from: 70.6, to: 76.0, box: [0.165, 0.322, 0.322, 0.464], scale: 1.1, what: "Stock at risk ₹5,018" },
      { from: 77.0, to: 86.6, box: [0.305, 0.44, 0.712, 0.532], scale: 1.08, view: [0.29, 0.28, 0.45], what: "Agent log: Refused" },
    ],
  },
  // The Route book has nearly scrolled to the Horlicks carton by clip 31.9 s (it switches from the log at 30.4 s); a dissolve skips the page change and scroll.
  b3Carton: {
    clip: "F04", from: 86.0, to: 93.6, trim: 31.9, frame: "browser", label: "dashboard, the carton", view: [0.49, 0.5, 0.48],
    stills: [{ src: "dash-plan.png", until: 93.6 }],
    focus: [{ from: 87.0, to: 93.4, box: [0.5, 0.69, 0.96, 0.92], scale: 1, what: "Horlicks carton: 6 and 3" }],
  },
  // Phones keep their whole screen: a highlight, no push.
  b3Owner1: {
    clip: "F05", from: 93.6, to: 102.6, trim: 0, frame: "phone", label: "S24 offer",
    stills: [{ src: "shop-inbox.png", until: 97 }, { src: "shop-offer-stamp.png", until: 102.6 }],
    focus: [{ from: 94.2, to: 99.4, box: [0.08, 0.405, 0.92, 0.46], scale: 1, what: "Credit note ₹2,160" }],
  },
  // F06: the owner lowers 6 to 3 (clip 8 to 11 s); the app's own "Only 3" stamp lands at clip 12 s.
  b3Owner2: {
    clip: "F06", from: 93.6, to: 102.6, trim: 5, frame: "phone", label: "phone 2 offer",
    stills: [{ src: "shop-offer.png", until: 100 }, { src: "shop-offer-only.png", until: 102.6 }],
    focus: [{ from: 95.2, to: 99.6, box: [0.1, 0.543, 0.63, 0.566], scale: 1, what: "You sell about 3 a week" }],
  },
  // F07: Answer for owners, the demo panel marked Simulated (clip 7.6 s on); "One shop says No" at clip 13 s.
  b3Answers: {
    clip: "F07", from: 102.4, to: 109.6, trim: 7.6, frame: "browser", label: "dashboard, answers",
    stills: [{ src: "dash-approvals.png", until: 109.6 }],
    view: [0.7, 0.005, 0.3],
    // The panel's hint under "One shop says No" names the next shop it would refuse for; after the press at clip
    // 11.5 s it already names Mahaveer Kirana, which would contradict "New Hira says no". Covered.
    masks: [{ box: [0.778, 0.292, 0.99, 0.326], fill: "card" }],
    focus: [
      { from: 103.0, to: 106.4, box: [0.775, 0.012, 0.99, 0.08], scale: 1.08, what: "Answer for owners, Simulated" },
      { from: 106.8, to: 109.4, box: [0.775, 0.242, 0.93, 0.29], scale: 1, view: [0.712, 0.088, 0.285], what: "One shop says No" },
    ],
  },
  // The finished plan (clip 28 s on): 3 + 1 + 4 = 8 of the 9 placed, "1 still to place" on screen.
  // The planner's internal "new in v2" labels on splits 3 and 4 are covered with carton colour.
  b3Replan: {
    clip: "F07", from: 109.4, to: 115.5, trim: 28, frame: "browser", label: "dashboard, re-planned",
    stills: [{ src: "dash-plan.png", until: 115.5 }],
    view: [0.495, 0.535, 0.47],
    masks: [
      { box: [0.7562, 0.754, 0.7835, 0.771], fill: "kraft" },
      { box: [0.8676, 0.754, 0.8955, 0.771], fill: "kraft" },
    ],
    focus: [
      { from: 110.0, to: 112.6, box: [0.503, 0.672, 0.625, 0.718], scale: 1.08, what: "Sri Sai Super Mart gives: Yes" },
      { from: 112.8, to: 115.0, box: [0.508, 0.755, 0.915, 0.935], scale: 1.05, what: "Splits after the answers" },
    ],
  },
  // F07 Documents (clip 64.5 s on): Sri Sai's credit note CN-105, ₹960 for the 4 jars to Raghavendra. The app's
  // red demo note becomes a quiet Simulated tag.
  b4Docs: {
    clip: "F07", from: 115, to: 123.4, trim: 64.5, frame: "browser", label: "dashboard, documents",
    stills: [{ src: "dash-documents.png", until: 123.4 }],
    view: [0.528, 0.235, 0.45],
    masks: [{ box: [0.545, 0.362, 0.812, 0.422], fill: "card", tag: "Simulated: an owner's yes came from the demo panel" }],
    focus: [{ from: 116.0, to: 122.8, box: [0.545, 0.47, 0.96, 0.6], scale: 1, what: "Credit note lines" }],
  },
  // F08 in the order of the work: the route (clip 0 to 4.4 s, slowed: the list is still), the count (clip 23 s on),
  // then stop 1 waiting for the owner's Confirm (clip 7 s on). The recording has these screens in another order.
  b4Route: {
    clip: "F08", from: 123.2, to: 132.4, trim: 0, rate: 0.45, frame: "phone", label: "delivery app, route",
    stills: [{ src: "van-route.png", until: 132.4 }],
    focus: [{ from: 124.0, to: 131.6, box: [0.085, 0.412, 0.95, 0.538], scale: 1, what: "Stop 1: the pick-up" }],
  },
  b4Count: {
    clip: "F08", from: 132.2, to: 136.8, trim: 23, frame: "phone", label: "delivery app, count",
    stills: [{ src: "van-count.png", until: 136.8 }],
    focus: [{ from: 132.8, to: 136.4, box: [0.085, 0.437, 0.945, 0.655], scale: 1, what: "Count: 3 of 3 agreed" }],
  },
  b4Confirm: {
    clip: "F08", from: 136.6, to: 140.4, trim: 7, frame: "phone", label: "delivery app, owner confirms",
    stills: [{ src: "van-count.png", until: 140.4 }],
    focus: [{ from: 137.0, to: 140.0, box: [0.075, 0.405, 0.95, 0.532], scale: 1, what: "The owner taps Confirm" }],
  },
  b4Twin: {
    clip: "F08-twin", from: 140.2, to: 145.5, trim: 2, frame: "browser", label: "dashboard, stock by shop",
    stills: [{ src: "dash-twin.png", until: 145.5 }],
    // Title, legend, the three shops and the footnote; the empty page below is cropped away.
    view: [0.155, 0.085, 0.59],
    focus: [{ from: 140.9, to: 145, box: [0.51, 0.457, 0.733, 0.531], scale: 1, what: "Sri Sai's Horlicks lot" }],
  },
  b5Evals: {
    // From clip 13 s the Results page has stopped scrolling; the checksum rows hold still to the end.
    clip: "F09", from: 145, to: 157.2, trim: 14, frame: "browser", label: "dashboard, results",
    stills: [{ src: "dash-evals.png", until: 157.2 }],
    view: [0.2, 0.232, 0.74],
    focus: [
      { from: 148.2, to: 152.6, box: [0.244, 0.295, 0.9, 0.342], scale: 1.08, what: "46 of 224 bills" },
      { from: 152.9, to: 156.8, box: [0.244, 0.245, 0.9, 0.292], scale: 1.08, what: "0 of 224 bills" },
    ],
  },
} satisfies Record<string, Cut>;

// F02 sound (the S24 mic): full while the customer speaks, low under the narration.
export const counterSoundFull: Array<[number, number]> = [
  [28, 32], // "Three Parle-G and one Surf, please." (spoken 28.5 to 30.5)
  [47, 51], // "One Surf and one Good Day, please." (spoken 47.5 to 49.5)
];

export type CaptionKind = "voice" | "customer";
/** `gloss`: a quiet second line that explains a term for judges outside India, on its first use only. */
export type CaptionRow = { start: number; end: number; text: string; kind: CaptionKind; gloss?: string };

// Every voice line in VOICEOVER.md, and the customer's two lines. No row runs faster than
// 150 words a minute (scripts/check-content.mjs checks it). Long rows are split into short
// captions in captions.ts.
export const voiceRows: CaptionRow[] = [
  // Beat 1: the hook, then the loop the product runs.
  { start: 1.9, end: 6.3, kind: "voice", text: "On one shelf, stock expires. A kilometre away, it runs out." },
  { start: 6.5, end: 8.1, kind: "voice", text: "Nobody sees both shelves." },
  { start: 8.2, end: 9.0, kind: "voice", text: "Stockbridge does." },
  { start: 9.2, end: 12.8, kind: "voice", text: "A counter phone hears each sale and bills it." },
  { start: 13.0, end: 19.9, kind: "voice", text: "An AI agent sends expiring stock where it sells, on the van that already visits." },
  // Beat 2: the counter (timing fixed by the F02 take).
  { start: 20.3, end: 27.6, kind: "voice", text: "At the counter, the phone listens only when the owner turns it on. Audio is never stored." },
  { start: 28.2, end: 34.6, kind: "customer", text: "Three Parle-G and one Surf, please." },
  { start: 35, end: 46.6, kind: "voice", text: "He pays fifty rupees by UPI. Nobody types. The payment is the check: the items must add up to what was paid.", gloss: "UPI: India's instant bank payment" },
  { start: 47.2, end: 51.8, kind: "customer", text: "One Surf and one Good Day, please." },
  { start: 52, end: 61.6, kind: "voice", text: "Two different baskets both come to thirty rupees. So it doesn't guess. It asks one question, and the owner answers with one tap." },
  { start: 62, end: 64.8, kind: "voice", text: "Cash sales take one tap too." },
  // Beat 3: one run of the agent, true to the recorded dashboard (F04 to F07).
  { start: 65.2, end: 69.8, kind: "voice", text: "This is the distributor's dashboard. One click, and the agent runs." },
  { start: 70.0, end: 76.0, kind: "voice", text: "It finds five batches that won't sell in time: about five thousand rupees at risk." },
  { start: 76.2, end: 86.0, kind: "voice", text: "First, what it refuses: bread with two days left. Moving it only moves the loss, so it drafts a refund claim to the brand." },
  { start: 86.2, end: 93.4, kind: "voice", text: "The optimiser plans: nine Horlicks jars from Sri Sai, six to Manjunatha, three to New Hira." },
  { start: 93.6, end: 98.6, kind: "voice", text: "Each owner is asked on their phone. No shop sees another's sales." },
  { start: 100.0, end: 102.2, kind: "voice", text: "Manjunatha says: only three." },
  { start: 102.4, end: 108.6, kind: "voice", text: "In this demo we tap the other answers ourselves, marked Simulated. New Hira says no." },
  { start: 108.8, end: 114.9, kind: "voice", text: "It re-plans at once: two more shops step in, without asking Sri Sai again." },
  // Beat 4: the paperwork and the van.
  { start: 115.2, end: 122.8, kind: "voice", text: "When both owners say yes, it drafts credit notes and invoices for the accountant." },
  { start: 123.2, end: 131.6, kind: "voice", text: "The move rides the van that already visits. The driver's route changes live." },
  { start: 132.2, end: 144.6, kind: "voice", text: "At the first shop the driver counts, the owner taps confirm, and the distributor's live stock view updates." },
  // Beat 5: what we measured.
  { start: 145.0, end: 153.4, kind: "voice", text: `We tested ${n.upiBills} synthetic sales. Going by the words alone, ${n.wrongWordsOnly} bills were wrong and nobody was warned.` },
  { start: 153.6, end: 156.9, kind: "voice", text: "With the UPI check: none." },
  { start: 157.1, end: 164.7, kind: "voice", text: `In a year-long simulation of a distributor with ${n.backtestShops} shops, expired stock fell by ${n.expiredDropPct} percent.` },
  // Beat 6: the model and the close.
  { start: 165.2, end: 170.0, kind: "voice", text: "Proposed model: the distributor pays per active shop; shops use it free." },
  { start: 170.2, end: 174.2, kind: "voice", text: "Local JanAI Café helpers earn a fee setting shops up." },
  { start: 174.4, end: 176.2, kind: "voice", text: "Team Terra, Thapar Institute." },
  { start: 176.5, end: 179.6, kind: "voice", text: "Stockbridge: less stock expires, people still decide." },
];
