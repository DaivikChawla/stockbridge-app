// The video's design system: grid, type scale, colour roles and one motion language.
// Every scene takes its positions, sizes and timings from here. Colours come from tokens.ts
// (design/tokens.json, ADR-021); nothing here is a raw colour.
import { Easing } from "remotion";
import { carbonSheet, paper } from "./tokens";

// ---------------------------------------------------------------- grid
// 1920 x 1080. 96 px side margins, 12 columns, 24 px gutters. Top and bottom keep 54 px
// (5%, the title-safe band of a 1080p frame): the chapter rail sits on it, the captions end on it.
const W = 1920;
const H = 1080;
const MARGIN_X = 96;
const MARGIN_Y = 54;
const GUTTER = 24;
const COLS = 12;
const COL = (W - 2 * MARGIN_X - (COLS - 1) * GUTTER) / COLS; // 122

export const grid = {
  width: W,
  height: H,
  marginX: MARGIN_X,
  marginY: MARGIN_Y,
  gutter: GUTTER,
  col: COL,
  /** Left edge of column i (0 to 11). */
  x: (i: number) => MARGIN_X + i * (COL + GUTTER),
  /** Width of n columns and the gutters between them. */
  span: (n: number) => n * COL + (n - 1) * GUTTER,
  right: W - MARGIN_X,
  /** The chapter rail and the label opposite it. */
  railY: MARGIN_Y,
  /** Footage and chits live between these two lines. */
  stageTop: 108,
  stageBottom: 958,
  /** The last caption line ends here. */
  captionBottom: H - MARGIN_Y,
  /** The top of a two-line caption band (2 x 42 px x 1.25 plus padding): phones end above it. */
  captionTop: 896,
  /** The ledger page's red margin rule: outside the safe area, so it never cuts through content. */
  marginRule: 64,
  ledgerStep: 60,
} as const;

export type Rect = { x: number; y: number; w: number; h: number };

// Browser chrome: a 40 px bar and a 1 px ink border round a 16:9 picture (the recordings are 1920 x 1080).
export const BROWSER_BAR = 40;
export const BROWSER_BORDER = 1;
export const browserRect = (x: number, y: number, w: number): Rect => ({
  x,
  y,
  w,
  h: Math.round(((w - 2 * BROWSER_BORDER) * 9) / 16) + BROWSER_BAR + 2 * BROWSER_BORDER,
});

// Phones: the S24 and the test phones record 1080 x 2340 (9 : 19.5), in a 10 px ink bezel.
export const PHONE_BEZEL = 10;
export const phoneRect = (x: number, y: number, h: number): Rect => ({
  x,
  y,
  h,
  w: Math.round(((h - 2 * PHONE_BEZEL) * 9) / 19.5 + 2 * PHONE_BEZEL),
});

/** The dashboard: 1320 px, 69% of the frame width, top of the stage. It leaves the side column (384 px) wide
 * enough for the agent's ledger card and a callout's text in 3 or 4 lines (a stated grid exception). */
const BROWSER_W = 1320;
/** Its picture area is cut to end above a two-line caption (every cut frames a crop, so the picture need not be 16:9). */
export const BROWSER: Rect = { x: grid.x(0), y: grid.stageTop, w: BROWSER_W, h: grid.captionTop - 16 - grid.stageTop };
/** The column beside it, for one card at a time. */
export const SIDE = { x: grid.x(0) + BROWSER_W + grid.gutter, w: grid.right - (grid.x(0) + BROWSER_W + grid.gutter) } as const;
/** One phone, as tall as it can be with its bottom clear of a two-line caption. */
export const PHONE_H = grid.captionTop - grid.stageTop - grid.gutter;
export const phoneAt = (col: number, cols = 3): Rect => {
  const r = phoneRect(0, grid.stageTop, PHONE_H);
  return { ...r, x: Math.round(grid.x(col) + (grid.span(cols) - r.w) / 2) };
};

