// The chapter rail (top left) and the honesty label opposite it (top right): small, quiet,
// sentence case. Both change with the shared spring.
import React from "react";
import { colour, grid, motion, type } from "../design";
import { chapters } from "../timeline";
import { font } from "../tokens";
import { Tag, type TagKind } from "./paper";
import { At } from "./time";

export const ChapterRail: React.FC = () => (
  <>
    {chapters.map((c, i) => (
      // The next label waits for the last one to leave, so two never overlap.
      <At key={c.label} from={c.from} to={c.to} name={`Chapter: ${c.label}`} enter="fade" delay={i ? motion.exitFrames : 0}>
        <div style={{ position: "absolute", left: grid.marginX, top: grid.railY, display: "flex", alignItems: "baseline", gap: 12, fontFamily: font.body, fontSize: type.label + 2, lineHeight: 1.2 }}>
          {c.n ? <span style={{ color: colour.quiet, fontWeight: font.weight.medium }}>{c.n}</span> : null}
          <span style={{ color: c.n ? colour.ink : colour.quiet, fontWeight: c.n ? font.weight.semibold : font.weight.medium }}>{c.label}</span>
        </div>
      </At>
    ))}
  </>
);

/** A label for the whole of a stretch (for example "Staged" over the counter), top right. */
export const TopLabel: React.FC<{ from: number; to: number; kind: TagKind; text?: string }> = ({ from, to, kind, text }) => (
  <At from={from} to={to} name={`Label: ${text ?? kind}`} enter="fade">
    <div style={{ position: "absolute", right: grid.marginX, top: grid.railY - 3 }}>
      <Tag kind={kind} text={text} />
    </div>
  </At>
);
