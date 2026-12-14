// Absolute-time helpers and the shared enter and exit motion. Every cue in timeline.ts is in
// seconds from 0:00, so scenes place things with <At from={..} to={..}> without counting frames
// inside nested sequences. Each <At> lands with the one spring and leaves with the one eased
// exit (design.ts), so nothing pops in or out on a single frame.
import React, { createContext, useContext } from "react";
import { interpolate, Sequence, spring, useCurrentFrame, useVideoConfig } from "remotion";
import { motion, signature } from "../design";

const StartFrame = createContext(0);

/** Puts a subtree's frame 0 at an absolute frame of the video (for beats inside a TransitionSeries). */
export const AbsoluteStart: React.FC<{ frame: number; children: React.ReactNode }> = ({ frame, children }) => (
  <StartFrame.Provider value={frame}>{children}</StartFrame.Provider>
);

/** Seconds from the start of the video at the current frame. */
export const useSeconds = (): number => {
  const frame = useCurrentFrame();
  const start = useContext(StartFrame);
  const { fps } = useVideoConfig();
  return (frame + start) / fps;
};

/** Frames since an absolute second (negative before it). */
export const useFramesSince = (seconds: number): number => {
  const frame = useCurrentFrame();
  const start = useContext(StartFrame);
  const { fps } = useVideoConfig();
  return frame + start - Math.round(seconds * fps);
};

/** The shared entrance: 0 to 1 on the critically damped spring, `delay` frames late. */
export const useEnter = (delay = 0): number => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  return spring({ frame: frame - delay, fps, ...motion.enter });
};

export type Enter = "rise" | "lift" | "fade" | "none";
export type Exit = "ease" | "hold" | "none";

type AtProps = {
  from: number;
  to: number;
  name?: string;
  /** rise: cards and text (fade + 16 px up). lift: phone and browser frames (fade, 28 px, scale .97 to 1). fade: opacity only. */
  enter?: Enter;
  /** ease: fade out after `to` with the eased exit. hold: stay fully visible until the tail ends (the next layer covers it). */
  exit?: Exit;
  /** Stagger the entrance by this many frames. */
  delay?: number;
  /** Frames the exit runs after `to`. */
  tail?: number;
  style?: React.CSSProperties;
  children: React.ReactNode;
};

export const At: React.FC<AtProps> = ({ from, to, name, enter = "rise", exit = "ease", delay = 0, tail, style, children }) => {
  const { fps } = useVideoConfig();
  const parent = useContext(StartFrame);
  const startFrame = Math.round(from * fps);
  const length = Math.max(1, Math.round(to * fps) - startFrame);
  const exitFrames = exit === "none" ? 0 : (tail ?? (exit === "hold" ? motion.dissolveFrames : motion.exitFrames));
  return (
    <Sequence from={startFrame - parent} durationInFrames={length + exitFrames} name={name} premountFor={fps}>
      <StartFrame.Provider value={startFrame}>
        <MotionBox length={length} exitFrames={exitFrames} enter={enter} exit={exit} delay={delay} style={style}>
          {children}
        </MotionBox>
      </StartFrame.Provider>
    </Sequence>
  );
};

const MotionBox: React.FC<{ length: number; exitFrames: number; enter: Enter; exit: Exit; delay: number; style?: React.CSSProperties; children: React.ReactNode }> = ({
  length,
  exitFrames,
  enter,
  exit,
  delay,
  style,
  children,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const e =
    enter === "none"
      ? 1
      : enter === "fade"
        ? interpolate(frame - delay, [0, motion.dissolveFrames], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.fadeEase })
        : spring({ frame: frame - delay, fps, ...motion.enter });
  const x =
    exit === "ease" && exitFrames > 0
      ? interpolate(frame, [length, length + exitFrames], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.exitEase })
      : 0;
  const travel = enter === "lift" ? motion.frameRise : enter === "rise" ? motion.rise : 0;
  // Opacity arrives a little ahead of position, so a card is readable before it settles.
  const opacityIn = enter === "rise" || enter === "lift" ? interpolate(e, [0, 0.6], [0, 1], { extrapolateRight: "clamp" }) : e;
  // Devices and the browser are laid onto the desk: a gentle perspective tilt that settles flat with the spring.
  // At rest there is no transform at all, so the picture is as sharp as the recording.
  const tilt = enter === "lift" && 1 - e > 0.002 ? 1 - e : 0;
  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        opacity: opacityIn * (1 - x),
        translate: `0px ${(1 - e) * travel - x * (travel * 0.35)}px`,
        scale: enter === "lift" && e < 0.999 ? String(motion.frameScaleFrom + (1 - motion.frameScaleFrom) * e) : undefined,
        transform: tilt ? `perspective(${signature.tilt.perspective}px) rotateX(${(signature.tilt.rotateX * tilt).toFixed(3)}deg) rotateY(${(signature.tilt.rotateY * tilt).toFixed(3)}deg)` : undefined,
        ...style,
      }}
    >
      {children}
    </div>
  );
};