// ---------------------------------------------------------------- type
// Anek (the brand sans, variable width) and Kalam (the agent's red hand). Figures are tabular.
export const type = {
  display: 150, // a beat's hero number
  displaySmall: 120,
  title: 60, // scene title
  stat: 72, // a number inside a sentence
  calloutTitle: 40,
  calloutBody: 28,
  body: 32,
  hand: 48,
  caption: 42,
  label: 22, // Synthetic, Staged, sources, the rail
  min: 20,
} as const;

export const tracking = {
  display: "-0.03em",
  title: "-0.02em",
  body: "0em",
} as const;

export const leading = { tight: 1.02, title: 1.1, body: 1.3, caption: 1.25 } as const;

// ---------------------------------------------------------------- colour roles
export const colour = {
  ground: paper.paper,
  card: paper.card,
  ink: paper.ink,
  quiet: paper.inkSoft,
  rule: paper.rule,
  /** Carton objects only: masks over the dashboard's carton. */
  kraft: paper.kraft,
  /** The one accent: only on what the narration points at right now. */
  accent: paper.munim,
  good: paper.stamp,
  synthetic: paper.carbon,
  estimate: paper.warning,
  dark: carbonSheet,
} as const;

// ---------------------------------------------------------------- motion
// One spring for everything that enters (critically damped, no overshoot), faster eased exits,
// a 5-frame stagger between siblings, slow eased camera moves.
export const motion = {
  enter: { config: { damping: 200 }, durationInFrames: 20 },
  exitFrames: 12,
  exitEase: Easing.bezier(0.4, 0, 1, 1),
  fadeEase: Easing.bezier(0.33, 0, 0.67, 1),
  stagger: 5,
  rise: 16, // px a card travels as it lands
  frameRise: 28, // px a phone or browser travels as it lands
  frameScaleFrom: 0.97,
  dissolveFrames: 12, // content change inside a frame that stays put
  cameraIn: 54, // frames
  cameraOut: 42,
  cameraEase: Easing.bezier(0.65, 0, 0.35, 1),
  markDelay: 6, // the outline starts drawing this many frames after the push starts
  markDraw: 12,
  countFrames: 26,
  countEase: Easing.bezier(0.16, 1, 0.3, 1),
  beatTransition: 18, // dip through the paper between beats: 9 frames out, 9 in
  maxScale: 1.15,
} as const;

/** Highlight: one style everywhere, an accent outline drawn round what the narration names. */
export const highlight = { stroke: 4, pad: 8, radius: 10 } as const;

// ---------------------------------------------------------------- signature motion (p50)
// One camera over a paper desk, kinetic type, drawn ink and shared elements. The same restraint
// everywhere: one hero motion per scene, text still while it is read, transforms exactly none at rest.
export const signature = {
  /** Durations, in frames. */
  entrance: 20, // 18 to 24
  flight: 30, // 24 to 36: a shared element travelling between two places
  camera: 54, // 40 to 90: a desk camera move
  exit: 12, // 10 to 14
  /** Shared-element and desk-camera ease: slow out, slow in, no overshoot. */
  flightEase: Easing.bezier(0.65, 0, 0.35, 1),
  /** Devices and the browser are laid onto the desk: a gentle tilt that settles flat on the shared spring. */
  tilt: { rotateX: 9, rotateY: -3, perspective: 1900 },
  /** Kinetic words: each rises 16 px, sharpens from a 6 px blur, 3 frames after the last; 14 frames each. */
  word: { rise: 16, blur: 6, stagger: 3, frames: 14 },
  /** The rubber stamp: lands from 1.15x over 8 frames, a 2-frame ink spread, a 1 px shake. No bounce. */
  stamp: { from: 1.15, land: 8, spread: 2 },
  /** Parallax depths for a desk-camera move: the ruled paper, the cards, the caption band. */
  depth: { paper: 0.92, card: 1, caption: 1.04 },
  /** The caption band never scales; its parallax is a few px of travel at most. */
  captionTravelMax: 6,
  /** Ink strokes: the hand-drawn wobble of a highlight's corners, px. */
  wobble: 1.6,
  /** Motion blur on flights only (never round anything with a video or sound in it). */
  blur: { shutterAngle: 180, samples: 8 },
  /** A dimmed figure beside the one that replaced it (beat 5's 46 when the 0 lands). */
  dimmed: 0.35,
} as const;
