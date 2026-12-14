// 1:05 to 1:55. Beat 3, one run of the agent: saw, refused, planned, asked, heard, re-planned.
import React from "react";
import { FootageSlot, phoneRect } from "../components/footage";
import { Callout, CountUp, Hand, Tag } from "../components/paper";
import { At } from "../components/time";
import { Trace, type TraceStep } from "../components/trace";
import { numbers as n } from "../numbers";
import { beats, cuts } from "../timeline";
import { font, layout, paper, size } from "../tokens";

const browser = { x: layout.left, y: 100, w: 1180, h: 740 };
const phone1 = phoneRect(layout.left, 140, 560);
const phone2 = phoneRect(720, 140, 560);

const steps: TraceStep[] = [
  { verb: "Saw", text: "5 batches won't sell in time", at: 70.3 },
  { verb: "Refused", text: "Bread, 2 days left: brand claim", at: 76.3 },
  { verb: "Planned", text: "9 Horlicks: 6 and 3", at: 86 },
  { verb: "Asked", text: "Both owners, on their phones", at: 92 },
  { verb: "Heard", text: "Manjunatha: only 3", at: 99.4 },
  { verb: "Re-planned", text: "New Hira takes 3 more", at: 108 },
];

const PhoneLabel: React.FC<{ x: number; children: React.ReactNode }> = ({ x, children }) => (
  <div style={{ position: "absolute", left: x, top: 96, fontSize: size.source, fontWeight: font.weight.semibold, color: paper.inkSoft }}>{children}</div>
);

export const Agent: React.FC = () => (
  <>
    <At from={beats.agent.start} to={beats.van.end} name="Synthetic demo route tag">
      <Tag kind="Synthetic" text="Synthetic demo route" style={{ position: "absolute", left: layout.left, top: 40 }} />
    </At>
    <FootageSlot cut={cuts.b3Run} rect={browser} />
    <At from={65.5} to={70} name="Run agent">
      <Callout x={200} y={700}>Run agent</Callout>
    </At>
    <At from={70.5} to={76.1} name="At risk">
      <Callout x={200} y={600} tag="Synthetic" big>
        <CountUp to={n.atRisk} prefix="₹" seconds={1.2} /> at risk
      </Callout>
    </At>
    <At from={77} to={86} name="Would expire">
      <Hand x={200} y={740} fontSize={54} backing>
        Would expire on the next shelf too.
      </Hand>
    </At>

    <At from={90} to={104} name="Owner labels">
      <PhoneLabel x={phone1.x}>Sri Sai Super Mart, the S24</PhoneLabel>
      <PhoneLabel x={phone2.x}>Manjunatha Provisions, phone 2</PhoneLabel>
    </At>
    <FootageSlot cut={cuts.b3Owner1} rect={phone1} />
    <FootageSlot cut={cuts.b3Owner2} rect={phone2} />
    <At from={92} to={104} name="Credit note">
      <Callout x={phone1.x} y={715} w={520}>
        Credit note ₹{n.creditNote.toLocaleString("en-IN")}
      </Callout>
    </At>
    <At from={92} to={99.4} name="You sell about 3">
      <Callout x={phone2.x} y={715} w={600}>
        You sell about 3 a week
      </Callout>
    </At>
    <At from={99.6} to={104} name="Only 3">
      <Callout x={phone2.x} y={715} w={600}>
        Only 3
      </Callout>
    </At>

    <FootageSlot cut={cuts.b3Answers} rect={browser} fade={0} />
    <At from={104.5} to={115} name="Simulated answers">
      <Tag kind="Simulated" text="Answers for the other owners: Simulated" style={{ position: "absolute", left: 200, top: 230 }} />
    </At>
    <At from={108.6} to={115} name="Not asking again">
      <Hand x={200} y={740} fontSize={54} backing>
        Not asking Sri Sai again.
      </Hand>
    </At>

    <At from={70.3} to={115} name="Agent trace" fade={10}>
      <Trace x={1380} y={100} w={420} steps={steps} circle={{ verb: "Refused", at: 77 }} />
    </At>
  </>
);
