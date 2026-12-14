// The agent's Agent log as an overlay: each step it took, in the deck's words, with the verb in red hand.
import React from "react";
import { font, paper, radius, size, space } from "../tokens";
import { PenCircle } from "./paper";
import { useSeconds } from "./time";

export type TraceStep = { verb: string; text: string; at: number };

const ROW = 108;

export const Trace: React.FC<{ x: number; y: number; w: number; steps: TraceStep[]; circle?: { verb: string; at: number } }> = ({ x, y, w, steps, circle }) => {
  const seconds = useSeconds();
  const shown = steps.filter((s) => seconds >= s.at);
  const circled = circle ? shown.findIndex((s) => s.verb === circle.verb) : -1;
  return (
    <div style={{ position: "absolute", left: x, top: y, width: w, boxSizing: "border-box", background: paper.card, border: `1.5px solid ${paper.rule}`, borderRadius: radius.large, padding: `${space.s}px ${space.xl}px` }}>
      <div style={{ fontSize: size.tag, fontWeight: font.weight.bold, color: paper.inkSoft, padding: `${space.s}px 0` }}>What the agent did</div>
      {shown.map((s, i) => {
        const age = seconds - s.at;
        return (
          <div key={s.verb} style={{ position: "relative", height: ROW, borderTop: `1px solid ${paper.rule}`, paddingTop: space.s, opacity: Math.min(1, age * 4), translate: `0px ${Math.max(0, 12 - age * 48)}px` }}>
            <div style={{ fontFamily: font.hand, fontWeight: font.weight.bold, color: paper.munim, fontSize: 40, lineHeight: 1.05 }}>{s.verb}</div>
            <div style={{ fontSize: 28, lineHeight: 1.2, color: paper.ink }}>{s.text}</div>
            {i === circled && circle && seconds >= circle.at ? <CircleAt delaySeconds={seconds - circle.at} w={w - 2 * space.xl} /> : null}
          </div>
        );
      })}
    </div>
  );
};

const CircleAt: React.FC<{ delaySeconds: number; w: number }> = ({ delaySeconds, w }) => (
  <div style={{ position: "absolute", left: 0, top: 0 }}>
    <PenCircle x={-4} y={4} w={w + 8} h={ROW - 12} progress={Math.min(1, delaySeconds / 0.6)} />
  </div>
);
