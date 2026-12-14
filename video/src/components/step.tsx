// One step of the agent's run, beside the dashboard: the verb in the agent's red hand, one line
// of what it did, and, when it has one, the number with its label. One card at a time.
import React from "react";
import { colour, grid, leading, SIDE, tracking, type } from "../design";
import { font, radius, space } from "../tokens";
import { AfterLanding, CountUp, Tag, type TagKind } from "./paper";

export const StepCard: React.FC<{ verb: string; text: string; y?: number; number?: { to: number; at: number; prefix?: string; after?: string }; tag?: TagKind; tagText?: string }> = ({
  verb,
  text,
  y = grid.stageTop + 52,
  number,
  tag,
  tagText,
}) => (
  <div
    style={{
      position: "absolute",
      left: SIDE.x,
      top: y,
      width: SIDE.w,
      boxSizing: "border-box",
      padding: `${space.l}px ${space.l}px ${space.xl}px`,
      background: colour.card,
      border: `1.5px solid ${colour.ink}`,
      borderRadius: radius.medium,
    }}
  >
    <div style={{ fontSize: type.label, color: colour.quiet, fontWeight: font.weight.medium }}>The agent</div>
    <div style={{ fontFamily: font.hand, fontWeight: font.weight.bold, fontSize: type.hand - 4, lineHeight: 1.1, color: colour.accent, marginTop: space.xs }}>{verb}</div>
    <div style={{ fontSize: type.calloutBody, lineHeight: leading.body, marginTop: space.s, color: colour.ink }}>{text}</div>
    {number ? (
      <div style={{ marginTop: space.l }}>
        <div style={{ fontSize: type.stat - 8, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.display, lineHeight: 1 }}>
          <CountUp to={number.to} at={number.at} prefix={number.prefix} />
        </div>
        {number.after ? <div style={{ fontSize: type.calloutBody, fontWeight: font.weight.semibold, marginTop: space.xs }}>{number.after}</div> : null}
      </div>
    ) : null}
    {tag ? (
      number ? (
        <AfterLanding at={number.at} style={{ marginTop: space.m }}>
          <Tag kind={tag} text={tagText} />
        </AfterLanding>
      ) : (
        <div style={{ marginTop: space.m }}>
          <Tag kind={tag} text={tagText} style={{ whiteSpace: "normal" }} />
        </div>
      )
    ) : null}
  </div>
);
