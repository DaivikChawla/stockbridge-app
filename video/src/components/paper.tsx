// The paper-world objects of design v2, sized for a 1080p video: the ledger page, label tags,
// callout chits, the agent's red hand, the rubber stamp, counting numbers and the red-pen circle.
import React from "react";
import { interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";
import { carbonSheet, font, layout, paper, radius, size, space, springs } from "../tokens";

type Sheet = "paper" | "carbon";

/** The ledger page: paper ground, blue rules every 60 px, one red margin rule. */
export const LedgerPage: React.FC<{ sheet?: Sheet; children?: React.ReactNode }> = ({ sheet = "paper", children }) => {
  const c = sheet === "paper" ? paper : carbonSheet;
  const lines = Math.ceil(layout.height / layout.ledgerStep);
  return (
    <div style={{ position: "absolute", inset: 0, background: c.paper, color: c.ink, fontFamily: font.body, fontVariantNumeric: "tabular-nums" }}>
      <svg width={layout.width} height={layout.height} style={{ position: "absolute", inset: 0 }} aria-hidden>
        {Array.from({ length: lines }, (_, i) => (
          <line key={i} x1={0} x2={layout.width} y1={(i + 1) * layout.ledgerStep - 0.5} y2={(i + 1) * layout.ledgerStep - 0.5} stroke={c.rule} strokeOpacity={sheet === "paper" ? 0.45 : 0.8} strokeWidth={1} />
        ))}
        <line x1={layout.marginRule} x2={layout.marginRule} y1={0} y2={layout.height} stroke={c.munim} strokeOpacity={0.7} strokeWidth={2} />
      </svg>
      {children}
    </div>
  );
};

export type TagKind = "Synthetic" | "Our estimate" | "Staged" | "Simulated";
const tagColour: Record<TagKind, string> = {
  Synthetic: paper.carbon,
  "Our estimate": paper.warning,
  Staged: paper.ink,
  Simulated: paper.carbon,
};

/** The number labels of the deck: a word in a thin outline, never a pill. */
export const Tag: React.FC<{ kind: TagKind; text?: string; style?: React.CSSProperties }> = ({ kind, text, style }) => (
  <span
    style={{
      display: "inline-block",
      fontFamily: font.body,
      fontSize: size.tag,
      fontWeight: font.weight.semibold,
      lineHeight: 1.2,
      padding: `${space.xs}px ${space.m}px`,
      borderRadius: radius.small,
      border: `2px solid ${tagColour[kind]}`,
      color: tagColour[kind],
      background: paper.card,
      whiteSpace: "nowrap",
      verticalAlign: "middle",
      ...style,
    }}
  >
    {text ?? kind}
  </span>
);

/** Spring-in for objects that land on the page (spatial default spring). */
export const useLand = (delayFrames = 0) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  return spring({ frame: frame - delayFrames, fps, config: springs.spatialDefault });
};

type Box = { x: number; y: number; w?: number };

/** A white chit with an ink outline that points at something on screen. */
export const Callout: React.FC<Box & { children: React.ReactNode; tag?: TagKind; big?: boolean }> = ({ x, y, w, children, tag, big }) => {
  const p = useLand();
  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        width: w,
        boxSizing: "border-box",
        padding: `${space.l}px ${space.xl}px`,
        background: paper.card,
        border: `2px solid ${paper.ink}`,
        borderRadius: radius.medium,
        color: paper.ink,
        fontSize: big ? size.title * 0.75 : size.callout,
        fontWeight: font.weight.bold,
        lineHeight: 1.18,
        opacity: interpolate(p, [0, 1], [0, 1]),
        translate: `0px ${interpolate(p, [0, 1], [18, 0])}px`,
      }}
    >
      {children}
      {tag ? (
        <div style={{ marginTop: space.s }}>
          <Tag kind={tag} />
        </div>
      ) : null}
    </div>
  );
};

