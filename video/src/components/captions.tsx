// Burned-in captions: one paper chit in the band under the stage, readable at phone size.
import React from "react";
import { captionAt } from "../captions";
import { font, layout, paper, radius, size, space } from "../tokens";
import { useSeconds } from "./time";

export const CaptionBand: React.FC = () => {
  const seconds = useSeconds();
  const c = captionAt(seconds);
  if (!c) return null;
  const fadeIn = Math.min(1, (seconds * 1000 - c.startMs) / 120);
  const fadeOut = Math.min(1, (c.endMs - seconds * 1000) / 120);
  return (
    <div style={{ position: "absolute", left: 0, right: 0, top: layout.stageBottom + space.xl, display: "flex", justifyContent: "center", opacity: Math.min(fadeIn, fadeOut) }}>
      <div
        style={{
          maxWidth: 1600,
          padding: `${space.s}px ${space.xxl}px`,
          background: paper.card,
          border: `2px solid ${paper.ink}`,
          borderRadius: radius.medium,
          color: paper.ink,
          fontFamily: font.body,
          fontSize: size.caption,
          fontWeight: font.weight.semibold,
          lineHeight: 1.22,
          textAlign: "center",
        }}
      >
        {c.kind === "customer" ? <span style={{ color: paper.inkSoft, fontWeight: font.weight.medium }}>Customer, in Hindi: </span> : null}
        {c.kind === "customer" ? `“${c.text}”` : c.text}
      </div>
    </div>
  );
};
