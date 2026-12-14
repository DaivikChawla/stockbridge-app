// 0:20 to 1:05. Beat 2, the sale at the counter: one S24 screen recording (F02, staged by the team).
import React from "react";
import { FootageSlot, hasFootage, phoneRect } from "../components/footage";
import { Callout, Hand, Stamp, Tag } from "../components/paper";
import { At } from "../components/time";
import { cuts } from "../timeline";
import { layout } from "../tokens";

// The phone is the whole picture now: as tall as the stage allows, with the chits in a column beside it.
const phone = phoneRect(400, 100, 750);
const COL = phone.x + phone.w + 130;
const side = { x: COL, y: 300, w: layout.width - layout.right - COL };

export const Counter: React.FC = () => (
  <>
    <At from={20} to={65} name="Staged tag">
      <Tag kind="Staged" text="Staged: team members play the customer and the owner" style={{ position: "absolute", left: layout.left, top: 40 }} />
    </At>
    <FootageSlot cut={cuts.b2Phone} rect={phone} />

    <At from={21} to={27.6} name="Consent">
      <Callout {...side}>Turned on by the owner, with consent</Callout>
    </At>
    <At from={28.2} to={34.8} name="Heard">
      <Callout {...side}>Heard: Parle-G × 3, Surf Excel × 1</Callout>
    </At>
    {hasFootage(cuts.b2Phone) ? (
      <At from={36} to={41} name="Real UPI notification">
        <Callout {...side}>Real UPI notification</Callout>
      </At>
    ) : null}
    <At from={41.2} to={47} name="Saved 50">
      <Callout {...side}>Saved ₹50: 3 × Parle-G ₹10 + Surf Excel ₹20</Callout>
    </At>
    <At from={52.2} to={57} name="Surf 10 or 20">
      <Callout {...side}>Surf ₹10 or ₹20?</Callout>
    </At>
    <At from={57} to={62} name="Paid stamp" fade={4}>
      <Stamp x={phone.x + 40} y={phone.y + 420} text="Paid" />
    </At>
    <At from={57.3} to={62} name="Saved 30">
      <Callout x={side.x} y={side.y} w={330}>
        Saved ₹30
      </Callout>
    </At>
    <At from={58} to={62} name="It asks">
      <Hand x={side.x} y={side.y + 170} w={side.w} fontSize={60}>
        It asks; it never guesses.
      </Hand>
    </At>
    <At from={62.2} to={65} name="Mic off">
      <Callout x={side.x} y={side.y} w={330}>
        Mic off
      </Callout>
    </At>
  </>
);
