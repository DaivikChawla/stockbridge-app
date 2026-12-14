// The agent's run as one ledger card beside the dashboard: a row is written in as the voice reaches
// each step (Saw, Refused, Planned, Asked, Re-planned). The newest row is written out in full, its verb
// in the agent's red hand; earlier rows fold to one ink line, so the card stays one glance tall.
import React from "react";
import { interpolate, interpolateColors } from "remotion";
import { colour, grid, leading, motion, SIDE, type } from "../design";
import { font, radius, space } from "../tokens";
import { Tag, type TagKind } from "./paper";
import { useFramesSince } from "./time";

export type LedgerRow = {
  at: number;
  verb: string;
  text: string;
  /** The row folded, once a later row is written: a few words after the verb. */
  short: string;
  /** A quiet line under the text: a gloss, or a detail. */
  note?: string;
  /** `keep`: the tag stays when the row folds (an honesty label for what is still on screen). */
  tag?: { kind: TagKind; text?: string; keep?: boolean };
  /** A line the voice leans on (the agent's memory): outlined in the accent from `at`. */
  mark?: { text: string; at: number };
};

const Row: React.FC<{ row: LedgerRow; next?: number }> = ({ row, next }) => {
  const since = useFramesSince(row.at);
  const untilNext = useFramesSince(next ?? Number.MAX_SAFE_INTEGER / 1000);
  if (since < 0) return null;
  const p = interpolate(since, [0, motion.enter.durationInFrames], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.countEase });
  const current = 1 - interpolate(untilNext, [0, 10], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
  const folded = untilNext >= 0;
  const markSince = useFramesSince(row.mark?.at ?? Number.MAX_SAFE_INTEGER / 1000);
  const markOn = interpolate(markSince, [motion.markDelay, motion.markDelay + motion.markDraw], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
  return (
    <div style={{ opacity: p, translate: `0px ${(1 - p) * motion.rise * 0.5}px`, paddingTop: space.m, borderTop: `1px solid ${colour.rule}`, marginTop: space.m }}>
      <div style={{ display: "flex", alignItems: "baseline", gap: space.s }}>
        <span style={{ fontFamily: font.hand, fontWeight: font.weight.bold, fontSize: type.hand - 16, lineHeight: 1.1, color: interpolateColors(current, [0, 1], [colour.ink, colour.accent]) }}>{row.verb}</span>
        {folded ? <span style={{ fontSize: type.label + 3, color: colour.ink }}>{row.short}</span> : null}
      </div>
      {folded ? null : <div style={{ fontSize: type.label + 3, lineHeight: leading.body, color: colour.ink, marginTop: space.xs }}>{row.text}</div>}
      {row.note && !folded ? <div style={{ fontSize: type.min, lineHeight: 1.3, color: colour.quiet, marginTop: space.xs }}>{row.note}</div> : null}
      {row.tag && (!folded || row.tag.keep) ? (
        <div style={{ marginTop: space.s }}>
          <Tag kind={row.tag.kind} text={row.tag.text} style={{ whiteSpace: "normal" }} />
        </div>
      ) : null}
      {row.mark ? (
        <div
          style={{
            marginTop: space.s,
            padding: `${space.xs}px ${space.s}px`,
            fontSize: type.label + 3,
            fontWeight: font.weight.semibold,
            lineHeight: 1.25,
            borderRadius: radius.small,
            outline: `${highlightStroke}px solid ${interpolateColors(markOn, [0, 1], [colour.card, colour.accent])}`,
          }}
        >
          {row.mark.text}
        </div>
      ) : null}
    </div>
  );
};
const highlightStroke = 3;

export const Ledger: React.FC<{ title: string; empty: string; rows: LedgerRow[] }> = ({ title, empty, rows }) => {
  const first = useFramesSince(rows[0].at);
  return (
    <div
      style={{
        position: "absolute",
        left: SIDE.x,
        top: grid.stageTop,
        width: SIDE.w,
        boxSizing: "border-box",
        padding: `${space.l}px ${space.l}px ${space.l}px`,
        background: colour.card,
        border: `1.5px solid ${colour.ink}`,
        borderRadius: radius.medium,
        fontFamily: font.body,
      }}
    >
      <div style={{ fontSize: type.label + 3, fontWeight: font.weight.semibold, color: colour.ink }}>{title}</div>
      {first < 0 ? <div style={{ fontSize: type.label, color: colour.quiet, marginTop: space.s }}>{empty}</div> : null}
      {rows.map((row, i) => (
        <Row key={row.verb} row={row} next={rows[i + 1]?.at} />
      ))}
    </div>
  );
};
