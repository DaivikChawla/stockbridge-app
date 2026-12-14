// 2:45 to 3:00. Beat 6, the business model, the team and the closing card.
import React from "react";
import { Img, interpolate, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { FootageSlot } from "../components/footage";
import { CountUp, Hand, Tag } from "../components/paper";
import { At } from "../components/time";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";
import { font, layout, paper, size } from "../tokens";

const Fee: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  return (
      <div style={{ position: "absolute", left: 1190, top: 150, width: 620 }}>
        <div style={{ fontSize: size.number, fontWeight: font.weight.extrabold, fontStretch: "125%", lineHeight: 1 }}>
          <CountUp to={n.feePerShop} prefix="₹" seconds={1} />
        </div>
        <div style={{ fontSize: size.body, lineHeight: 1.25, marginTop: 16 }}>per active shop a month, paid by the distributor</div>
        <div style={{ marginTop: 16 }}>
          <Tag kind="Our estimate" />
        </div>
        <div style={{ fontSize: size.body - 4, marginTop: 36, color: paper.inkSoft }}>Shops use it free.</div>
        <div style={{ fontSize: size.body - 4, marginTop: 8, color: paper.inkSoft, opacity: interpolate(frame, [4.5 * fps, 5 * fps], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" }) }}>
          JanAI Café helpers earn by setting shops up.
        </div>
      </div>
  );
};

export const Close: React.FC = () => (
  <>
    <FootageSlot cut={cuts.b6Team} rect={{ x: layout.left, y: 110, w: 960, h: 540 }} />
    <At from={165.5} to={172} name="Fee">
      <Fee />
    </At>
    <At from={172} to={180} name="Closing card" fade={10}>
      <Img src={staticFile("brand/wordmark.svg")} style={{ position: "absolute", left: layout.left, top: 130, width: 760 }} />
      <Hand x={layout.left} y={350} w={1500} fontSize={60}>
        Less stock expires. People still decide.
      </Hand>
      <div style={{ position: "absolute", left: layout.left, top: 470, fontSize: 64, fontWeight: font.weight.extrabold, fontStretch: "112%" }}>stockbridge-three.vercel.app</div>
      <div style={{ position: "absolute", left: layout.left, top: 580, fontSize: size.body - 4 }}>Team Terra: Daivik Chawla, Amogh Anand, Parv Dua · Thapar Institute, Patiala</div>
      <div style={{ position: "absolute", left: layout.left, top: 645, fontSize: size.source + 4, color: paper.inkSoft }}>Tech4Bharat GAVS Hackathon 2026 · Problem statement 5.1</div>
    </At>
  </>
);
