// One virtual camera over the paper desk. A shot is a scale and a desk point held at a screen point; the
// camera eases from shot to shot (desk moves 40 to 90 frames, never linear). Three layers read it with
// their own depth, so a move has parallax: the ruled paper at 0.92, the cards at 1, the caption band at
// 1.04 (travel only, a few px at most: it is read almost all the time and never scales).
// It works only over designed scenes (the hook); over footage the camera stays at rest, because the
// footage is sized, not scaled, to keep its text sharp (footage.tsx).
import React from "react";
import { grid, signature } from "../design";
import { FPS } from "../timeline";
import { useSeconds } from "./time";

export type Shot = { s: number; fx: number; fy: number; sx: number; sy: number };
const REST: Shot = { s: 1, fx: grid.width / 2, fy: grid.height / 2, sx: grid.width / 2, sy: grid.height / 2 };

/** A move: from `at` (seconds) over `frames`, to `shot`. Moves never overlap. */
type Move = { at: number; frames: number; shot: Shot };

// The hook (timeline.ts beat 1). Desk coordinates are the frame's at rest. Shelves: left centre (449, 400),
// right centre (1471, 400).
const CLOSE_LEFT: Shot = { s: 1.12, fx: 449, fy: 400, sx: 780, sy: 500 };
const MOVES: Move[] = [
  { at: 0, frames: 1, shot: CLOSE_LEFT },
  // A slow dolly while the first line is said.
  { at: 1.9, frames: 66, shot: { ...CLOSE_LEFT, s: 1.15 } },
  // "A kilometre away": the camera travels the kilometre to the other shelf.
  { at: 4.0, frames: 48, shot: { s: 1.15, fx: 1471, fy: 400, sx: 1140, sy: 500 } },
  // "Nobody sees both shelves": it pulls back until both are in view, under the headline.
  { at: 6.2, frames: 44, shot: { s: 0.86, fx: 960, fy: 400, sx: 960, sy: 470 } },
  // The loop is laid out on the frame itself: back to rest as the shelves clear.
  { at: 9.45, frames: 40, shot: REST },
];

const lerp = (a: Shot, b: Shot, p: number): Shot => ({
  s: a.s + (b.s - a.s) * p,
  fx: a.fx + (b.fx - a.fx) * p,
  fy: a.fy + (b.fy - a.fy) * p,
  sx: a.sx + (b.sx - a.sx) * p,
  sy: a.sy + (b.sy - a.sy) * p,
});

export const shotAt = (seconds: number, fps: number): Shot => {
  let cam = REST;
  for (const m of MOVES) {
    if (seconds < m.at) break;
    const p = Math.min(1, ((seconds - m.at) * fps) / m.frames);
    cam = lerp(cam, m.shot, signature.flightEase(p));
  }
  return cam;
};

/** The layer transform for a depth: translate then scale from the top-left, blended toward rest by depth. */
const layer = (cam: Shot, depth: number) => {
  const s = 1 + (cam.s - 1) * depth;
  // Where the desk's top-left lands on screen at this shot, then the same blend for travel.
  const tx = (cam.sx - cam.fx * cam.s) * depth;
  const ty = (cam.sy - cam.fy * cam.s) * depth;
  const still = Math.abs(s - 1) < 1e-4 && Math.abs(tx) < 0.01 && Math.abs(ty) < 0.01;
  return { s, tx, ty, still };
};

/** Desk objects: everything placed in desk coordinates that the camera films. At rest, no transform at all. */
export const Desk: React.FC<{ depth?: number; children: React.ReactNode }> = ({ depth = signature.depth.card, children }) => {
  const seconds = useSeconds();
  const { s, tx, ty, still } = layer(shotAt(seconds, FPS), depth);
  return (
    <div style={{ position: "absolute", inset: 0, transformOrigin: "0 0", transform: still ? undefined : `translate(${tx.toFixed(2)}px, ${ty.toFixed(2)}px) scale(${s.toFixed(5)})` }}>
      {children}
    </div>
  );
};

/** The caption band's parallax: a few px of travel in the camera's direction, never a scale. */
export const useCaptionDrift = (): [number, number] => {
  const seconds = useSeconds();
  const a = layer(shotAt(seconds, FPS), signature.depth.caption);
  const b = layer(shotAt(seconds, FPS), signature.depth.card);
  const m = signature.captionTravelMax;
  const c = (v: number) => Math.max(-m, Math.min(m, v));
  return [c(a.tx - b.tx), c(a.ty - b.ty)];
};
