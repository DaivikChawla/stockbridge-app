// 0:20 to 1:05. Beat 2, the sale at the counter: one S24 screen recording (F02, staged by the team).
import React from "react";
import { ClipLayer, hasFootage, Shell } from "../components/footage";
import { Callout, Hand, Stamp } from "../components/paper";
import { At } from "../components/time";
import { grid, motion, phoneAt } from "../design";
import { cuts } from "../timeline";
import { space } from "../tokens";

// The phone is the picture: as tall as the stage, columns 3 to 5, the cards beside it.
const phone = phoneAt(3);
const side = { x: grid.x(6), maxW: grid.span(5) };
const Y = 360;

export const Counter: React.FC = () => (
  <>
    <Shell kind="phone" rect={phone} from={20} to={65.5} name="S24">
      <ClipLayer cut={cuts.b2Phone} enter="none" />
    </Shell>

    <At from={21} to={27.6} name="Consent">
      <Callout x={side.x} y={Y} maxW={side.maxW} title="Turned on by the owner, with consent" body="Audio is never stored." />
    </At>
    <At from={28.2} to={34.8} name="Heard">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Heard" title="Parle-G × 3, Surf Excel × 1" />
    </At>
    {hasFootage(cuts.b2Phone) ? (
      <At from={36} to={41} name="Real UPI notification">
        <Callout x={side.x} y={Y} maxW={side.maxW} title="Real UPI notification" />
      </At>
    ) : null}
    <At from={41.2} to={47} name="Saved 50">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Saved" title="₹50 = 3 × Parle-G ₹10 + Surf Excel ₹20" body="The items add up to the amount paid." />
    </At>
    <At from={52.2} to={57} name="Surf 10 or 20">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Two baskets make ₹30. It asks:" title="Surf ₹10 or ₹20?" />
    </At>
    <At from={57} to={62} name="Paid stamp" enter="none">
      <Stamp x={phone.x + 60} y={phone.y + 430} text="Paid" />
    </At>
    <At from={57.3} to={62} name="Saved 30" delay={motion.exitFrames}>
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Saved" title="₹30" />
    </At>
    <At from={58} to={62} name="It asks" delay={motion.stagger}>
      <Hand x={side.x} y={Y + 200} w={side.maxW} style={{ paddingLeft: space.xs }}>
        It asks; it never guesses.
      </Hand>
    </At>
    <At from={62.2} to={65.5} name="Mic off" delay={motion.exitFrames}>
      <Callout x={side.x} y={Y} maxW={side.maxW} title="Mic off" body="Cash sales: one tap." />
    </At>
  </>
);
