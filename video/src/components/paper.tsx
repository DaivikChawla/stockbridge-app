// The paper-world objects of design v2, sized for a 1080p video: the ledger page, labels,
// callout cards, the agent's red hand, the rubber stamp, counting numbers and the highlight.
import React from "react";
import { interpolate, useCurrentFrame, useVideoConfig } from "remotion";
import { colour, grid, highlight, leading, motion, tracking, type } from "../design";
import { font, radius, space } from "../tokens";
import { useFramesSince } from "./time";

type Sheet = "paper" | "carbon";

/** The ledger page: paper ground, blue rules every 60 px, one red margin rule outside the safe area. */
export const LedgerPage: React.FC<{ sheet?: Sheet; children?: React.ReactNode }> = ({ sheet = "paper", children }) => {
  const c = sheet === "paper" ? { ground: colour.ground, rule: colour.rule, accent: colour.accent, ink: colour.ink } : { ground: colour.dark.paper, rule: colour.dark.rule, accent: colour.dark.munim, ink: colour.dark.ink };
  const lines = Math.ceil(grid.height / grid.ledgerStep);
  return (
    <div style={{ position: "absolute", inset: 0, background: c.ground, color: c.ink, fontFamily: font.body, fontVariantNumeric: "tabular-nums" }}>
      <svg width={grid.width} height={grid.height} style={{ position: "absolute", inset: 0 }} aria-hidden>
        {Array.from({ length: lines }, (_, i) => (
          <line key={i} x1={0} x2={grid.width} y1={(i + 1) * grid.ledgerStep - 0.5} y2={(i + 1) * grid.ledgerStep - 0.5} stroke={c.rule} strokeOpacity={sheet === "paper" ? 0.4 : 0.8} strokeWidth={1} />
        ))}
        <line x1={grid.marginRule} x2={grid.marginRule} y1={0} y2={grid.height} stroke={c.accent} strokeOpacity={0.55} strokeWidth={2} />
      </svg>
      {children}
    </div>
  );
};

export type TagKind = "Synthetic" | "Our estimate" | "Staged" | "Simulated" | "Source";
const tagColour: Record<TagKind, string> = {
  Synthetic: colour.synthetic,
  "Our estimate": colour.estimate,
  Staged: colour.ink,
  Simulated: colour.synthetic,
  Source: colour.quiet,
};

/** An honesty label: a word in a thin outline, never a pill. Quiet, but readable on a laptop. */
export const Tag: React.FC<{ kind: TagKind; text?: string; style?: React.CSSProperties }> = ({ kind, text, style }) => (
  <span
    style={{
      display: "inline-block",
      fontFamily: font.body,
      fontSize: type.label,
      fontWeight: font.weight.semibold,
      lineHeight: 1.2,
      padding: `${space.xxs}px ${space.s}px`,
      borderRadius: radius.extraSmall,
      border: `1.5px solid ${tagColour[kind]}`,
      color: tagColour[kind],
      background: colour.card,
      whiteSpace: "nowrap",
      verticalAlign: "middle",
      ...style,
    }}
  >
    {text ?? kind}
  </span>
);

