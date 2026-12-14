// Drawn ink: the red-pen highlight with a hand-drawn corner, arrows whose heads draw as part of the
// stroke, and plain ink lines. Every stroke draws on with stroke-dashoffset. The wobble is seeded
// (remotion's random), so one highlight keeps one shape for its whole life: nothing "boils".
import React from "react";
import { random } from "remotion";
import { colour, highlight, signature } from "../design";

const j = (seed: string, i: number) => (random(`${seed}-${i}`) - 0.5) * 2 * signature.wobble;

/**
 * A rounded box as one pen stroke: it starts a little in from the top-left corner, goes round clockwise
 * with each corner nudged by up to `wobble` px, and ends just past where it started, a touch lower, as a
 * hand closes a ring. w and h are the box's outer size in px.
 */
export const inkBoxPath = (w: number, h: number, seed: string, r = highlight.radius): string => {
  const rr = Math.max(2, Math.min(r, w / 2 - 1, h / 2 - 1));
  const p = (x: number, y: number, i: number) => `${(x + j(seed, i)).toFixed(2)} ${(y + j(seed, i + 100)).toFixed(2)}`;
  const start = Math.min(w * 0.18, 48);
  const over = Math.min(w * 0.08, 22);
  return [
    `M ${p(start, 0, 1)}`,
    `L ${p(w - rr, 0, 2)}`,
    `Q ${p(w, 0, 3)} ${p(w, rr, 4)}`,
    `L ${p(w, h - rr, 5)}`,
    `Q ${p(w, h, 6)} ${p(w - rr, h, 7)}`,
    `L ${p(rr, h, 8)}`,
    `Q ${p(0, h, 9)} ${p(0, h - rr, 10)}`,
    `L ${p(0, rr, 11)}`,
    `Q ${p(0, 0, 12)} ${p(rr, 0, 13)}`,
    // The closing overlap: a little past the start, 1.5 px low, as a pen lifts.
    `L ${(start + over).toFixed(2)} ${(1.5 + j(seed, 14) * 0.4).toFixed(2)}`,
  ].join(" ");
};

/** The highlight ring as an SVG, sized in px, drawn to `draw` (0 to 1). Sits `pad` px outside its box. */
export const InkBox: React.FC<{ w: number; h: number; seed: string; draw: number; opacity?: number; pad?: number; stroke?: number; color?: string; style?: React.CSSProperties }> = ({
  w,
  h,
  seed,
  draw,
  opacity = 1,
  pad = highlight.pad,
  stroke = highlight.stroke,
  color = colour.accent,
  style,
}) => {
  const W = w + 2 * pad;
  const H = h + 2 * pad;
  if (W <= 0 || H <= 0 || draw <= 0) return null;
  return (
    <svg width={W} height={H} style={{ position: "absolute", overflow: "visible", opacity, ...style }} aria-hidden>
      <path d={inkBoxPath(W, H, seed)} fill="none" stroke={color} strokeWidth={stroke} strokeLinecap="round" strokeLinejoin="round" pathLength={1} strokeDasharray={1} strokeDashoffset={1 - draw} />
    </svg>
  );
};

/** An ink arrow from (x0, y0) to (x1, y1) whose head is drawn as the end of the same stroke. */
export const arrowPath = (x0: number, y0: number, x1: number, y1: number, head = 10): string => {
  const a = Math.atan2(y1 - y0, x1 - x0);
  const hx = (s: number) => x1 - head * Math.cos(a + s * 0.62);
  const hy = (s: number) => y1 - head * Math.sin(a + s * 0.62);
  // The shaft, then back out along one barb and in along the other: one continuous pen path.
  return `M ${x0} ${y0} L ${x1} ${y1} L ${hx(1)} ${hy(1)} M ${x1} ${y1} L ${hx(-1)} ${hy(-1)}`;
};

/** A stroke that draws on: any path, drawn to `draw` (0 to 1). */
export const InkPath: React.FC<{ d: string; draw: number; stroke?: number; color?: string; opacity?: number }> = ({ d, draw, stroke = 3, color = colour.ink, opacity = 1 }) =>
  draw <= 0 ? null : (
    <path d={d} fill="none" stroke={color} strokeWidth={stroke} strokeLinecap="round" strokeLinejoin="round" pathLength={1} strokeDasharray={1} strokeDashoffset={1 - draw} opacity={opacity} />
  );
