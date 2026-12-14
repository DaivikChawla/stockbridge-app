// 0:00 to 0:20. Beat 1: a 2-second title card on the carbon sheet, the problem in big type (two
// shelves a kilometre apart), then the loop the product runs, one node per phrase of the narration.
import React from "react";
import { Img, interpolate, interpolateColors, staticFile, useVideoConfig } from "remotion";
import { CountUp, Hand, LedgerPage, Source } from "../components/paper";
import { At, useFramesSince } from "../components/time";
import { colour, grid, leading, motion, tracking, type } from "../design";
import { numbers as n } from "../numbers";
import { font, radius, space } from "../tokens";

// ---------------------------------------------------------------- the two shelves
/** The title card holds to here, then dissolves away over the two shelves. */
const TITLE_END = 1.5;
const SHELF_W = grid.span(5);
const SHELF_Y = 150;
const SHELF_H = 500;

/** Accent while the narration is on it, ink after: an eased colour change, never a jump. */
const useAccentWindow = (from: number, to: number) => {
  const since = useFramesSince(from);
  const { fps } = useVideoConfig();
  const len = Math.round((to - from) * fps);
  return interpolate(since, [0, 8, len, len + 10], [0, 1, 1, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
};

const Shelf: React.FC<{ x: number; place: string; status: string; on: [number, number] }> = ({ x, place, status, on }) => {
  const a = useAccentWindow(on[0], on[1]);
  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: SHELF_Y,
        width: SHELF_W,
        height: SHELF_H,
        boxSizing: "border-box",
        padding: `${space.xxl}px ${space.xxxl}px`,
        background: colour.card,
        border: `1.5px solid ${colour.ink}`,
        borderRadius: radius.large,
        display: "flex",
        flexDirection: "column",
        justifyContent: "space-between",
      }}
    >
      <div style={{ fontSize: type.label + 4, color: colour.quiet, fontWeight: font.weight.medium }}>{place}</div>
      <div style={{ display: "flex", alignItems: "center", gap: space.xl }}>
        <Img src={staticFile("stills/pack-horlicks.png")} style={{ width: 190, height: 190, objectFit: "contain" }} />
        <div style={{ fontSize: type.calloutTitle + 6, fontWeight: font.weight.semibold, color: colour.ink }}>Horlicks 500 g</div>
      </div>
      <div
        style={{
          fontSize: type.title + 22,
          fontWeight: font.weight.extrabold,
          fontStretch: "112%",
          letterSpacing: tracking.title,
          lineHeight: leading.tight,
          color: interpolateColors(a, [0, 1], [colour.ink, colour.accent]),
        }}
      >
        {status}
      </div>
    </div>
  );
};

const Distance: React.FC = () => {
  const since = useFramesSince(TITLE_END + 0.3);
  const p = interpolate(since, [0, 18], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const x0 = grid.x(5) + space.m;
  const w = grid.span(2) - 2 * space.m;
  const y = SHELF_Y + SHELF_H / 2;
  return (
    <>
      <svg style={{ position: "absolute", left: x0, top: y - 10, width: w, height: 20, overflow: "visible" }} aria-hidden>
        <line x1={0} x2={w * p} y1={10} y2={10} stroke={colour.ink} strokeWidth={3} strokeDasharray="10 10" />
        <line x1={0} x2={0} y1={0} y2={20} stroke={colour.ink} strokeWidth={3} />
        {p > 0.98 ? <line x1={w} x2={w} y1={0} y2={20} stroke={colour.ink} strokeWidth={3} /> : null}
      </svg>
      <div style={{ position: "absolute", left: x0, width: w, top: y - 72, textAlign: "center", fontSize: type.calloutTitle + 6, fontWeight: font.weight.bold, color: colour.ink, opacity: p }}>1 km</div>
    </>
  );
};

const KeralaStat: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: 712, width: grid.span(12), display: "flex", alignItems: "baseline", gap: space.xxl }}>
    <div style={{ fontSize: type.displaySmall, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.display, lineHeight: 1, whiteSpace: "nowrap" }}>
      ~₹<CountUp to={n.keralaCrore} at={4.6} /> crore
    </div>
    <div>
      <div style={{ fontSize: type.body + 4, lineHeight: leading.body }}>of expired and damaged stock lying uncollected at distributors in Kerala, April 2026</div>
      <Source style={{ marginTop: space.xs }}>Source: AICPDF, via Madhyamam and South First</Source>
    </div>
  </div>
);