/** Fades its children in once a number has landed (labels follow the number they qualify). */
export const AfterLanding: React.FC<{ at: number; children: React.ReactNode; style?: React.CSSProperties }> = ({ at, children, style }) => {
  const since = useFramesSince(at);
  const o = interpolate(since, [motion.countFrames, motion.countFrames + motion.dissolveFrames], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  return <div style={{ opacity: o, ...style }}>{children}</div>;
};

/** A white card with a thin ink outline beside the footage: a short title, an optional line and label. */
export const Callout: React.FC<{ x: number; y: number; w?: number; maxW?: number; title: React.ReactNode; body?: React.ReactNode; tag?: TagKind; tagText?: string; kicker?: React.ReactNode }> = ({
  x,
  y,
  w,
  maxW,
  title,
  body,
  tag,
  tagText,
  kicker,
}) => (
  <div
    style={{
      position: "absolute",
      left: x,
      top: y,
      width: w,
      maxWidth: maxW,
      boxSizing: "border-box",
      padding: `${space.l}px ${space.xl}px`,
      background: colour.card,
      border: `1.5px solid ${colour.ink}`,
      borderRadius: radius.medium,
      color: colour.ink,
    }}
  >
    {kicker ? <div style={{ fontSize: type.label + 2, lineHeight: 1.3, color: colour.quiet, marginBottom: space.xs }}>{kicker}</div> : null}
    <div style={{ fontSize: type.calloutTitle, fontWeight: font.weight.bold, lineHeight: 1.15, letterSpacing: tracking.title }}>{title}</div>
    {body ? <div style={{ fontSize: type.calloutBody, lineHeight: leading.body, marginTop: space.s, color: colour.ink }}>{body}</div> : null}
    {tag ? (
      <div style={{ marginTop: space.m }}>
        <Tag kind={tag} text={tagText} />
      </div>
    ) : null}
  </div>
);

/** The agent's red hand (Kalam), written on from left to right. */
export const Hand: React.FC<{ x?: number; y?: number; w?: number; children: React.ReactNode; fontSize?: number; sheet?: Sheet; style?: React.CSSProperties }> = ({
  x,
  y,
  w,
  children,
  fontSize = type.hand,
  sheet = "paper",
  style,
}) => {
  const frame = useCurrentFrame();
  const reveal = interpolate(frame, [0, 24], [100, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  return (
    <div
      style={{
        position: x === undefined ? "relative" : "absolute",
        left: x,
        top: y,
        width: w,
        fontFamily: font.hand,
        fontWeight: font.weight.bold,
        fontSize,
        lineHeight: 1.2,
        color: sheet === "paper" ? colour.accent : colour.dark.munim,
        clipPath: `inset(-10% ${reveal}% -10% 0)`,
        ...style,
      }}
    >
      {children}
    </div>
  );
};

/** The rubber stamp: lands from 1.5x with an eased settle (no bounce), rotated -12 degrees. Title case. */
export const Stamp: React.FC<{ x: number; y: number; text: string; tone?: "stamp" | "munim" }> = ({ x, y, text, tone = "stamp" }) => {
  const frame = useCurrentFrame();
  const c = tone === "stamp" ? colour.good : colour.accent;
  const p = interpolate(frame, [0, 10], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.countEase });
  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        padding: `${space.s}px ${space.xl}px`,
        border: `6px solid ${c}`,
        borderRadius: radius.medium,
        color: c,
        fontSize: type.title + 12,
        fontWeight: font.weight.extrabold,
        fontStretch: "125%",
        lineHeight: 1,
        rotate: "-12deg",
        scale: String(1.5 - 0.5 * p),
        opacity: Math.min(1, p * 1.6) * 0.92,
      }}
    >
      {text}
    </div>
  );
};

const inr = new Intl.NumberFormat("en-IN");

/** A number that counts up over 26 frames, eased out, landing exactly on `to`. Tabular figures. */
export const CountUp: React.FC<{ from?: number; to: number; at: number; decimals?: number; prefix?: string; suffix?: string }> = ({ from = 0, to, at, decimals = 0, prefix = "", suffix = "" }) => {
  const since = useFramesSince(at);
  const v = interpolate(since, [0, motion.countFrames], [from, to], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.countEase });
  const landed = since >= motion.countFrames;
  const value = landed ? to : v;
  const shown = decimals ? value.toFixed(decimals) : inr.format(Math.round(value));
  return (
    <span style={{ fontVariantNumeric: "tabular-nums" }}>
      {prefix}
      {shown}
      {suffix}
    </span>
  );
};

/** The one highlight: an accent outline drawn round its children from `at` until `until` (absolute seconds). */
export const Outline: React.FC<{ at: number; until: number; children: React.ReactNode; pad?: number; style?: React.CSSProperties }> = ({ at, until, children, pad = highlight.pad + 4, style }) => {
  const since = useFramesSince(at);
  const { fps } = useVideoConfig();
  const draw = interpolate(since, [0, motion.markDraw], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const endF = Math.round((until - at) * fps);
  const out = interpolate(since, [endF, endF + motion.exitFrames], [1, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.exitEase });
  const show = since >= 0 && out > 0;
  return (
    <span style={{ position: "relative", display: "inline-block", ...style }}>
      {children}
      {show ? (
        <svg style={{ position: "absolute", left: -pad, top: -pad, width: `calc(100% + ${2 * pad}px)`, height: `calc(100% + ${2 * pad}px)`, overflow: "visible", opacity: out }} aria-hidden>
          <rect x={0} y={0} width="100%" height="100%" rx={highlight.radius} fill="none" stroke={colour.accent} strokeWidth={highlight.stroke} pathLength={1} strokeDasharray={1} strokeDashoffset={1 - draw} />
        </svg>
      ) : null}
    </span>
  );
};

/** Small source line under a number, as on the deck's slides. */
export const Source: React.FC<{ children: React.ReactNode; style?: React.CSSProperties }> = ({ children, style }) => (
  <div style={{ fontSize: type.label, lineHeight: 1.35, color: colour.quiet, ...style }}>{children}</div>
);
