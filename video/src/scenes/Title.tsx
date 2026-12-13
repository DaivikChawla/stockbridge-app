// 0:00 to 0:03. The title card on the carbon sheet, like the deck's first slide.
import React from "react";
import { Img, interpolate, staticFile, useCurrentFrame } from "remotion";
import { Hand, LedgerPage } from "../components/paper";
import { At } from "../components/time";
import { beats } from "../timeline";
import { carbonSheet, layout, size } from "../tokens";

const Card: React.FC = () => {
  const frame = useCurrentFrame();
  return (
    <LedgerPage sheet="carbon">
      <Img
        src={staticFile("brand/wordmark-reversed.svg")}
        style={{ position: "absolute", left: layout.left, top: 230, width: 820, opacity: interpolate(frame, [0, 10], [0, 1], { extrapolateRight: "clamp" }), translate: `0px ${interpolate(frame, [0, 14], [16, 0], { extrapolateRight: "clamp" })}px` }}
      />
      <Hand x={layout.left} y={520} w={1500} fontSize={64} sheet="carbon">
        Nobody sees both shelves. Stockbridge does.
      </Hand>
      <div style={{ position: "absolute", left: layout.left, top: 700, fontSize: size.body, color: carbonSheet.ink }}>Tech4Bharat GAVS Hackathon 2026 · Problem statement 5.1 · Agentic AI</div>
      <div style={{ position: "absolute", left: layout.left, top: 770, fontSize: size.source + 4, color: carbonSheet.inkSoft }}>Team Terra · Thapar Institute of Engineering and Technology, Patiala</div>
    </LedgerPage>
  );
};

export const Title: React.FC = () => (
  <At from={beats.title.start} to={beats.title.end + 0.3} name="Title card" fade={0}>
    <Card />
  </At>
);
