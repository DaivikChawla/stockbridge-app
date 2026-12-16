// 0:20 to 1:05. Beat 2, the sale at the counter: one S24 screen recording (F02, staged by the team).
import React from "react";
import { ClipLayer, hasFootage, Shell } from "../components/footage";
import { Callout, Hand, Stamp } from "../components/paper";
import { At } from "../components/time";
import { colour, grid, motion, phoneAt, tracking, type } from "../design";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";
import { font, radius, space } from "../tokens";

// The phone is the picture: as tall as the stage, columns 3 to 5, the cards beside it.
const phone = phoneAt(3);
const side = { x: grid.x(6), maxW: grid.span(5) };
const Y = 360;

/** The check, as a sum the eye can follow while the voice explains it. Prices from the demo catalogue. */
const Check: React.FC = () => (
  <div style={{ position: "absolute", left: side.x, top: Y - 40, width: side.maxW, boxSizing: "border-box", padding: space.xl, background: colour.card, border: `1.5px solid ${colour.ink}`, borderRadius: radius.medium, fontFamily: font.body }}>
    <div style={{ fontSize: type.calloutBody, color: colour.quiet }}>The check</div>
    <div style={{ fontSize: type.stat, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.title, lineHeight: 1.1, marginTop: space.s }}>
      ₹{n.upiPaid} by UPI
      <br />= 3 × ₹{n.parleG} + ₹{n.surf} <span style={{ color: colour.good }}>✓</span>
    </div>
    <div style={{ display: "grid", gridTemplateColumns: "auto 1fr", columnGap: space.l, rowGap: space.xs, marginTop: space.l, fontSize: type.calloutBody }}>
      <span>Parle-G × 3</span>
      <span>₹{n.parleG} each</span>
      <span>Surf Excel × 1</span>
      <span>₹{n.surf}</span>
    </div>
    <div style={{ fontSize: type.calloutBody, marginTop: space.l, color: colour.ink }}>The items add up to what was paid, so the bill is saved.</div>
  </div>
);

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
    <At from={36} to={41} name="Paid by UPI">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker={`Paid ₹${n.upiPaid} by UPI`} title={hasFootage(cuts.b2Phone) ? "Real UPI notification" : "The payment notification arrives"} />
    </At>
    <At from={41.2} to={47} name="The check: 50 = 3 x 10 + 20">
      <Check />
    </At>
    <At from={52.2} to={57} name="Surf 10 or 20">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Two different baskets, both ₹30. It asks:" title="Surf ₹10 or ₹20?" />
    </At>
    {/* The recording shows the app's own Paid stamp; draw ours only over the stills. */}
    {!hasFootage(cuts.b2Phone) && (
      <At from={57} to={62} name="Paid stamp" enter="none">
        <Stamp x={phone.x + 60} y={phone.y + 430} text="Paid" />
      </At>
    )}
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
