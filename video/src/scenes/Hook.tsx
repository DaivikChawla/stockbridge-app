// 0:00 to 0:20. Beat 1. The carbon-sheet title card lifts off the desk; the camera is close on one shelf
// (Horlicks expiring), travels the kilometre to the other (sold out, its slot empty) and pulls back to show
// both; "Nobody sees both shelves. Stockbridge does." builds with the voice, and the jar glides along an ink
// arc into the empty slot. Then the loop the product runs, one node per phrase of the narration.
// Hero motions, one at a time: the sheet lift (1.3 s), the camera's kilometre (4.0 s), "Stockbridge does."
// (8.2 s), the jar (8.55 s), the loop closing (18.2 s).
import { CameraMotionBlur } from "@remotion/motion-blur";
import React from "react";
import { AbsoluteFill, Img, interpolate, interpolateColors, staticFile, useVideoConfig } from "remotion";
import { Desk } from "../components/camera";
import { arrowPath, InkPath } from "../components/ink";
import { Words } from "../components/kinetic";
import { CountUp, Source } from "../components/paper";
import { OpeningSheet } from "../components/sheet";
import { At, useFramesSince } from "../components/time";
import { colour, grid, leading, motion, signature, tracking, type } from "../design";
import { numbers as n } from "../numbers";
import { font, radius, space } from "../tokens";

// ---------------------------------------------------------------- timing
/** The title sheet lifts off here (18 frames), revealing the desk. */
const LIFT_AT = 1.3;
/** The desk shot of the two shelves holds to here, then clears for the loop. */
const SHELVES_END = 9.5;
const JAR_AT = 8.55;
const JAR_FRAMES = 24;

// ---------------------------------------------------------------- the two shelves (desk coordinates)
const SHELF_W = grid.span(5);
const SHELF_Y = 150;
const SHELF_H = 500;
const PAD_X = space.xxxl;
const JAR = 190;
const JAR_Y = SHELF_Y + 92;
const LEFT_X = grid.x(0);
const RIGHT_X = grid.x(7);
/** Jar centres: on the expiring shelf, and the empty slot on the sold-out one. */
const JAR_FROM = { x: LEFT_X + PAD_X + JAR / 2, y: JAR_Y + JAR / 2 };
const JAR_TO = { x: RIGHT_X + PAD_X + JAR / 2, y: JAR_Y + JAR / 2 };
/** The arc's control point: the jar rises over the gap and lands, the apex just under the headline. */
const ARC_C = { x: (JAR_FROM.x + JAR_TO.x) / 2, y: 110 };
const arcAt = (t: number) => ({
  x: (1 - t) ** 2 * JAR_FROM.x + 2 * (1 - t) * t * ARC_C.x + t ** 2 * JAR_TO.x,
  y: (1 - t) ** 2 * JAR_FROM.y + 2 * (1 - t) * t * ARC_C.y + t ** 2 * JAR_TO.y,
});
const ARC_D = `M ${JAR_FROM.x} ${JAR_FROM.y} Q ${ARC_C.x} ${ARC_C.y} ${JAR_TO.x} ${JAR_TO.y}`;

/** 0 to 1 along the arc. */
const useJar = () => {
  const since = useFramesSince(JAR_AT);
  return interpolate(since, [0, JAR_FRAMES], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: signature.flightEase });
};

