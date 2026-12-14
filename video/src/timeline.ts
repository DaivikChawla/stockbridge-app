// The whole cut in one place. Times are seconds from the start of the video (30 fps, 3:00).
// Beats and voice rows follow video/VOICEOVER.md. To re-time the cut, edit this file only.
import type { ClipId } from "./media";
import { numbers as n } from "./numbers.ts";

export const FPS = 30;
export const DURATION_S = 180;
export const DURATION_FRAMES = DURATION_S * FPS;

export type BeatId = "title" | "problem" | "counter" | "agent" | "van" | "evals" | "close";
export const beats: Record<BeatId, { start: number; end: number }> = {
  title: { start: 0, end: 3 },
  problem: { start: 3, end: 20 },
  counter: { start: 20, end: 65 },
  agent: { start: 65, end: 115 },
  van: { start: 115, end: 145 },
  evals: { start: 145, end: 165 },
  close: { start: 165, end: 180 },
};

// Per-beat voice files (voice/beat<n>.mp3) start here. voice/voiceover.mp3 starts at 0:00.
export const voiceBeatStarts = [2, 20, 65, 115, 145, 165] as const;

export type FrameKind = "camera" | "phone" | "browser";
export type Still = { src: string; until: number; pan?: boolean };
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
  /** Sound of the clip. Only F01 (the counter) has sound worth using. */
  volume?: "counter" | "quiet";
};

// F01 (camera) and F02 (S24 screen) are recorded at the same time but started separately.
// Set this once: the time of one visible moment in F02 minus its time in F01 (for example the
// "Saved ₹50" chit appearing). Every F02 trim is then its F01 trim plus this, so they stay in sync.
export const F02_MINUS_F01 = 0;
const counterA = { trim: 0 }; // the second of F01 that plays at 0:20
const counterB = { trim: 21 }; // the second of F01 that plays at 0:41 (after the UPI shade)

// Every use of every clip. When footage arrives, set `trim` so the right moment plays.
export const cuts = {
  b1Counter: { clip: "F01", from: 3, to: 9.5, trim: 0, frame: "camera", volume: "quiet", label: "counter, wide", stills: [{ src: "packs", until: 9.5 }] },
  b2CounterA: { clip: "F01", from: 20, to: 41, trim: counterA.trim, frame: "camera", volume: "counter", label: "counter, staged sale", stills: [{ src: "packs", until: 41 }] },
  b2CounterB: { clip: "F01", from: 41, to: 65, trim: counterB.trim, frame: "camera", volume: "counter", label: "counter, staged sale", stills: [{ src: "packs", until: 65 }] },
  b2PhoneA: {
    clip: "F02", from: 20, to: 36, trim: counterA.trim + F02_MINUS_F01, frame: "phone", label: "S24 screen",
    stills: [{ src: "shop-listening.png", until: 28 }, { src: "shop-heard.png", until: 36 }],
  },
  b2Shade: { clip: "F03", from: 36, to: 41, trim: 0, frame: "phone", label: "S24 UPI notification", stills: [{ src: "shop-shade.png", until: 41 }] },
  b2PhoneB: {
    clip: "F02", from: 41, to: 65, trim: counterB.trim + F02_MINUS_F01, frame: "phone", label: "S24 screen",
    stills: [{ src: "shop-paid-first.png", until: 52 }, { src: "shop-two-baskets.png", until: 57 }, { src: "shop-basket-paid.png", until: 65 }],
  },
  b3Run: {
    clip: "F04", from: 65, to: 90, trim: 0, frame: "browser", label: "dashboard, agent run",
    stills: [{ src: "dash-book.png", until: 76 }, { src: "dash-plan.png", until: 90 }],
  },
  b3Owner1: {
    clip: "F05", from: 90, to: 104, trim: 0, frame: "phone", label: "S24 offer",
    stills: [{ src: "shop-inbox.png", until: 96 }, { src: "shop-offer-stamp.png", until: 104 }],
  },
  b3Owner2: {
    clip: "F06", from: 90, to: 104, trim: 0, frame: "phone", label: "phone 2 offer",
    stills: [{ src: "shop-offer.png", until: 99 }, { src: "shop-offer-only.png", until: 104 }],
  },
  b3Answers: { clip: "F07", from: 104, to: 115, trim: 0, frame: "browser", label: "dashboard, answers", stills: [{ src: "dash-approvals.png", until: 115 }] },
  b4Docs: { clip: "F07", from: 115, to: 123, trim: 58, frame: "browser", label: "dashboard, documents", stills: [{ src: "dash-documents.png", until: 123 }] },
  b4Route: { clip: "F08", from: 123, to: 132, trim: 0, frame: "phone", label: "delivery app, route", stills: [{ src: "van-route.png", until: 132 }] },
  b4Count: { clip: "F08", from: 132, to: 140, trim: 23, frame: "phone", label: "delivery app, count", stills: [{ src: "van-count.png", until: 140 }] },
  b4Twin: { clip: "F08-twin", from: 140, to: 145, trim: 0, frame: "browser", label: "dashboard, stock by shop", stills: [{ src: "dash-twin.png", until: 145 }] },
  b5Evals: { clip: "F09", from: 145, to: 156.8, trim: 0, frame: "browser", label: "dashboard, impact and evals", stills: [{ src: "dash-evals.png", until: 156.8, pan: true }] },
  b6Team: { clip: "F10", from: 165, to: 172, trim: 0, frame: "camera", label: "the team", stills: [{ src: "team", until: 172 }] },
} satisfies Record<string, Cut>;