/** The agent's red hand (Kalam), written on from left to right. */
export const Hand: React.FC<Box & { children: React.ReactNode; fontSize?: number; sheet?: Sheet; backing?: boolean }> = ({ x, y, w, children, fontSize = size.hand, sheet = "paper", backing }) => {
  const frame = useCurrentFrame();
  const reveal = interpolate(frame, [0, 22], [100, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        width: w,
        fontFamily: font.hand,
        fontWeight: font.weight.bold,
        fontSize,
        lineHeight: 1.2,
        color: sheet === "paper" ? paper.munim : carbonSheet.munim,
        clipPath: `inset(0 ${reveal}% 0 0)`,
        ...(backing ? { background: paper.paper, border: `1.5px solid ${paper.rule}`, borderRadius: radius.medium, padding: `${space.xs}px ${space.l}px` } : {}),
      }}
    >
      {children}
    </div>
  );
};

/** The rubber stamp (PaperMotion stamp): lands big, settles with the fast spatial spring. Title case. */
export const Stamp: React.FC<{ x: number; y: number; text: string; tone?: "stamp" | "munim" }> = ({ x, y, text, tone = "stamp" }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = spring({ frame, fps, config: springs.spatialFast });
  const colour = tone === "stamp" ? paper.stamp : paper.munim;
  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        padding: `${space.s}px ${space.xl}px`,
        border: `6px solid ${colour}`,
        borderRadius: radius.medium,
        color: colour,
        fontSize: size.title,
        fontWeight: font.weight.extrabold,
        fontStretch: "125%",
        lineHeight: 1,
        rotate: "-14deg",
        // FINAL_DIRECTION.md: the landing is scale 1.8 to 0.94 to 1, rotated -14 degrees.
        scale: interpolate(frame, [0, 6, 12], [1.8, 0.94, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" }),
        opacity: interpolate(p, [0, 0.3], [0, 0.92], { extrapolateRight: "clamp" }),
      }}
    >
      {text}
    </div>
  );
};

const inr = new Intl.NumberFormat("en-IN");

/** A number that counts from `from` to `to` over `seconds`. */
export const CountUp: React.FC<{ from?: number; to: number; seconds?: number; decimals?: number; prefix?: string; suffix?: string; delay?: number }> = ({
  from = 0,
  to,
  seconds = 1.2,
  decimals = 0,
  prefix = "",
  suffix = "",
  delay = 0,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const v = interpolate(frame - delay * fps, [0, seconds * fps], [from, to], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: (t) => 1 - Math.pow(1 - t, 3),
  });
  const shown = decimals ? v.toFixed(decimals) : inr.format(Math.round(v));
  return (
    <span>
      {prefix}
      {shown}
      {suffix}
    </span>
  );
};

/** A red-pen ring drawn around a box. */
export const PenCircle: React.FC<{ x: number; y: number; w: number; h: number; progress?: number }> = ({ x, y, w, h, progress }) => {
  const frame = useCurrentFrame();
  const length = Math.PI * (w + h);
  const p = progress ?? interpolate(frame, [0, 18], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
  const drawn = length * (1 - p);
  return (
    <svg width={w + 24} height={h + 24} style={{ position: "absolute", left: x - 12, top: y - 12, overflow: "visible" }} aria-hidden>
      <ellipse
        cx={(w + 24) / 2}
        cy={(h + 24) / 2}
        rx={w / 2 + 6}
        ry={h / 2 + 4}
        fill="none"
        stroke={paper.munim}
        strokeWidth={5}
        strokeDasharray={length}
        strokeDashoffset={drawn}
        strokeLinecap="round"
        transform={`rotate(-2 ${(w + 24) / 2} ${(h + 24) / 2})`}
      />
    </svg>
  );
};

/** Small source line under a number, as on the deck's slides. */
export const Source: React.FC<{ children: React.ReactNode; sheet?: Sheet; style?: React.CSSProperties }> = ({ children, sheet = "paper", style }) => (
  <div style={{ fontSize: size.source, lineHeight: 1.3, color: sheet === "paper" ? paper.inkSoft : carbonSheet.inkSoft, ...style }}>{children}</div>
);
