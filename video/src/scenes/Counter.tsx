// 0:20 to 1:05. Beat 2, the sale at the counter on the S24 (staged by the team).
import React from "react";
import { FootageSlot, hasFootage, phoneRect } from "../components/footage";
import { Callout, Hand, Stamp, Tag } from "../components/paper";
import { At } from "../components/time";
import { cuts } from "../timeline";
import { layout } from "../tokens";

const camera = { x: layout.left, y: 110, w: 960, h: 540 };
const phone = phoneRect(1230, 96, 750);
const below = { x: layout.left, y: 680, w: 960 };

export const Counter: React.FC = () => (
  <>
    <At from={20} to={65} name="Staged tag">
      <Tag kind="Staged" text="Staged: team members play the customer and the owner" style={{ position: "absolute", left: layout.left, top: 40 }} />
    </At>
    <FootageSlot cut={cuts.b2CounterA} rect={camera} fade={0} />
    <FootageSlot cut={cuts.b2CounterB} rect={camera} fade={0} />
    <FootageSlot cut={cuts.b2PhoneA} rect={phone} fade={0} />
    <FootageSlot cut={cuts.b2Shade} rect={phone} fade={0} />
    <FootageSlot cut={cuts.b2PhoneB} rect={phone} fade={0} />

    <At from={21} to={27.6} name="Consent">
      <Callout {...below}>Listening only after the customer says yes</Callout>
    </At>
    <At from={28.2} to={34.8} name="Heard">
      <Callout {...below}>Heard: Parle-G × 3, Surf Excel × 1</Callout>
    </At>
    {hasFootage(cuts.b2Shade) ? (
      <At from={36} to={41} name="Real UPI notification">
        <Callout {...below}>Real UPI notification</Callout>
      </At>
    ) : null}
    <At from={41.2} to={47} name="Saved 50">
      <Callout {...below}>Saved ₹50: 3 × Parle-G ₹10 + Surf Excel ₹20</Callout>
    </At>
    <At from={52.2} to={57} name="Surf 10 or 20">
      <Callout {...below}>Surf ₹10 or ₹20?</Callout>
    </At>
    <At from={57} to={62} name="Paid stamp" fade={4}>
      <Stamp x={phone.x + 40} y={phone.y + 420} text="Paid" />
    </At>
    <At from={57.3} to={62} name="Saved 30">
      <Callout x={below.x} y={below.y} w={330}>
        Saved ₹30
      </Callout>
    </At>
    <At from={58} to={62} name="It asks">
      <Hand x={560} y={700} w={600} fontSize={60}>
        It asks; it never guesses.
      </Hand>
    </At>
    <At from={62.2} to={65} name="Mic off">
      <Callout x={below.x} y={below.y} w={330}>
        Mic off
      </Callout>
    </At>
  </>
);
