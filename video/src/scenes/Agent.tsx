// 1:05 to 1:55. Beat 3, one run of the agent: saw, refused, planned, asked, heard, re-planned.
// The dashboard is the picture, cropped to the part the voice names; one ledger card beside it is written
// in row by row as the agent works, so the run reads as one chain of decisions.
import React from "react";
import { ClipLayer, Shell } from "../components/footage";
import { Ledger, type LedgerRow } from "../components/ledger";
import { Callout } from "../components/paper";
import { At } from "../components/time";
import { BROWSER, grid, motion, phoneAt } from "../design";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";

// The two owners' phones, each with its card: phone in columns 0 to 2, card in 3 to 5; phone in 6 to 8, card in 9 to 11.
const phone1 = phoneAt(0);
const phone2 = phoneAt(6);
const CHIT_Y = 380;
const rupees = (v: number) => `₹${v.toLocaleString("en-IN")}`;

// Values the footage shows are written statically: the card never counts past what is on screen.
const rows: LedgerRow[] = [
  { at: 70.0, verb: "Saw", short: `${rupees(n.atRisk)} at risk`, text: `5 batches that won't sell in time, ${rupees(n.atRisk)} at risk`, tag: { kind: "Synthetic", text: "Synthetic stock" } },
  { at: 76.2, verb: "Refused", short: "bread, brand claim", text: "Bread with 2 days left: moving it only moves the loss", note: "Brand claim drafted: a claim to the maker for the loss" },
  { at: 86.4, verb: "Planned", short: `${n.jars} jars: ${n.planFirst} + ${n.planSecond}`, text: `${n.jars} Horlicks jars from Sri Sai: ${n.planFirst} to Manjunatha, ${n.planSecond} to New Hira` },
  { at: 93.6, verb: "Asked", short: "each owner", text: "Each owner on their own phone", tag: { kind: "Simulated", text: "Other owners' answers: Simulated", keep: true } },
  { at: 108.8, verb: "Re-planned", short: `${n.replanPlaced} of ${n.jars} placed`, text: `New Hira said no. Two more shops step in: ${n.replanPlaced} of ${n.jars} placed, ${n.jars - n.replanPlaced} still to place`, mark: { text: "Remembers: Sri Sai already said yes", at: 111.4 } },
];

const AgentLedger: React.FC = () => <Ledger title="The agent's run" empty="One click on the Route book starts it." rows={rows} />;

export const Agent: React.FC = () => (
  <>
    <Shell kind="browser" rect={BROWSER} from={65} to={93.6} name="Dashboard: run and plan" enter="none">
      <ClipLayer cut={cuts.b3Run} enter="none" />
      <ClipLayer cut={cuts.b3Plan} />
      <ClipLayer cut={cuts.b3Carton} />
    </Shell>
    <At from={65.6} to={93.6} name="Ledger, first part">
      <AgentLedger />
    </At>

    <Shell kind="phone" rect={phone1} from={93.6} to={102.4} name="S24, the giving shop" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b3Owner1} enter="none" />
    </Shell>
    <Shell kind="phone" rect={phone2} from={93.6} to={102.4} name="Phone 2, the taking shop" delay={motion.exitFrames + motion.stagger}>
      <ClipLayer cut={cuts.b3Owner2} enter="none" />
    </Shell>
    <At from={94.2} to={102.2} name="Credit note">
      <Callout x={grid.x(3)} y={CHIT_Y} maxW={grid.span(3)} kicker="Sri Sai Super Mart, the S24" title={`Credit note ${rupees(n.creditNote)}`} body={`A refund slip for the ${n.jars} jars it gives back`} />
    </At>
    <At from={95.2} to={100.0} name="You sell about 3">
      <Callout x={grid.x(9)} y={CHIT_Y} maxW={grid.span(3)} kicker="Manjunatha Provisions, phone 2" title={`You sell about ${n.planSecond} a week`} body={`Offered ${n.planFirst} jars`} />
    </At>
    <At from={100.0} to={102.2} name="Only 3" delay={motion.exitFrames}>
      <Callout x={grid.x(9)} y={CHIT_Y + 220} maxW={grid.span(3)} kicker="Manjunatha Provisions, phone 2" title={`Only ${n.planSecond}`} body="The owner sets the number" />
    </At>

    <Shell kind="browser" rect={BROWSER} from={102.4} to={115.5} name="Dashboard: answers and re-plan" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b3Answers} enter="none" />
      <ClipLayer cut={cuts.b3Replan} />
    </Shell>
    <At from={102.4} to={115.5} name="Ledger, second part" enter="fade" delay={motion.exitFrames}>
      <AgentLedger />
    </At>
  </>
);
