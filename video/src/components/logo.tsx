// The st-bridge wordmark (design/brand/logo/wordmark.svg), inlined so its strokes can draw on letter by
// letter, as a pen writes it. The k's legs and the i's dot are filled shapes: they fade in as their letter
// is written. Colour comes from the sheet (tokens), never from the file.
import React from "react";
import { interpolate } from "remotion";

type Part = { d?: string; ellipse?: [number, number, number, number]; circle?: [number, number, number]; fill?: boolean };
type Letter = { x: number; parts: Part[] };

const LETTERS: Letter[] = [
  {
    x: 0,
    parts: [
      { d: "M 11,-27 C 13,-16 23,-10 39,-10 C 55,-10 67,-16 67,-29 C 67,-42 55,-47.5 40,-51 C 26,-54 13,-58 13,-71 C 13,-82 23,-90 39,-90 C 58,-90 66,-139 88,-139 C 100,-139 108,-131 108,-114 L 108,-30 C 108,-16 115,-11 128,-11 L 138,-11" },
      { d: "M 86,-89 L 136,-89" },
    ],
  },
  { x: 143, parts: [{ ellipse: [51, -50, 40, 40.5] }] },
  { x: 254, parts: [{ d: "M 77.24,-77.1 A 38 40.5 0 1 0 77.24,-22.9" }] },
  {
    x: 352,
    parts: [{ d: "M 11,-150 L 11,0" }, { d: "M 11,-16.55 L 86.87,-100 L 57.13,-100 L 11,-49.25 Z", fill: true }, { d: "M 30.64,-59.02 L 67.07,0 L 92.93,0 L 49.36,-70.58 Z", fill: true }],
  },
  { x: 457, parts: [{ d: "M 11,-150 L 11,0" }, { ellipse: [50, -50, 39, 40.5] }] },
  { x: 571, parts: [{ d: "M 11,-100 L 11,0" }, { d: "M 11,-56 C 11,-80 24,-89 44,-89 L 54,-89" }] },
  { x: 635, parts: [{ d: "M 11,-100 L 11,0" }, { circle: [11, -128, 12.5], fill: true }] },
  { x: 671, parts: [{ ellipse: [50, -50, 39, 40.5] }, { d: "M 89,-150 L 89,0" }] },
  { x: 783, parts: [{ ellipse: [50, -50, 39, 40.5] }, { d: "M 89,-100 L 89,8 C 89,30 73,37 50,37 C 32,37 19,32 13,22" }] },
  { x: 893, parts: [{ d: "M 11,-50 L 87,-50" }, { d: "M 87,-50 A 38 40.5 0 1 0 78.94,-25.07" }] },
];

const VIEW = { x: -6, y: -158, w: 1004, h: 212 };
export const LOGO_ASPECT = VIEW.h / VIEW.w;

/**
 * The wordmark at `width` px. `draw` runs 0 to 1 across the whole word: each letter takes `span` of it, and
 * starts a little after the one before, so the pen moves on before a letter is quite finished.
 */
export const Logo: React.FC<{ width: number; color: string; draw?: number; style?: React.CSSProperties }> = ({ width, color, draw = 1, style }) => {
  const n = LETTERS.length;
  const span = 0.28;
  const step = (1 - span) / (n - 1);
  return (
    <svg width={width} height={width * LOGO_ASPECT} viewBox={`${VIEW.x} ${VIEW.y} ${VIEW.w} ${VIEW.h}`} style={style} role="img" aria-label="Stockbridge">
      {LETTERS.map((l, i) => {
        const p = interpolate(draw, [i * step, i * step + span], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
        if (p <= 0) return null;
        const strokes = l.parts.filter((q) => !q.fill);
        return (
          <g key={l.x} transform={`translate(${l.x} 0)`}>
            {l.parts.map((q, k) => {
              if (q.fill) {
                const o = interpolate(p, [0.55, 1], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
                return q.circle ? <circle key={k} cx={q.circle[0]} cy={q.circle[1]} r={q.circle[2]} fill={color} opacity={o} /> : <path key={k} d={q.d} fill={color} opacity={o} />;
              }
              // Strokes of one letter draw one after the other.
              const si = strokes.indexOf(q);
              const sp = interpolate(p, [si / strokes.length, (si + 1) / strokes.length], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
              const common = { fill: "none", stroke: color, strokeWidth: 22, strokeLinecap: "butt" as const, strokeLinejoin: "round" as const, pathLength: 1, strokeDasharray: sp >= 1 ? undefined : 1, strokeDashoffset: sp >= 1 ? undefined : 1 - sp };
              if (sp <= 0) return null;
              return q.ellipse ? <ellipse key={k} cx={q.ellipse[0]} cy={q.ellipse[1]} rx={q.ellipse[2]} ry={q.ellipse[3]} {...common} /> : <path key={k} d={q.d} {...common} />;
            })}
          </g>
        );
      })}
    </svg>
  );
};
