// 1:05 to 1:55. Beat 3, one run of the agent: saw, refused, planned, asked, heard, re-planned.
// The dashboard is the picture; one step card beside it says what the agent just did.
import React from "react";
import { ClipLayer, Shell } from "../components/footage";
import { Callout } from "../components/paper";
import { StepCard } from "../components/step";
import { At } from "../components/time";
import { BROWSER, grid, motion, phoneAt } from "../design";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";

// The two owners' phones, each with its card: phone in columns 0 to 2, card in 3 to 5; phone in 6 to 8, card in 9 to 11.
const phone1 = phoneAt(0);
const phone2 = phoneAt(6);
const CHIT_Y = 380;

export const Agent: React.FC = () => (
  <>
    <Shell kind="browser" rect={BROWSER} from={65} to={93.6} name="Dashboard: run and plan">
      <ClipLayer cut={cuts.b3Run} enter="none" />
      <ClipLayer cut={cuts.b3Plan} />
    </Shell>
    <At from={65.6} to={70.0} name="Step: run">
      <StepCard verb="Runs" text="One click on the Route book." />
    </At>
    <At from={70.0} to={76.2} name="Step: saw" delay={motion.exitFrames}>
      <StepCard verb="Saw" text="5 batches that won't sell in time" number={{ to: n.atRisk, at: 71.4, prefix: "₹", after: "at risk" }} tag="Synthetic" />
    </At>
    <At from={76.2} to={85.8} name="Step: refused" delay={motion.exitFrames}>
      <StepCard verb="Refused" text="Bread with 2 days left would expire on the next shelf too. A brand claim instead." />
    </At>
    <At from={85.8} to={93.4} name="Step: planned" delay={motion.exitFrames}>
      <StepCard verb="Planned" text="9 Horlicks: 6 to Manjunatha, 3 to New Hira" />
    </At>

    <Shell kind="phone" rect={phone1} from={93.6} to={102.4} name="S24, the giving shop" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b3Owner1} enter="none" />
    </Shell>
    <Shell kind="phone" rect={phone2} from={93.6} to={102.4} name="Phone 2, the taking shop" delay={motion.exitFrames + motion.stagger}>
      <ClipLayer cut={cuts.b3Owner2} enter="none" />
    </Shell>
    <At from={94.2} to={102.2} name="Credit note">
      <Callout x={grid.x(3)} y={CHIT_Y} maxW={grid.span(3)} kicker="Sri Sai Super Mart, the S24" title={`Credit note ₹${n.creditNote.toLocaleString("en-IN")}`} body="for the 9 jars it gives back" />
    </At>
    <At from={95.2} to={100.0} name="You sell about 3">
      <Callout x={grid.x(9)} y={CHIT_Y} maxW={grid.span(3)} kicker="Manjunatha Provisions, phone 2" title="You sell about 3 a week" body="Offered 6 jars" />
    </At>
    <At from={100.0} to={102.2} name="Only 3" delay={motion.exitFrames}>
      <Callout x={grid.x(9)} y={CHIT_Y} maxW={grid.span(3)} kicker="Manjunatha Provisions, phone 2" title="Only 3" body="The owner sets the number" />
    </At>

    <Shell kind="browser" rect={BROWSER} from={102.4} to={115.5} name="Dashboard: answers and re-plan" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b3Answers} enter="none" />
      <ClipLayer cut={cuts.b3Replan} />
    </Shell>
    <At from={102.8} to={108.6} name="Step: asked">
      <StepCard verb="Asked" text="The other owners: we answer for them from the dashboard." tag="Simulated" tagText="Answers: Simulated" />
    </At>
    <At from={108.6} to={115.5} name="Step: re-planned" delay={motion.exitFrames}>
      <StepCard verb="Re-planned" text="One owner said no. Two more shops take the stock. Sri Sai is not asked again." />
    </At>
  </>
);
