// 1:55 to 2:25. Beat 4, drafts for the accountant and the van's route changing live.
import React from "react";
import { FootageSlot, phoneRect } from "../components/footage";
import { Callout } from "../components/paper";
import { At } from "../components/time";
import { cuts } from "../timeline";
import { layout } from "../tokens";

const browser = { x: layout.left, y: 100, w: 1180, h: 740 };
const phone = phoneRect(560, 96, 750);
const side = { x: 980, w: 760 };

export const Van: React.FC = () => (
  <>
    <FootageSlot cut={cuts.b4Docs} rect={browser} fade={0} />
    <At from={115.6} to={123} name="Drafts">
      <Callout x={1380} y={140} w={420}>
        Drafts for the accountant
      </Callout>
    </At>
    <FootageSlot cut={cuts.b4Route} rect={phone} fade={0} />
    <At from={123.6} to={132} name="Route changed">
      <Callout x={side.x} y={200} w={side.w}>
        Route changed: what changed is spelled out
      </Callout>
    </At>
    <FootageSlot cut={cuts.b4Count} rect={phone} fade={0} />
    <At from={132.5} to={140} name="Driver counts">
      <Callout x={side.x} y={200} w={side.w}>
        Driver counts 3, 3, 3
      </Callout>
    </At>
    <At from={136.5} to={140} name="Owner confirms">
      <Callout x={side.x} y={360} w={side.w}>
        Owner confirms
      </Callout>
    </At>
    <FootageSlot cut={cuts.b4Twin} rect={browser} />
    <At from={140.5} to={145} name="Picked up">
      <Callout x={1380} y={140} w={420}>
        Picked up
      </Callout>
    </At>
  </>
);
