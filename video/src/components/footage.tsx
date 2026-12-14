// Footage: a phone or browser frame that stays put while its content changes, and the clip
// layers inside it. A layer plays public/footage/<clip>.mp4 when it is there, otherwise a
// clearly marked placeholder made from existing stills, so the video renders end to end today.
// Each layer frames the part of the screen that matters (timeline.ts `view`: crop beats a tiny full
// window), then pushes toward the UI element the narration names and draws the accent outline round
// it (`focus`).
import { Video } from "@remotion/media";
import React, { createContext, useContext } from "react";
import { Img, interpolate, staticFile, useVideoConfig } from "remotion";
import { BROWSER_BAR, BROWSER_BORDER, colour, highlight, motion, PHONE_BEZEL, type, type Rect } from "../design";
import { footageSrc } from "../media";
import { counterSoundFull, type Cut, type Focus, type FrameKind, type Mask, type View } from "../timeline";
import { Tag } from "./paper";
import { font, radius, space } from "../tokens";
import { At, useFramesSince, useSeconds } from "./time";

const fill: React.CSSProperties = { position: "absolute", inset: 0, width: "100%", height: "100%" };

/** The picture area's size in px and the recording's aspect (width / height), for the camera. */
type Box = { w: number; h: number; aspect: number };
const PictureBox = createContext<Box>({ w: 1, h: 1, aspect: 1 });

/** The frame alone (bezel or browser chrome). Children fill the picture area. */
const Chrome: React.FC<{ kind: FrameKind; rect: Rect; label?: React.ReactNode; children: React.ReactNode }> = ({ kind, rect, label, children }) => {
  const base: React.CSSProperties = { position: "absolute", left: rect.x, top: rect.y, width: rect.w, height: rect.h, boxSizing: "border-box", overflow: "hidden" };
  if (kind === "phone") {
    const box = { w: rect.w - 2 * PHONE_BEZEL, h: rect.h - 2 * PHONE_BEZEL, aspect: 9 / 19.5 };
    return (
      <div style={{ ...base, background: colour.ink, borderRadius: radius.extraExtraLarge, padding: PHONE_BEZEL }}>
        <div style={{ position: "relative", width: "100%", height: "100%", borderRadius: radius.extraLarge, overflow: "hidden", background: colour.ground }}>
          <PictureBox.Provider value={box}>{children}</PictureBox.Provider>
        </div>
      </div>
    );
  }
  const box = { w: rect.w - 2 * BROWSER_BORDER, h: rect.h - BROWSER_BAR - 2 * BROWSER_BORDER, aspect: 16 / 9 };
  return (
    <div style={{ ...base, background: colour.card, border: `${BROWSER_BORDER}px solid ${colour.ink}`, borderRadius: radius.large }}>
      <div
        style={{
          height: BROWSER_BAR,
          boxSizing: "border-box",
          borderBottom: `1px solid ${colour.rule}`,
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          padding: `0 ${space.l}px`,
          fontFamily: font.body,
          fontSize: type.label,
          color: colour.quiet,
          background: colour.ground,
        }}
      >
        <span>stockbridge-three.vercel.app</span>
        {label}
      </div>
      <div style={{ position: "relative", width: "100%", height: box.h, overflow: "hidden", background: colour.ground }}>
        <PictureBox.Provider value={box}>{children}</PictureBox.Provider>
      </div>
    </div>
  );
};

/** A frame that stays on screen from `from` to `to`; clip layers cross-dissolve inside it. */
export const Shell: React.FC<{ kind: FrameKind; rect: Rect; from: number; to: number; name?: string; label?: React.ReactNode; delay?: number; children: React.ReactNode }> = ({
  kind,
  rect,
  from,
  to,
  name,
  label,
  delay,
  children,
}) => (
  <At from={from} to={to} name={name ?? `${kind} frame`} enter="lift" delay={delay} style={{ transformOrigin: `${rect.x + rect.w / 2}px ${rect.y + rect.h / 2}px` }}>
    <Chrome kind={kind} rect={rect} label={label}>
      {children}
    </Chrome>
  </At>
);

const LOW = 0.15;
const RAMP = 0.25;
// Full while the customer speaks, low under the narration, with a short ramp so the level never jumps.
const counterVolume = (seconds: number) =>
  Math.max(LOW, ...counterSoundFull.map(([a, b]) => interpolate(seconds, [a - RAMP, a, b, b + RAMP], [LOW, 1, 1, LOW], { extrapolateLeft: "clamp", extrapolateRight: "clamp" })));

