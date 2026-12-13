// Absolute-time helpers. Every cue in timeline.ts is in seconds from 0:00, so scenes place
// things with <At from={..} to={..}> without counting frames inside nested sequences.
import React, { createContext, useContext } from "react";
import { Easing, interpolate, Sequence, useCurrentFrame, useVideoConfig } from "remotion";

const StartFrame = createContext(0);

/** Seconds from the start of the video at the current frame. */
export const useSeconds = (): number => {
  const frame = useCurrentFrame();
  const start = useContext(StartFrame);
  const { fps } = useVideoConfig();
  return (frame + start) / fps;
};

/** Local frame and length of the enclosing <At>, for enter and exit animations. */
export const useLocal = (): { frame: number; fps: number } => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  return { frame, fps };
};

type AtProps = {
  from: number;
  to: number;
  name?: string;
  /** Fade in and out over this many frames (0 for a hard cut). */
  fade?: number;
  children: React.ReactNode;
};

export const At: React.FC<AtProps> = ({ from, to, name, fade = 8, children }) => {
  const { fps } = useVideoConfig();
  const parent = useContext(StartFrame);
  const startFrame = Math.round(from * fps);
  const length = Math.max(1, Math.round(to * fps) - startFrame);
  return (
    <Sequence from={startFrame - parent} durationInFrames={length} name={name} premountFor={fps}>
      <StartFrame.Provider value={startFrame}>
        <FadeBox length={length} fade={fade}>
          {children}
        </FadeBox>
      </StartFrame.Provider>
    </Sequence>
  );
};

const FadeBox: React.FC<{ length: number; fade: number; children: React.ReactNode }> = ({ length, fade, children }) => {
  const frame = useCurrentFrame();
  if (fade <= 0 || length <= 2) return <>{children}</>;
  const f = Math.max(1, Math.min(fade, Math.floor((length - 1) / 2)));
  const opacity = interpolate(frame, [0, f, length - f, length], [0, 1, 1, 0], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: Easing.bezier(0.2, 0, 0, 1),
  });
  return <div style={{ position: "absolute", inset: 0, opacity }}>{children}</div>;
};
