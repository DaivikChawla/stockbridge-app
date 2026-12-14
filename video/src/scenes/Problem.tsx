// 0:03 to 0:20. Beat 1, the problem: the counter on the S24, then the two numbers with their sources.
import React from "react";
import { FootageSlot, phoneRect, StillFrame } from "../components/footage";
import { CountUp, Hand, Source, Tag } from "../components/paper";
import { At } from "../components/time";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";
import { font, layout, paper, size } from "../tokens";

const COL = 1150;
const COL_W = 650;
// The counter phone sits in the middle of the space left of the number column.
const PHONE_H = 750;
const PHONE_X = Math.round((layout.left + COL - phoneRect(0, 0, PHONE_H).w) / 2);

const big: React.CSSProperties = { fontSize: size.title, fontWeight: font.weight.extrabold, fontStretch: "125%", lineHeight: 1.05, color: paper.munim, whiteSpace: "nowrap" };

export const Problem: React.FC = () => (
  <>
    <At from={3} to={9.5} name="Staged tag">
      <Tag kind="Staged" text="Staged: team members play the customer and the owner" style={{ position: "absolute", left: layout.left, top: 40 }} />
    </At>
    <FootageSlot cut={cuts.b1Counter} rect={phoneRect(PHONE_X, 100, PHONE_H)} />
    <At from={3.4} to={9.5} name="1.3 to 1.4 crore">
      <div style={{ position: "absolute", left: COL, top: 150, width: COL_W }}>
        <div style={big}>
          <CountUp to={n.kiranaCroreLow} decimals={1} seconds={1} /> to <CountUp to={n.kiranaCroreHigh} decimals={1} seconds={1} />
        </div>
        <div style={{ ...big, fontSize: size.title * 0.8 }}>crore</div>
        <div style={{ fontSize: size.body, marginTop: 16 }}>kirana stores in India</div>
        <Source style={{ marginTop: 18 }}>Source: AICPDF; DPIIT/ONDC</Source>
      </div>
    </At>
    <At from={9.5} to={20} name="Synthetic demo route tag">
      <Tag kind="Synthetic" text="Synthetic demo route" style={{ position: "absolute", left: layout.left, top: 40 }} />
    </At>
    <At from={9.5} to={20} name="Route still">
      <StillFrame kind="browser" rect={{ x: layout.left, y: 110, w: 920, h: 640 }} src="dash-twin.png" />
    </At>
    <At from={9.6} to={20} name="Nobody sees both shelves">
      <Hand x={COL} y={130} w={COL_W} fontSize={64}>
        Nobody sees both shelves.
      </Hand>
    </At>
    <At from={11.8} to={20} name="5 crore in Kerala">
      <div style={{ position: "absolute", left: COL, top: 330, width: COL_W }}>
        <div style={big}>
          ~₹<CountUp to={n.keralaCrore} seconds={0.8} /> crore
        </div>
        <div style={{ fontSize: size.body - 4, lineHeight: 1.25, marginTop: 14 }}>of expired and damaged stock uncollected in Kerala, April 2026</div>
        <Source style={{ marginTop: 18 }}>Source: AICPDF, via Madhyamam and South First</Source>
      </div>
    </At>
  </>
);
