// Design v2 tokens for the video, read from the single source design/tokens.json (ADR-021).
// Scene code uses these names only: no raw colours elsewhere.
import tokens from "../../design/tokens.json";

const light = tokens.color.extended.light;
const dark = tokens.color.extended.dark;

export const paper = {
  paper: light.paper,
  card: light.card,
  ink: light.ink,
  inkSoft: light.inkSoft,
  rule: light.rule,
  munim: light.munim,
  stamp: light.stamp,
  haldi: light.haldi,
  carbon: light.carbon,
  kraft: light.kraft,
  kraftScore: light.kraftScore,
  warning: light.warning,
  outline: tokens.color.light.outline,
  stampContainer: light.successContainer,
  carbonContainer: light.infoContainer,
  munimContainer: tokens.color.light.errorContainer,
} as const;

export const carbonSheet = {
  paper: dark.paper,
  card: dark.card,
  ink: dark.ink,
  inkSoft: dark.inkSoft,
  rule: dark.rule,
  munim: dark.munim,
  stamp: dark.stamp,
  carbon: dark.carbon,
  warning: dark.warning,
} as const;

export const font = {
  body: `"Anek", ${tokens.type.family.fallback}`,
  hand: `"Kalam", ${tokens.type.family.fallback}`,
  weight: tokens.type.weight,
} as const;

export const radius = tokens.shape.corner;
export const space = tokens.spacing;

// Web springs as Remotion spring configs: damping = 2 x dampingRatio x sqrt(stiffness), mass 1.
const toSpring = (s: { dampingRatio: number; stiffness: number }) => ({
  mass: 1,
  stiffness: s.stiffness,
  damping: 2 * s.dampingRatio * Math.sqrt(s.stiffness),
});
export const springs = {
  spatialDefault: toSpring(tokens.motion.expressive.spatialDefault),
  spatialFast: toSpring(tokens.motion.expressive.spatialFast),
  spatialSlow: toSpring(tokens.motion.standard.spatialSlow),
  effects: toSpring(tokens.motion.standard.effectsDefault),
} as const;

// Video layout (px at 1920 x 1080). Key text stays inside the safe area.
export const layout = {
  width: 1920,
  height: 1080,
  marginRule: 120, // the red ledger margin, as in the deck
  left: 168,
  right: 120,
  top: 100,
  ledgerStep: 60,
  stageBottom: 860, // frames stay above this line; captions live below it
} as const;

// Video type scale (px). Minimums follow the Remotion layout guide for 1080p.
export const size = {
  caption: 50,
  body: 44,
  callout: 46,
  title: 84,
  number: 150,
  hand: 56,
  tag: 30,
  source: 28,
} as const;
