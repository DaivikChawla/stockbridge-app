// The beat transition: a short dip through the paper. The outgoing beat fades out over the first
// half, the incoming beat fades in over the second, so two layouts of text never overlap.
import type { TransitionPresentation, TransitionPresentationComponentProps } from "@remotion/transitions";
import React from "react";
import { AbsoluteFill, interpolate } from "remotion";
import { BROWSER_BORDER, colour, grid, signature, type Rect } from "../design";

type Props = Record<string, never>;

const Dip: React.FC<TransitionPresentationComponentProps<Props>> = ({ children, presentationDirection, presentationProgress }) => {
  const opacity =
    presentationDirection === "entering"
      ? interpolate(presentationProgress, [0.5, 1], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" })
      : interpolate(presentationProgress, [0, 0.5], [1, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
  return <AbsoluteFill style={{ opacity }}>{children}</AbsoluteFill>;
};

export const dip = (): TransitionPresentation<Props> => ({ component: Dip, props: {} });

// The match cut from the counter to the agent: the camera pulls back from the phone, and the dashboard grows out
// of the phone's own rectangle (a clip that opens from the phone's rect to the browser's), so the two shots read
// as one. The content is never scaled while it grows: only the window onto it opens.
type MatchProps = { from: Rect; to: Rect; fromRadius: number; toRadius: number };

const MatchCut: React.FC<TransitionPresentationComponentProps<MatchProps>> = ({ children, presentationDirection, presentationProgress, passedProps }) => {
  const p = presentationProgress;
  if (presentationDirection === "exiting") {
    // Pull back: the phone settles away from the camera, then gives way to the dashboard growing over it.
    const k = 1 - 0.06 * signature.flightEase(p);
    const o = interpolate(p, [0.1, 0.45], [1, 0], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
    const { from } = passedProps;
    return (
      <AbsoluteFill style={{ opacity: o, scale: String(k), transformOrigin: `${from.x + from.w / 2}px ${from.y + from.h / 2}px` }}>
        {children}
      </AbsoluteFill>
    );
  }
  const e = signature.flightEase(interpolate(p, [0.08, 1], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" }));
  const { from, to, fromRadius, toRadius } = passedProps;
  const x = from.x + (to.x - from.x) * e;
  const y = from.y + (to.y - from.y) * e;
  const w = from.w + (to.w - from.w) * e;
  const h = from.h + (to.h - from.h) * e;
  const r = fromRadius + (toRadius - fromRadius) * e;
  const o = interpolate(p, [0.35, 0.7], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
  const clip = p >= 1 ? undefined : `inset(${y.toFixed(1)}px ${(grid.width - x - w).toFixed(1)}px ${(grid.height - y - h).toFixed(1)}px ${x.toFixed(1)}px round ${r.toFixed(1)}px)`;
  return (
    <>
      <AbsoluteFill style={{ clipPath: clip, opacity: o }}>{children}</AbsoluteFill>
      {/* The frame itself grows: an ink edge on the opening window, from the phone's bezel to the browser's border. */}
      {p < 1 ? (
        <div
          style={{
            position: "absolute",
            left: x,
            top: y,
            width: w,
            height: h,
            boxSizing: "border-box",
            border: `${(BROWSER_BORDER + 1.5 * (1 - e)).toFixed(2)}px solid ${colour.ink}`,
            borderRadius: r,
            opacity: interpolate(p, [0, 0.1, 0.9, 1], [0, 1, 1, 0]),
          }}
        />
      ) : null}
    </>
  );
};

export const matchCut = (props: MatchProps): TransitionPresentation<MatchProps> => ({ component: MatchCut, props });