// ---------------------------------------------------------------- the loop
// Each node lands on its words in the voice rows (timeline.ts): "A counter phone hears each sale" at 9.2,
// "An AI agent" at 13.0, "sends expiring stock where it sells" from 14.6, "on the van" by 17.4. The van is lit
// before the voice reaches it and stays lit while the loop runs back to the counter, which lights again.
const NODES = [
  { at: 9.2, title: "The counter phone hears the sale", sub: "spoken order + UPI = bill" },
  { at: 11.2, title: "Stock updates itself", sub: "every shelf, live" },
  { at: 13.0, title: "Agent finds stock that will expire", sub: "before it sells" },
  { at: 14.8, title: "Moves it to a shop that sells it", sub: "both owners say yes" },
  { at: 16.6, title: "The van that already visits", sub: "carries it: no extra trips" },
] as const;
const LOOP_AT = 18.2;
/** The loop's arrow reaches the counter node (LoopBack draws over 28 frames). */
const LOOP_HOME = LOOP_AT + 1.0;
const GAP = 2 * grid.gutter;
const NODE_W = (grid.right - grid.marginX - 4 * GAP) / 5;
const NODE_Y = 400;
const NODE_H = 300;
const nodeX = (i: number) => grid.marginX + i * (NODE_W + GAP);

const Node: React.FC<{ i: number }> = ({ i }) => {
  const node = NODES[i];
  const next = NODES[i + 1];
  const own = useAccentWindow(node.at, next ? next.at : 20.5);
  const home = useAccentWindow(LOOP_HOME, 20.5);
  const a = i === 0 ? Math.max(own, home) : own;
  return (
    <div
      style={{
        position: "absolute",
        left: nodeX(i),
        top: NODE_Y,
        width: NODE_W,
        height: NODE_H,
        boxSizing: "border-box",
        padding: `${space.xxl}px ${space.xl}px`,
        background: colour.card,
        border: `${1.5 + 1.5 * a}px solid ${interpolateColors(a, [0, 1], [colour.ink, colour.accent])}`,
        borderRadius: radius.large,
        display: "flex",
        flexDirection: "column",
        justifyContent: "space-between",
      }}
    >
      <div style={{ fontSize: type.calloutTitle + 6, fontWeight: font.weight.bold, lineHeight: 1.12, letterSpacing: tracking.title }}>{node.title}</div>
      <div style={{ fontSize: type.calloutBody - 1, lineHeight: 1.3, color: colour.quiet }}>{node.sub}</div>
    </div>
  );
};

