// The carbon sheet: the dark title card that opens and closes the film. It opens as a sheet of paper lifting
// off the desk (it hinges at its top edge, tips toward the camera and rises out of frame, its shadow on the
// paper below), and at the end it is laid back down over the desk. The logo draws on as a pen writes it.
import { CameraMotionBlur } from "@remotion/motion-blur";
import React from "react";
import { AbsoluteFill, Easing, interpolate, Sequence, useCurrentFrame } from "remotion";
import { colour, grid, motion, signature, tracking, type } from "../design";
import { font, withAlpha } from "../tokens";
import { Logo } from "./logo";
import { Hand, LedgerPage } from "./paper";
import { useFramesSince } from "./time";

/** Lifts accelerate away: a slow start, then gone (a sheet being picked up). */
const LIFT = Easing.bezier(0.5, 0, 0.75, 0.4);

/** The lift or the lay: 0 = flat on the desk, 1 = gone out of the top of the frame. */
const SheetPose: React.FC<{ off: number; children: React.ReactNode }> = ({ off, children }) => {
  if (off <= 0) return <AbsoluteFill>{children}</AbsoluteFill>;
  const rx = 38 * off; // tips toward the camera as it rises
  const ty = -grid.height * 1.18 * off;
  const shadow = interpolate(off, [0, 0.25, 1], [0, 1, 0.4]);
  return (
    <AbsoluteFill
      style={{
        transformOrigin: "50% 0%",
        transform: `perspective(${signature.tilt.perspective}px) translateY(${ty.toFixed(1)}px) rotateX(${rx.toFixed(2)}deg)`,
        boxShadow: `0 ${Math.round(30 + 50 * shadow)}px ${Math.round(60 + 60 * shadow)}px ${withAlpha(colour.ink, 0.38 * shadow)}`,
      }}
    >
      {children}
    </AbsoluteFill>
  );
};

/** The opening title card: logo draws on (0.1 to 0.9 s), the promise writes in (0.6 to 1.4 s), then it lifts off (1.3 to 1.9 s). */
export const OpeningSheet: React.FC<{ liftAt: number }> = ({ liftAt }) => {
  const frame = useCurrentFrame();
  const since = useFramesSince(liftAt);
  const draw = interpolate(frame, [3, 27], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const lineIn = interpolate(frame, [26, 36], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const off = interpolate(since, [0, 18], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: LIFT });
  const card = (
    <SheetPose off={off}>
      <LedgerPage sheet="carbon">
        <Logo width={900} color={colour.dark.ink} draw={draw} style={{ position: "absolute", left: grid.x(0), top: 300 }} />
        <Sequence from={17} layout="none">
          <Hand x={grid.x(0)} y={560} w={grid.span(12)} fontSize={type.hand + 24} sheet="carbon">
            Less stock expires. People still decide.
          </Hand>
        </Sequence>
        <div style={{ position: "absolute", left: grid.x(0), top: 760, fontSize: type.label + 4, color: colour.dark.inkSoft, opacity: lineIn }}>
          Tech4Bharat GAVS Hackathon 2026 · Problem statement 5.1 · Agentic AI
        </div>
      </LedgerPage>
    </SheetPose>
  );
  // Motion blur only while it flies (the card holds no video or sound).
  return off > 0 && off < 1 ? (
    <CameraMotionBlur shutterAngle={signature.blur.shutterAngle} samples={signature.blur.samples}>
      {card}
    </CameraMotionBlur>
  ) : (
    card
  );
};

/** The closing card: laid back down over the desk (12 frames), the logo settles, the URL writes on. Holds to the end. */
export const ClosingSheet: React.FC = () => {
  const frame = useCurrentFrame();
  const off = 1 - interpolate(frame, [0, 14], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: signature.flightEase });
  const draw = interpolate(frame, [10, 34], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const url = interpolate(frame, [40, 62], [100, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const quiet = interpolate(frame, [30, 42], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase });
  const card = (
    <SheetPose off={off}>
      <LedgerPage sheet="carbon">
        <Logo width={900} color={colour.dark.ink} draw={draw} style={{ position: "absolute", left: grid.x(0), top: 200 }} />
        <Sequence from={22} layout="none">
          <Hand x={grid.x(0)} y={440} w={grid.span(12)} fontSize={type.hand + 24} sheet="carbon">
            Less stock expires. People still decide.
          </Hand>
        </Sequence>
        <div style={{ position: "absolute", left: grid.x(0), top: 600, fontSize: type.label + 4, color: colour.dark.inkSoft, opacity: quiet }}>Try the live dashboard</div>
        <div
          style={{
            position: "absolute",
            left: grid.x(0),
            top: 636,
            fontSize: type.title + 12,
            fontWeight: font.weight.extrabold,
            fontStretch: "112%",
            letterSpacing: tracking.title,
            color: colour.dark.ink,
            clipPath: url > 0 ? `inset(-10% ${url}% -10% 0)` : undefined,
          }}
        >
          stockbridge-three.vercel.app
        </div>
        <div style={{ position: "absolute", left: grid.x(0), top: 790, fontSize: type.label + 4, color: colour.dark.inkSoft, opacity: quiet }}>
          Team Terra · Thapar Institute, Patiala · Tech4Bharat GAVS Hackathon 2026, problem statement 5.1
        </div>
      </LedgerPage>
    </SheetPose>
  );
  return off > 0 && off < 1 ? (
    <CameraMotionBlur shutterAngle={signature.blur.shutterAngle} samples={signature.blur.samples}>
      {card}
    </CameraMotionBlur>
  ) : (
    card
  );
};
