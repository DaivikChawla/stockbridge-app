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

/** A token colour at an opacity, for the caption band over footage. */
export const withAlpha = (colour: string, alpha: number): string => {
  const h = colour.replace("#", "");
  const full = h.length === 3 ? h.split("").map((c) => c + c).join("") : h.slice(0, 6);
  const [r, g, b] = [0, 2, 4].map((o) => parseInt(full.slice(o, o + 2), 16));
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
};