/** Accent while the narration is on it, ink after: an eased colour change, never a jump. */
const useAccentWindow = (from: number, to: number) => {
  const since = useFramesSince(from);
  const { fps } = useVideoConfig();
  const len = Math.round((to - from) * fps);
  return interpolate(since, [0, 8, len, len + 10], [0, 1, 1, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
};

const statusStyle: React.CSSProperties = {
  fontSize: type.title + 22,
  fontWeight: font.weight.extrabold,
  fontStretch: "112%",
  letterSpacing: tracking.title,
  lineHeight: leading.tight,
};

const Shelf: React.FC<{ x: number; place: string; status: string; on: [number, number]; words: [number, number]; empty?: boolean }> = ({ x, place, status, on, words, empty }) => {
  const a = useAccentWindow(on[0], on[1]);
  const jar = useJar();
  return (
    <div style={{ position: "absolute", left: x, top: SHELF_Y, width: SHELF_W, height: SHELF_H, boxSizing: "border-box", background: colour.card, border: `1.5px solid ${colour.ink}`, borderRadius: radius.large }}>
      <div style={{ position: "absolute", left: PAD_X, top: space.xxl, fontSize: type.label + 4, color: colour.quiet, fontWeight: font.weight.medium }}>{place}</div>
      {empty ? (
        // The empty slot: where the jar should be. It fades as the jar lands in it.
        <div
          style={{
            position: "absolute",
            left: PAD_X + 30,
            top: JAR_Y - SHELF_Y + 8,
            width: JAR - 60,
            height: JAR - 16,
            boxSizing: "border-box",
            border: `2px dashed ${colour.quiet}`,
            borderRadius: radius.medium,
            opacity: 0.55 * (1 - interpolate(jar, [0.85, 1], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" })),
          }}
        />
      ) : null}
      <div style={{ position: "absolute", left: PAD_X + JAR + space.xl, top: JAR_Y - SHELF_Y + JAR / 2 - 28, fontSize: type.calloutTitle + 6, fontWeight: font.weight.semibold, color: colour.ink }}>Horlicks 500 g</div>
      <div style={{ position: "absolute", left: PAD_X, right: PAD_X, top: JAR_Y - SHELF_Y + JAR + space.xl, color: interpolateColors(a, [0, 1], [colour.ink, colour.accent]) }}>
        <Words text={status} at={words[0]} until={words[1]} style={statusStyle} />
      </div>
    </div>
  );
};

/** The jar on the expiring shelf until it flies; then the flying jar, along its ink arc, into the empty slot. */
const Jar: React.FC = () => {
  const t = useJar();
  const since = useFramesSince(JAR_AT);
  const arcOut = interpolate(since, [JAR_FRAMES, JAR_FRAMES + signature.exit], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.exitEase });
  const flying = t > 0 && t < 1;
  const p = arcAt(t);
  // A touch larger at the top of the arc, as if lifted toward the camera.
  const lift = 1 + 0.08 * Math.sin(Math.PI * t);
  const img = (
    <AbsoluteFill>
      <Img src={staticFile("stills/pack-horlicks.png")} style={{ position: "absolute", left: p.x - JAR / 2, top: p.y - JAR / 2, width: JAR, height: JAR, objectFit: "contain", scale: flying ? String(lift) : undefined }} />
    </AbsoluteFill>
  );
  return (
    <>
      {/* The ink arc draws a little ahead of the jar, then fades once it has landed. */}
      <svg style={{ position: "absolute", left: 0, top: 0, width: grid.width, height: grid.height, overflow: "visible" }} aria-hidden>
        <InkPath d={ARC_D} draw={Math.min(1, t * 1.15)} stroke={3} color={colour.accent} opacity={1 - arcOut} />
      </svg>
      {flying ? (
        <CameraMotionBlur shutterAngle={signature.blur.shutterAngle} samples={signature.blur.samples}>
          {img}
        </CameraMotionBlur>
      ) : (
        img
      )}
    </>
  );
};

/** The kilometre: a dashed ink line that draws as the camera travels it, ticks at both ends. */
const Distance: React.FC = () => {
  const since = useFramesSince(4.0);
  const p = interpolate(since, [0, 40], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: signature.flightEase });
  const label = interpolate(since, [18, 30], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const x0 = LEFT_X + SHELF_W + space.xl;
  const x1 = RIGHT_X - space.xl;
  const w = x1 - x0;
  const y = SHELF_Y + SHELF_H / 2 + 60;
  return (
    <>
      <svg style={{ position: "absolute", left: x0, top: y - 10, width: w, height: 20, overflow: "visible" }} aria-hidden>
        <line x1={0} x2={w * p} y1={10} y2={10} stroke={colour.ink} strokeWidth={3} strokeDasharray="10 10" />
        <line x1={0} x2={0} y1={0} y2={20} stroke={colour.ink} strokeWidth={3} opacity={p > 0 ? 1 : 0} />
        <line x1={w} x2={w} y1={10 - 10 * Math.max(0, (p - 0.9) * 10)} y2={10 + 10 * Math.max(0, (p - 0.9) * 10)} stroke={colour.ink} strokeWidth={3} />
      </svg>
      <div style={{ position: "absolute", left: x0, width: w, top: y - 66, textAlign: "center", fontSize: type.calloutTitle + 6, fontWeight: font.weight.bold, color: colour.ink, opacity: label }}>1 km</div>
    </>
  );
};

// ---------------------------------------------------------------- what the frame shows over the desk
/** "Nobody sees both shelves. Stockbridge does." builds with the voice; "Stockbridge does." lands as the one
 * moment of contrast: weight 500 to 800, scale .96 to 1, then a red hairline draws under it. */
const Headline: React.FC = () => {
  const since = useFramesSince(8.2);
  const land = interpolate(since, [0, 10], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.countEase });
  const line = interpolate(since, [9, 22], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const base: React.CSSProperties = { fontSize: type.title + 4, letterSpacing: tracking.title, lineHeight: 1.1 };
  return (
    <div style={{ position: "absolute", left: grid.x(0), top: grid.stageTop + 4, width: grid.span(12), display: "flex", alignItems: "baseline", gap: "0.3em", fontSize: base.fontSize, whiteSpace: "nowrap" }}>
      <Words text="Nobody sees both shelves." at={6.5} until={7.6} style={{ ...base, fontWeight: font.weight.medium, color: colour.ink }} />
      {since >= 0 ? (
        <span
          style={{
            position: "relative",
            display: "inline-block",
            ...base,
            fontWeight: Math.round(500 + 300 * land),
            fontStretch: "112%",
            opacity: Math.min(1, land * 2),
            scale: land < 1 ? String(0.96 + 0.04 * land) : undefined,
            transformOrigin: "0% 80%",
            color: colour.ink,
          }}
        >
          Stockbridge does.
          <svg style={{ position: "absolute", left: 0, bottom: -8, width: "100%", height: 4, overflow: "visible" }} aria-hidden>
            {line > 0 ? <line x1="0" x2={`${line * 100}%`} y1={1} y2={1} stroke={colour.accent} strokeWidth={2.5} strokeLinecap="round" /> : null}
          </svg>
        </span>
      ) : null}
    </div>
  );
};

const KeralaStat: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: 716, width: grid.span(12), display: "flex", alignItems: "baseline", gap: space.xxl }}>
    <div style={{ fontSize: type.displaySmall - 10, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.display, lineHeight: 1, whiteSpace: "nowrap" }}>
      ~₹<CountUp to={n.keralaCrore} at={7.3} /> crore
    </div>
    <div>
      <div style={{ fontSize: type.body + 4, lineHeight: leading.body }}>of expired and damaged stock lying uncollected at distributors in Kerala, April 2026</div>
      <Source style={{ marginTop: space.xs }}>Source: AICPDF, via Madhyamam and South First</Source>
    </div>
  </div>
);