const RealClip: React.FC<{ cut: Cut; src: string }> = ({ cut, src }) => {
  const { fps } = useVideoConfig();
  const silent = cut.volume === undefined;
  return (
    <Video
      src={src}
      trimBefore={Math.round(cut.trim * fps)}
      playbackRate={cut.rate ?? 1}
      muted={silent}
      volume={silent ? undefined : (f: number) => (cut.volume === "counter" ? counterVolume(cut.from + f / fps) : LOW)}
      objectFit="cover"
      style={{ ...fill }}
    />
  );
};

/** Stills stand in for a missing clip; each change of still is a short dissolve. */
const Placeholder: React.FC<{ cut: Cut }> = ({ cut }) => {
  const seconds = useSeconds();
  const { fps } = useVideoConfig();
  const i = Math.max(0, cut.stills.findIndex((s) => seconds < s.until));
  const current = cut.stills[i] ?? cut.stills[cut.stills.length - 1];
  const prev = i > 0 ? cut.stills[i - 1] : null;
  const since = prev ? (seconds - prev.until) * fps : Infinity;
  const fadeIn = interpolate(since, [0, motion.dissolveFrames], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const img = (src: string, opacity: number) => (
    <Img key={src} src={staticFile(`stills/${src}`)} style={{ ...fill, objectFit: "cover", objectPosition: "50% 0%", opacity }} />
  );
  return (
    <>
      {prev && fadeIn < 1 ? img(prev.src, 1) : null}
      {img(current.src, prev ? fadeIn : 1)}
    </>
  );
};

/** Placeholder mark: says plainly that the real clip is not in yet. Sits outside the camera. */
const PlaceholderMark: React.FC<{ cut: Cut }> = ({ cut }) => (
  <>
    <div style={{ ...fill, border: `3px dashed ${colour.accent}`, boxSizing: "border-box", pointerEvents: "none" }} />
    <div
      style={{
        position: "absolute",
        left: space.m,
        top: space.m,
        padding: `${space.xs}px ${space.m}px`,
        background: colour.accent,
        color: colour.card,
        fontFamily: font.body,
        fontSize: type.label,
        fontWeight: font.weight.semibold,
        borderRadius: radius.small,
        maxWidth: "86%",
      }}
    >
      Placeholder {cut.clip}: {cut.label}
    </div>
  </>
);

/** The camera is a window on the picture: left, top and width in fractions of the recording. Its
 * height follows from the picture area's shape: `heightOf`. */
type Cam = { x: number; y: number; w: number };
const heightOf = (w: number, box: Box) => (w * box.aspect * box.h) / box.w;
const FULL: Cam = { x: 0, y: 0, w: 1 };
const toCam = (v: View | undefined): Cam => (v ? { x: v[0], y: v[1], w: v[2] } : FULL);
const lerp = (a: Cam, b: Cam, p: number): Cam => ({ x: a.x + (b.x - a.x) * p, y: a.y + (b.y - a.y) * p, w: a.w + (b.w - a.w) * p });
const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));

/** Push in on a focus box inside a framing: the box centre stays put on screen, the window never leaves the framing. */
const target = (f: Focus, base: Cam, box: Box): Cam => {
  const v = f.view ? toCam(f.view) : base;
  const s = Math.min(motion.maxScale, f.scale ?? 1.1);
  const [x0, y0, x1, y1] = f.box;
  const cx = (x0 + x1) / 2;
  const cy = (y0 + y1) / 2;
  const w = v.w / s;
  const vh = heightOf(v.w, box);
  const h = heightOf(w, box);
  const ux = clamp((cx - v.x) / v.w, 0, 1);
  const uy = clamp((cy - v.y) / vh, 0, 1);
  // Keep the whole box (and a little air) inside the window, then keep the window inside the framing.
  const ax = 0.03 * w;
  const ay = 0.03 * h;
  const x = clamp(cx - ux * w, x1 + ax - w, x0 - ax);
  const y = clamp(cy - uy * h, y1 + ay - h, y0 - ay);
  return { w, x: clamp(x, v.x, v.x + v.w - w), y: clamp(y, v.y, v.y + vh - h) };
};

/** The camera at a time: eases in at each focus, holds, eases back out (or straight on to the next focus). */
const cameraAt = (focus: Focus[], base: Cam, box: Box, seconds: number, fps: number): Cam => {
  let cam = base;
  const inS = motion.cameraIn / fps;
  const outS = motion.cameraOut / fps;
  focus.forEach((f, i) => {
    if (seconds < f.from) return;
    const start = cam;
    const t = target(f, base, box);
    cam = lerp(start, t, motion.cameraEase(Math.min(1, (seconds - f.from) / inS)));
    const next = focus[i + 1];
    const releases = !next || next.from > f.to + outS * 0.5;
    if (releases && seconds > f.to) cam = lerp(t, base, motion.cameraEase(Math.min(1, (seconds - f.to) / outS)));
  });
  return cam;
};

