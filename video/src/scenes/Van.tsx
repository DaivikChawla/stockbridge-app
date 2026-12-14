// 1:55 to 2:25. Beat 4, drafts for the accountant and the van's route.
import React from "react";
import { ClipLayer, Shell } from "../components/footage";
import { Callout } from "../components/paper";
import { At } from "../components/time";
import { BROWSER, grid, motion, phoneAt, SIDE } from "../design";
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
      <Callout x={SIDE.x} y={SIDE_Y} w={SIDE.w} title="Drafts for the accountant" body="Credit note and invoices. Nothing is posted by itself." />
    </At>

    <Shell kind="phone" rect={phone} from={123.2} to={140.2} name="Delivery app" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b4Route} enter="none" />
      <ClipLayer cut={cuts.b4Stop} />
      <ClipLayer cut={cuts.b4Count} />
    </Shell>
    <At from={124.0} to={131.8} name="Route">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Delivery app" title="The pick-up joins today's route" body="Same van, same visit." />
    </At>
    <At from={132.6} to={140.0} name="Counted" delay={motion.exitFrames}>
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Stop 1" title="Driver counts: 3 of 3 agreed" />
    </At>
    <At from={136.6} to={140.0} name="Owner confirms" delay={motion.stagger}>
      <Callout x={side.x} y={Y + 170} maxW={side.maxW} title="The owner confirms on their phone" />
    </At>

    <Shell kind="browser" rect={BROWSER} from={140.2} to={145.5} name="Dashboard: stock by shop" delay={motion.exitFrames}>
      <ClipLayer cut={cuts.b4Twin} enter="none" />
    </Shell>
    <At from={140.9} to={145.5} name="Live stock view">
      <Callout x={SIDE.x} y={SIDE_Y} w={SIDE.w} title="Live stock view" body="Every shop's stock by batch and expiry. Only the distributor sees it." />
    </At>
  </>
);
