// 1:55 to 2:25. Beat 4, drafts for the accountant and the van's route.
import React from "react";
import { ClipLayer, Shell } from "../components/footage";
import { Callout } from "../components/paper";
import { At } from "../components/time";
import { BROWSER, grid, motion, phoneAt, SIDE } from "../design";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";

const phone = phoneAt(3);
const side = { x: grid.x(6), maxW: grid.span(5) };
const Y = 360;
const SIDE_Y = grid.stageTop + 52;

export const Van: React.FC = () => (
  <>
    <Shell kind="browser" rect={BROWSER} from={115} to={123.2} name="Dashboard: documents">
      <ClipLayer cut={cuts.b4Docs} enter="none" />
    </Shell>
    <At from={115.8} to={123} name="Drafts">
      <Callout x={SIDE.x} y={SIDE_Y} w={SIDE.w} kicker="Credit note CN-105, Sri Sai" title="Drafts for the accountant" body={`This one: ${n.docJars} jars to Raghavendra, ₹${n.docNote}. Nothing is posted by itself.`} />
    </At>

    <Shell kind="phone" rect={phone} from={123.2} to={140.2} name="Delivery app" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b4Route} enter="none" />
      <ClipLayer cut={cuts.b4Count} />
      <ClipLayer cut={cuts.b4Confirm} />
    </Shell>
    <At from={124.0} to={131.8} name="Route">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Delivery app" title="The pick-up joins today's route" body="Same van, same visit." />
    </At>
    <At from={132.6} to={136.6} name="Counted" delay={motion.exitFrames}>
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Stop 1, Sri Sai Super Mart" title={`Driver counts: ${n.planSecond} of ${n.planSecond} agreed`} />
    </At>
    <At from={136.8} to={140.0} name="Owner confirms" delay={motion.exitFrames}>
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Stop 1, Sri Sai Super Mart" title="The owner taps Confirm" body="On their own phone, or reads out a code." />
    </At>

    <Shell kind="browser" rect={BROWSER} from={140.2} to={145.5} name="Dashboard: stock by shop" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b4Twin} enter="none" />
    </Shell>
    <At from={140.9} to={145.5} name="Live stock view">
      <Callout x={SIDE.x} y={SIDE_Y} w={SIDE.w} title="Live stock view" body="Sri Sai's Horlicks lot, by batch and expiry. Only the distributor sees every shop." />
    </At>
  </>
);