// ---------------------------------------------------------------- the loop
// Each node lands on its words in the voice rows (timeline.ts): "A counter phone hears each sale" from 9.2 (the
// node waits for the shelves to clear), "An AI agent" at 13.0, "sends expiring stock where it sells" from 14.6,
// "on the van" by 17.4. The van is lit before the voice reaches it and stays lit while the loop runs back to the
// counter, which lights again.
const NODES = [
  { at: 9.85, title: "The counter phone hears the sale", sub: "spoken order + UPI = bill" },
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

/** An ink arrow drawn from one node to the next as the next one lands: the head is the end of the stroke. */
const Arrow: React.FC<{ i: number }> = ({ i }) => {
  const since = useFramesSince(NODES[i + 1].at);
  const p = interpolate(since, [-4, 12], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const x0 = nodeX(i) + NODE_W + 8;
  const w = GAP - 16;
  const y = NODE_Y + NODE_H / 2;
  return (
    <svg style={{ position: "absolute", left: x0, top: y - 12, width: w, height: 24, overflow: "visible" }} aria-hidden>
      <InkPath d={arrowPath(0, 12, w, 12, 9)} draw={p} />
    </svg>
  );
};

/** The loop closes: from the van back to the counter, under the row, its head drawn as the stroke ends. */
const LoopBack: React.FC = () => {
  const since = useFramesSince(LOOP_AT);
  const p = interpolate(since, [0, 30], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: signature.flightEase });
  const x5 = nodeX(4) + NODE_W / 2;
  const x1 = nodeX(0) + NODE_W / 2;
  const top = NODE_Y + NODE_H + 8;
  const drop = 80;
  const r = 20;
  const d = `M ${x5} ${top} L ${x5} ${top + drop - r} Q ${x5} ${top + drop} ${x5 - r} ${top + drop} L ${x1 + r} ${top + drop} Q ${x1} ${top + drop} ${x1} ${top + drop - r} L ${x1} ${top + 4} L ${x1 - 9} ${top + 13} M ${x1} ${top + 4} L ${x1 + 9} ${top + 13}`;
  return (
    <svg style={{ position: "absolute", left: 0, top: 0, width: grid.width, height: grid.height, overflow: "visible" }} aria-hidden>
      <InkPath d={d} draw={p} />
    </svg>
  );
};

export const Hook: React.FC = () => (
  <>
    {/* The desk, filmed by the camera: the two shelves a kilometre apart, the jar and its arc. */}
    <At from={LIFT_AT - 0.2} to={SHELVES_END} name="Desk: two shelves" enter="none">
      <Desk>
        <Shelf x={LEFT_X} place="One shop" status="Expires on the shelf" on={[1.9, 4.0]} words={[2.9, 3.8]} />
        <Shelf x={RIGHT_X} place="A kilometre away" status="Sold out" on={[4.0, 6.4]} words={[5.5, 5.9]} empty />
        <Distance />
        <Jar />
      </Desk>
    </At>

    {/* Over the desk, still while it is read. */}
    <At from={6.5} to={SHELVES_END} name="Nobody sees both shelves" enter="none">
      <Headline />
    </At>
    <At from={7.3} to={SHELVES_END} name="Kerala, ₹5 crore">
      <KeralaStat />
    </At>

    {/* What Stockbridge does: the loop. */}
    <At from={NODES[0].at} to={20.5} name="Wordmark">
      <Img src={staticFile("brand/wordmark.svg")} style={{ position: "absolute", left: grid.x(0), top: 160, width: 760 }} />
    </At>
    {NODES.map((node, i) => (
      <At key={node.title} from={node.at} to={20.5} name={`Loop: ${node.title}`} delay={i === 0 ? motion.stagger : 0}>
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

    {/* The opening frame: the carbon-sheet title card, then it lifts off the desk. */}
    <At from={0} to={LIFT_AT + 0.7} name="Title sheet" enter="none" exit="none">
      <OpeningSheet liftAt={LIFT_AT} />
    </At>
  </>
);
