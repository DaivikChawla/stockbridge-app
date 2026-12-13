import React from "react";
import { Composition } from "remotion";
import { Demo } from "./Demo";
import "./fonts";
import { DURATION_FRAMES, FPS } from "./timeline";
import { layout } from "./tokens";

export const RemotionRoot: React.FC = () => (
  <Composition id="StockbridgeDemo" component={Demo} durationInFrames={DURATION_FRAMES} fps={FPS} width={layout.width} height={layout.height} />
);
