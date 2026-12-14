// 2:25 to 2:45. Beat 5, what we measured. Numbers and labels as in the deck (slide 6).
import React from "react";
import { interpolate, useCurrentFrame, useVideoConfig } from "remotion";
import { FootageSlot } from "../components/footage";
import { CountUp, Source, Tag } from "../components/paper";
import { At } from "../components/time";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";
import { font, layout, paper, radius, size } from "../tokens";

const BAR_MAX = 520;
const headline: React.CSSProperties = { fontSize: 60, fontWeight: font.weight.extrabold, fontStretch: "125%", lineHeight: 1.1 };
const num: React.CSSProperties = { fontSize: 96, fontWeight: font.weight.extrabold, fontStretch: "125%", lineHeight: 1 };

const Bar: React.FC<{ from: number; to: number; colour: string; delay?: number; seconds?: number }> = ({ from, to, colour, delay = 0, seconds = 1.2 }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const w = interpolate(frame - delay * fps, [0, seconds * fps], [from, to], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: (t) => 1 - Math.pow(1 - t, 3) });
  return <div style={{ height: 40, width: Math.max(0, w), background: colour, borderRadius: radius.extraSmall }} />;
};

const Checksum: React.FC = () => (
  <div style={{ position: "absolute", left: layout.left, top: 110, width: 800 }}>
    <div style={headline}>Bills saved wrong without warning</div>
    <div style={{ marginTop: 14 }}>
      <Tag kind="Synthetic" />
    </div>
    <div style={{ fontSize: size.body - 4, marginTop: 34 }}>Reading the words only</div>
    <div style={{ display: "flex", alignItems: "center", gap: 24, marginTop: 8 }}>
      <Bar from={0} to={BAR_MAX} colour={paper.munim} />
      <span style={num}>
        <CountUp to={n.wrongWordsOnly} seconds={1.2} />
      </span>
    </div>
  </div>
);

const Checked: React.FC = () => (
  <div style={{ position: "absolute", left: layout.left, top: 560, width: 860 }}>
    <div style={{ fontSize: size.body - 4 }}>Words checked against the UPI amount</div>
    <div style={{ display: "flex", alignItems: "center", gap: 24, marginTop: 8 }}>
      <Bar from={BAR_MAX} to={(n.wrongWithChecksum / n.wrongWordsOnly) * BAR_MAX} colour={paper.stamp} delay={0.4} seconds={1.4} />
      <span style={{ ...num, color: paper.stamp }}>
        <CountUp from={n.wrongWordsOnly} to={n.wrongWithChecksum} seconds={1.4} delay={0.4} />
      </span>
    </div>
    <div style={{ fontSize: size.body, marginTop: 24, fontWeight: font.weight.semibold }}>
      {n.wrongWordsOnly} to {n.wrongWithChecksum}, of {n.upiBills} synthetic UPI sales
    </div>
    <div style={{ fontSize: size.body - 4, marginTop: 10, color: paper.stamp, fontWeight: font.weight.semibold }}>
      {n.savedRight} of {n.upiBills} UPI bills saved correctly
    </div>
  </div>
);

const Backtest: React.FC = () => (
  <div style={{ position: "absolute", left: layout.left, top: 110, width: 1600 }}>
    <div style={headline}>Expired stock</div>
    <div style={{ display: "flex", alignItems: "baseline", gap: 40, marginTop: 20 }}>
      <span style={{ ...num, fontSize: 200, color: paper.stamp }}>
        −<CountUp to={n.expiredDropPct} seconds={1.4} />%
      </span>
      <span style={{ fontSize: 56, fontWeight: font.weight.bold }}>
        {n.backtestShops} shops, {n.backtestYears} year
      </span>
    </div>
    <div style={{ marginTop: 10 }}>
      <Tag kind="Synthetic" />
    </div>
    <div style={{ fontSize: size.body - 4, marginTop: 36 }}>Stock expired a year, without and with the agent: ₹{n.expiredBeforeLakh} lakh to ₹{n.expiredAfterLakh} lakh</div>
    <div style={{ display: "grid", gridTemplateColumns: "300px 1fr", alignItems: "center", rowGap: 14, marginTop: 20, fontSize: size.source + 2 }}>
      <span>Without the agent</span>
      <Bar from={0} to={1200} colour={paper.munim} />
      <span>With the agent</span>
      <Bar from={0} to={(n.expiredAfterLakh / n.expiredBeforeLakh) * 1200} colour={paper.stamp} delay={0.6} />
    </div>
    <Source style={{ marginTop: 22 }}>A simulated distributor with {n.backtestShops} shops, over a full year, 6 runs</Source>
  </div>
);

export const Evals: React.FC = () => (
  <>
    <FootageSlot cut={cuts.b5Evals} rect={{ x: 1060, y: 110, w: 740, h: 510 }} blurPlaceholder />
    <At from={145.3} to={156.8} name="Checksum numbers">
      <Checksum />
    </At>
    <At from={152.8} to={156.8} name="Checked against the UPI amount" fade={6}>
      <Checked />
    </At>
    <At from={156.8} to={165} name="Backtest numbers">
      <Backtest />
    </At>
  </>
);