// F01 sound: full while the customer speaks, low under the narration.
export const counterSoundFull: Array<[number, number]> = [
  [28, 35], // "Bhaiya, teen Parle-G ek Surf dena."
  [47, 52], // "Ek Surf, ek Good Day de do."
];

export type CaptionKind = "voice" | "customer";
export type CaptionRow = { start: number; end: number; text: string; kind: CaptionKind };

// Every voice line in VOICEOVER.md, and the English subtitles of the Hindi lines.
// Long rows are split into short captions in captions.ts.
export const voiceRows: CaptionRow[] = [
  { start: 2, end: 8.6, kind: "voice", text: "On one shelf, stock expires. A kilometre away, it runs out. Nobody sees both shelves." },
  { start: 8.8, end: 19.6, kind: "voice", text: "Stockbridge is an AI agent that tracks kirana stock by listening at the counter, and moves stock that won't sell in time to a nearby shop that will." },
  { start: 20.3, end: 27.6, kind: "voice", text: "At the counter, the phone listens only after the owner turns it on, with consent. Audio is never stored." },
  { start: 28.2, end: 34.6, kind: "customer", text: "Three Parle-G and one Surf, please." },
  { start: 35, end: 46.6, kind: "voice", text: "He pays fifty rupees by UPI. Nobody types. The payment is the checksum: the items must add up to the amount paid." },
  { start: 47.2, end: 51.8, kind: "customer", text: "One Surf and one Good Day, please." },
  { start: 52, end: 61.6, kind: "voice", text: "Two baskets make thirty rupees. So it doesn't guess. It asks one question, and the owner answers with one tap." },
  { start: 62, end: 64.8, kind: "voice", text: "Cash sales take one tap too." },
  { start: 65.2, end: 70.1, kind: "voice", text: "Now the distributor's view: ten shops from Jayanagar to JP Nagar. The agent runs." },
  { start: 70.3, end: 76.1, kind: "voice", text: "It finds five batches that won't sell before they expire: about five thousand rupees at risk." },
  { start: 76.3, end: 85.8, kind: "voice", text: "First, what it refuses. This bread has two days left. Moving it would only move the loss, so it drafts a claim to the brand instead." },
  { start: 86, end: 99.2, kind: "voice", text: "The rest it plans with an optimiser: nine jars of Horlicks, six to Manjunatha Provisions, three to New Hira. Both owners are asked on their own phones. A receiving shop never sees the other shop's sales." },
  { start: 99.4, end: 103.9, kind: "voice", text: "Manjunatha says: only three. Another owner says no." },
  { start: 104.1, end: 114.8, kind: "voice", text: "Here we answer for the other owners from the dashboard, and the screen marks those answers Simulated. The agent re-plans at once, gives New Hira three more, and doesn't ask the first shop again." },
  { start: 115.2, end: 122.8, kind: "voice", text: "When both owners say yes, it drafts the credit note and invoices for the accountant." },
  { start: 123.2, end: 131.6, kind: "voice", text: "The move rides the van that already visits. The driver's route changes live." },
  { start: 132.2, end: 144.6, kind: "voice", text: "At the first shop the driver counts, the owner taps confirm, and the distributor's live stock view updates." },
  { start: 145.2, end: 152.6, kind: "voice", text: `We measured it. On ${n.upiBills} synthetic counter conversations paid by UPI, reading the words alone saved ${n.wrongWordsOnly} bills wrong without warning.` },
  { start: 152.8, end: 156.6, kind: "voice", text: "Checking them against the UPI amount: zero." },
  { start: 156.9, end: 164.6, kind: "voice", text: `In a year-long simulation of a distributor with ${n.backtestShops} shops, expired stock fell by ${n.expiredDropPct} percent.` },
  { start: 165.2, end: 169.8, kind: "voice", text: "Our proposed model: the distributor pays per active shop, and shops use it free." },
  { start: 169.9, end: 173, kind: "voice", text: "JanAI Café helpers earn by setting shops up." },
  { start: 173.2, end: 179.4, kind: "voice", text: "We are Team Terra, from Thapar Institute. This is Stockbridge." },
];
