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
  /** Camera push on top of the framing, 1.08 to 1.15. Default 1.1. */
  scale?: number;
  /** Framing while this focus holds, if it differs from the cut's: the camera moves there. */
  view?: View;
  what: string;
};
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
  /** Push and highlight for each UI element the narration names, in this cut. */
  focus?: Focus[];
};

// F02 is one continuous S24 screen recording of the staged sale, with the microphone on; the UPI
// notification shade is pulled down inside the same take (FOOTAGE.md). One knob: the second of
// F02 that plays at 0:20. Set it when the file arrives.
export const F02_TRIM = {
  b2: 0, // plays at 0:20: the customer speaks at 0:28, the shade is down 0:36 to 0:41, "Saved" by 0:41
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
  // F04: the Route book with Run agent (clip 2.5 s on).
  b3Run: {
    clip: "F04", from: 65, to: 70.2, trim: 2.5, frame: "browser", label: "dashboard, Run agent", view: [0.08, 0.0, 0.92],
    stills: [{ src: "dash-book.png", until: 70.2 }],
    focus: [{ from: 66.4, to: 70.0, box: [0.742, 0.272, 0.812, 0.318], scale: 1.12, what: "Run agent button" }],
  },
  // F04 runs on from clip 13.8 s: the Overview, the Agent log (clip 20 s), the Route book with the Horlicks
  // carton (clip 30 s). The camera moves to each part as the narration reaches it.
  b3Plan: {
    clip: "F04", from: 70, to: 93.6, trim: 13.8, frame: "browser", label: "dashboard, the plan", view: [0.1, 0.04, 0.88],
    stills: [{ src: "dash-plan.png", until: 93.6 }],
    focus: [
      { from: 70.6, to: 76.2, box: [0.163, 0.328, 0.327, 0.445], scale: 1.12, view: [0.12, 0.04, 0.86], what: "Stock at risk ₹5,018" },
      { from: 76.4, to: 85.8, box: [0.302, 0.44, 0.835, 0.532], scale: 1.08, view: [0.25, 0.1, 0.64], what: "Agent log: Refused" },
      { from: 86.4, to: 93.4, box: [0.5, 0.7, 0.958, 0.915], scale: 1.1, view: [0.08, 0.08, 0.92], what: "Horlicks carton: 6 and 3" },
    ],
  },
  b3Owner1: {
    clip: "F05", from: 93.6, to: 102.6, trim: 0, frame: "phone", label: "S24 offer",
    stills: [{ src: "shop-inbox.png", until: 97 }, { src: "shop-offer-stamp.png", until: 102.6 }],
    focus: [{ from: 94.2, to: 99.4, box: [0.07, 0.405, 0.95, 0.465], scale: 1.1, what: "Credit note ₹2,160" }],
  },
  b3Owner2: {
    clip: "F06", from: 93.6, to: 102.6, trim: 5, frame: "phone", label: "phone 2 offer",
    stills: [{ src: "shop-offer.png", until: 100 }, { src: "shop-offer-only.png", until: 102.6 }],
    focus: [
      { from: 95.2, to: 99.8, box: [0.1, 0.535, 0.64, 0.578], scale: 1.1, what: "You sell about 3 a week" },
      { from: 100.4, to: 102.6, box: [0.5, 0.115, 0.99, 0.255], scale: 1.08, what: "Only 3 stamp" },
    ],
  },
  // F07: Answer for owners, the demo panel marked Simulated (clip 7.6 s on), then the finished plan (clip 26 s).
  b3Answers: {
    clip: "F07", from: 102.4, to: 109.6, trim: 7.6, frame: "browser", label: "dashboard, answers",
    stills: [{ src: "dash-approvals.png", until: 109.6 }],
    view: [0.3, 0.0, 0.7],
    focus: [{ from: 103.2, to: 109.4, box: [0.772, 0.008, 0.996, 0.205], scale: 1.1, what: "Answer for owners, Simulated" }],
  },
  b3Replan: {
    clip: "F07", from: 109.4, to: 115.5, trim: 26, frame: "browser", label: "dashboard, re-planned",
    stills: [{ src: "dash-plan.png", until: 115.5 }],
    view: [0.28, 0.3, 0.7],
    focus: [{ from: 110.0, to: 115.0, box: [0.503, 0.715, 0.958, 0.915], scale: 1.08, what: "Splits after the answers" }],
  },
  b4Docs: {
    clip: "F07", from: 115, to: 123.4, trim: 58, frame: "browser", label: "dashboard, documents",
    stills: [{ src: "dash-documents.png", until: 123.4 }],
    view: [0.14, 0.1, 0.86],
    focus: [{ from: 115.8, to: 122.8, box: [0.535, 0.262, 0.968, 0.78], scale: 1.08, what: "Draft invoice for the accountant" }],
  },
  // F08 slides from the route to stop 1 at clip 4.5 to 5.0 s; we dissolve over that instead of showing the slide.
  b4Route: {
    clip: "F08", from: 123.2, to: 127.8, trim: 0, frame: "phone", label: "delivery app, route",
    stills: [{ src: "van-route.png", until: 127.8 }],
    focus: [{ from: 123.8, to: 127.2, box: [0.075, 0.402, 0.965, 0.545], scale: 1.08, what: "Stop 1: the pick-up" }],
  },
  b4Stop: {
    clip: "F08", from: 127.4, to: 132.2, trim: 5.0, frame: "phone", label: "delivery app, stop 1",
    stills: [{ src: "van-route.png", until: 132.2 }],
  },
  b4Count: {
    clip: "F08", from: 132, to: 140.4, trim: 23, frame: "phone", label: "delivery app, count",
    stills: [{ src: "van-count.png", until: 140.4 }],
    focus: [{ from: 132.8, to: 137.6, box: [0.075, 0.428, 0.965, 0.66], scale: 1.08, what: "Count: 3 of 3 agreed" }],
  },
  b4Twin: {
    clip: "F08-twin", from: 140.2, to: 145.5, trim: 1.5, frame: "browser", label: "dashboard, stock by shop",
    stills: [{ src: "dash-twin.png", until: 145.5 }],
    view: [0.15, 0.18, 0.82],
    focus: [{ from: 140.9, to: 145, box: [0.163, 0.448, 0.736, 0.536], scale: 1.1, what: "Sri Sai Super Mart's lots" }],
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
  [28, 35], // "Three Parle-G and one Surf, please."
  [47, 52], // "One Surf and one Good Day, please."
];

export type CaptionKind = "voice" | "customer";
export type CaptionRow = { start: number; end: number; text: string; kind: CaptionKind };

// Every voice line in VOICEOVER.md, and the customer's two lines. No row runs faster than
// 150 words a minute (scripts/check-content.mjs checks it). Long rows are split into short
// captions in captions.ts.
export const voiceRows: CaptionRow[] = [
  // Beat 1: the hook, then the loop the product runs.
  { start: 1.9, end: 6.4, kind: "voice", text: "On one shelf, stock expires. A kilometre away, it runs out." },
  { start: 6.6, end: 8.2, kind: "voice", text: "Nobody sees both shelves." },
  { start: 8.4, end: 9.2, kind: "voice", text: "Stockbridge does." },
  { start: 9.4, end: 13.1, kind: "voice", text: "A phone at the counter turns sales into bills." },
  { start: 13.3, end: 19.9, kind: "voice", text: "An AI agent sends expiring stock to a shop that sells it, on the van's route." },
  // Beat 2: the counter (timing fixed by the F02 take).
  { start: 20.3, end: 27.6, kind: "voice", text: "At the counter, the phone listens only when the owner turns it on. Audio is never stored." },
  { start: 28.2, end: 34.6, kind: "customer", text: "Three Parle-G and one Surf, please." },
  { start: 35, end: 46.6, kind: "voice", text: "He pays fifty rupees by UPI. Nobody types. The payment is the checksum: the items must add up to the amount paid." },
  { start: 47.2, end: 51.8, kind: "customer", text: "One Surf and one Good Day, please." },
  { start: 52, end: 61.6, kind: "voice", text: "Two baskets make thirty rupees. So it doesn't guess. It asks one question, and the owner answers with one tap." },
  { start: 62, end: 64.8, kind: "voice", text: "Cash sales take one tap too." },
  // Beat 3: one run of the agent.
  { start: 65.2, end: 69.8, kind: "voice", text: "This is the distributor's dashboard. One click, and the agent runs." },
  { start: 70.0, end: 76.2, kind: "voice", text: "It finds five batches that won't sell in time: about five thousand rupees at risk." },
  { start: 76.4, end: 85.8, kind: "voice", text: "First, what it refuses. This bread has two days left. Moving it only moves the loss, so it drafts a brand claim instead." },
  { start: 86.0, end: 93.4, kind: "voice", text: "The rest it plans with an optimiser: nine jars of Horlicks, six to Manjunatha, three to New Hira." },
  { start: 93.6, end: 99.8, kind: "voice", text: "Both owners are asked on their phones. Neither sees the other's sales." },
  { start: 100.0, end: 102.2, kind: "voice", text: "Manjunatha says: only three." },
  { start: 102.4, end: 108.4, kind: "voice", text: "We answer for the other owners from the dashboard, marked Simulated. One says no." },
  { start: 108.6, end: 114.8, kind: "voice", text: "It re-plans at once and finds two more shops, without asking Sri Sai again." },
  // Beat 4: the van.
  { start: 115.2, end: 122.8, kind: "voice", text: "When both owners say yes, it drafts the credit note and invoices for the accountant." },
  { start: 123.2, end: 131.6, kind: "voice", text: "The move rides the van that already visits. The driver's route changes live." },
  { start: 132.2, end: 144.6, kind: "voice", text: "At the first shop the driver counts, the owner taps confirm, and the distributor's live stock view updates." },
  // Beat 5: what we measured.
  { start: 145.0, end: 153.2, kind: "voice", text: `We measured it. On ${n.upiBills} synthetic UPI sales, reading the words alone saved ${n.wrongWordsOnly} bills wrong without warning.` },
  { start: 153.4, end: 156.9, kind: "voice", text: "Checking them against the UPI amount: zero." },
  { start: 157.1, end: 164.7, kind: "voice", text: `In a year-long simulation of a distributor with ${n.backtestShops} shops, expired stock fell by ${n.expiredDropPct} percent.` },
  // Beat 6: the model and the close.
  { start: 165.2, end: 170.6, kind: "voice", text: "Our proposed model: the distributor pays per active shop; shops use it free." },
  { start: 170.8, end: 174.2, kind: "voice", text: "JanAI Café helpers earn by setting shops up." },
  { start: 174.4, end: 177.0, kind: "voice", text: "We're Team Terra, from Thapar Institute." },
  { start: 177.2, end: 179.4, kind: "voice", text: "This is Stockbridge." },
];