/** The accent outline round a focus box, drawn in, then faded out when the narration moves on. */
const Mark: React.FC<{ f: Focus }> = ({ f }) => {
  const since = useFramesSince(f.from);
  const { fps } = useVideoConfig();
  const draw = interpolate(since, [motion.markDelay, motion.markDelay + motion.markDraw], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const endF = Math.round((f.to - f.from) * fps);
  const out = interpolate(since, [endF, endF + motion.exitFrames], [1, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.exitEase });
  if (since < motion.markDelay || out <= 0) return null;
  const [x0, y0, x1, y1] = f.box;
  const stroke = highlight.stroke;
  return (
    <svg
      style={{
        position: "absolute",
        left: `calc(${x0 * 100}% - ${highlight.pad}px)`,
        top: `calc(${y0 * 100}% - ${highlight.pad}px)`,
        width: `calc(${(x1 - x0) * 100}% + ${2 * highlight.pad}px)`,
        height: `calc(${(y1 - y0) * 100}% + ${2 * highlight.pad}px)`,
        overflow: "visible",
        opacity: out,
      }}
      aria-hidden
    >
      <rect
        x={0}
        y={0}
        width="100%"
        height="100%"
        rx={highlight.radius}
        fill="none"
        stroke={colour.accent}
        strokeWidth={stroke}
        pathLength={1}
        strokeDasharray={1}
        strokeDashoffset={1 - draw}
      />
    </svg>
  );
};

/** A patch over the recording: hides an internal label, or swaps the app's loud demo note for a quiet tag. */
const Patch: React.FC<{ m: Mask }> = ({ m }) => {
  const [x0, y0, x1, y1] = m.box;
  return (
    <div
      style={{
        position: "absolute",
        left: `${x0 * 100}%`,
        top: `${y0 * 100}%`,
        width: `${(x1 - x0) * 100}%`,
        height: `${(y1 - y0) * 100}%`,
        background: m.fill === "kraft" ? colour.kraft : colour.card,
        display: "flex",
        alignItems: "center",
      }}
    >
      {m.tag ? <Tag kind="Simulated" text={m.tag} /> : null}
    </div>
  );
};

/** A clip in a frame: fades in over the layer below, holds, and is covered by the next one. */
export const ClipLayer: React.FC<{ cut: Cut; enter?: "fade" | "none" }> = ({ cut, enter = "fade" }) => (
  <At from={cut.from} to={cut.to} name={`${cut.clip} ${cut.label}`} enter={enter} exit="hold">
    <ClipBody cut={cut} />
  </At>
);

const ClipBody: React.FC<{ cut: Cut }> = ({ cut }) => {
  const seconds = useSeconds();
  const { fps } = useVideoConfig();
  const src = footageSrc(cut.clip);
  const focus = cut.focus ?? [];
  const box = useContext(PictureBox);
  const cam = cameraAt(focus, toCam(cut.view), box, seconds, fps);
  // The whole recording, sized so the camera window fills the picture area. Sizing (not CSS scale) keeps text sharp.
  const pw = box.w / cam.w;
  const ph = pw / box.aspect;
  return (
    <div style={{ ...fill, overflow: "hidden", background: colour.ground }}>
      <div style={{ position: "absolute", left: -cam.x * pw, top: -cam.y * ph, width: pw, height: ph }}>
        {src ? <RealClip cut={cut} src={src} /> : <Placeholder cut={cut} />}
        {(cut.masks ?? []).map((m) => (
          <Patch key={m.box.join()} m={m} />
        ))}
        {focus.map((f) => (
          <Mark key={f.what} f={f} />
        ))}
      </div>
      {src ? null : <PlaceholderMark cut={cut} />}
    </div>
  );
};

/** Is this slot showing the real clip? Proof callouts ("Real UPI notification") only show over real footage. */
export const hasFootage = (cut: Cut): boolean => footageSrc(cut.clip) !== null;

/** A still that is part of the design (not a footage stand-in), inside a Shell. */
export const StillLayer: React.FC<{ src: string }> = ({ src }) => <Img src={staticFile(`stills/${src}`)} style={{ ...fill, objectFit: "cover", objectPosition: "50% 0%" }} />;