/** An ink arrow drawn from one node to the next as the next one lands. */
const Arrow: React.FC<{ i: number }> = ({ i }) => {
  const since = useFramesSince(NODES[i + 1].at);
  const p = interpolate(since, [-4, 10], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const x0 = nodeX(i) + NODE_W + 8;
  const w = GAP - 16;
  const y = NODE_Y + NODE_H / 2;
  return (
    <svg style={{ position: "absolute", left: x0, top: y - 12, width: w, height: 24, overflow: "visible" }} aria-hidden>
      <line x1={0} x2={w * p} y1={12} y2={12} stroke={colour.ink} strokeWidth={3} />
      {p > 0.9 ? <path d={`M ${w - 9} 4 L ${w} 12 L ${w - 9} 20`} fill="none" stroke={colour.ink} strokeWidth={3} strokeLinejoin="round" strokeLinecap="round" /> : null}
    </svg>
  );
};

/** The loop closes: from the van back to the counter, under the row. */
const LoopBack: React.FC = () => {
  const since = useFramesSince(LOOP_AT);
  const p = interpolate(since, [0, 28], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.cameraEase });
  const x5 = nodeX(4) + NODE_W / 2;
  const x1 = nodeX(0) + NODE_W / 2;
  const top = NODE_Y + NODE_H + 8;
  const drop = 80;
  const r = 20;
  const d = `M ${x5} ${top} L ${x5} ${top + drop - r} Q ${x5} ${top + drop} ${x5 - r} ${top + drop} L ${x1 + r} ${top + drop} Q ${x1} ${top + drop} ${x1} ${top + drop - r} L ${x1} ${top + 4}`;
  return (
    <svg style={{ position: "absolute", left: 0, top: 0, width: grid.width, height: grid.height, overflow: "visible" }} aria-hidden>
      <path d={d} fill="none" stroke={colour.ink} strokeWidth={3} pathLength={1} strokeDasharray={1} strokeDashoffset={1 - p} strokeLinecap="round" />
      {p > 0.97 ? <path d={`M ${x1 - 9} ${top + 13} L ${x1} ${top + 4} L ${x1 + 9} ${top + 13}`} fill="none" stroke={colour.ink} strokeWidth={3} strokeLinecap="round" strokeLinejoin="round" /> : null}
    </svg>
  );
};

// ---------------------------------------------------------------- the title card

const TitleCard: React.FC = () => (
  <LedgerPage sheet="carbon">
    <Img src={staticFile("brand/wordmark-reversed.svg")} style={{ position: "absolute", left: grid.x(0), top: 300, width: 900 }} />
    <Hand x={grid.x(0)} y={560} w={grid.span(12)} fontSize={type.hand + 24} sheet="carbon">
      Less stock expires. People still decide.
    </Hand>
    <div style={{ position: "absolute", left: grid.x(0), top: 760, fontSize: type.label + 4, color: colour.dark.inkSoft }}>
      Tech4Bharat GAVS Hackathon 2026 · Problem statement 5.1 · Agentic AI
    </div>
  </LedgerPage>
);

export const Hook: React.FC = () => (
  <>
    {/* The problem, in big type, already set under the title card: the card dissolves to reveal it. */}
    <At from={TITLE_END - 0.3} to={8.3} name="Shelf: expires" enter="none">
      <Shelf x={grid.x(0)} place="One shop" status="Expires on the shelf" on={[1.9, 4.0]} />
    </At>
    <At from={TITLE_END - 0.3} to={8.3} name="Shelf: sold out" enter="none">
      <Shelf x={grid.x(7)} place="A kilometre away" status="Sold out" on={[4.0, 6.4]} />
    </At>
    <At from={TITLE_END - 0.3} to={8.3} name="1 km" enter="none">
      <Distance />
    </At>
    <At from={4.6} to={8.3} name="Kerala, ₹5 crore">
      <KeralaStat />
    </At>

    {/* What Stockbridge does: the loop. */}
    <At from={8.3} to={20.5} name="Wordmark" delay={motion.exitFrames}>
      <Img src={staticFile("brand/wordmark.svg")} style={{ position: "absolute", left: grid.x(0), top: 160, width: 760 }} />
    </At>
    {NODES.map((node, i) => (
      <At key={node.title} from={node.at} to={20.5} name={`Loop: ${node.title}`}>
        <Node i={i} />
      </At>
    ))}
    {NODES.slice(0, -1).map((node, i) => (
      <At key={`arrow-${node.title}`} from={NODES[i + 1].at - 0.2} to={20.5} name="Loop arrow" enter="none">
        <Arrow i={i} />
      </At>
    ))}
    <At from={LOOP_AT} to={20.5} name="Loop closes" enter="none">
      <LoopBack />
    </At>

    {/* The opening frame: the carbon-sheet title card, then it lifts off the page. */}
    <At from={0} to={TITLE_END} name="Title card" enter="none">
      <TitleCard />
    </At>
  </>
);
