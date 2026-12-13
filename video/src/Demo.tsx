// The 3-minute demo video: paper page, the six beats, burned-in captions and the optional voice.
import { Audio } from "@remotion/media";
import React from "react";
import { Sequence, useVideoConfig } from "remotion";
import { CaptionBand } from "./components/captions";
import { LedgerPage } from "./components/paper";
import { voiceSrc } from "./media";
import { Agent } from "./scenes/Agent";
import { Close } from "./scenes/Close";
import { Counter } from "./scenes/Counter";
import { Evals } from "./scenes/Evals";
import { Problem } from "./scenes/Problem";
import { Title } from "./scenes/Title";
import { Van } from "./scenes/Van";
import { DURATION_FRAMES, voiceBeatStarts } from "./timeline";

const Voice: React.FC = () => {
  const { fps } = useVideoConfig();
  const whole = voiceSrc("voiceover");
  if (whole) return <Audio src={whole} />;
  return (
    <>
      {voiceBeatStarts.map((start, i) => {
        const src = voiceSrc(`beat${i + 1}`);
        // Runs to the end of the video, so a take that runs long is never cut off mid-word.
        return src ? (
          <Sequence key={src} from={Math.round(start * fps)} durationInFrames={DURATION_FRAMES - Math.round(start * fps)} name={`Voice beat ${i + 1}`} premountFor={fps}>
            <Audio src={src} />
          </Sequence>
        ) : null;
      })}
    </>
  );
};

export const Demo: React.FC = () => (
  <LedgerPage>
    <Problem />
    <Counter />
    <Agent />
    <Van />
    <Evals />
    <Close />
    <Title />
    <CaptionBand />
    <Voice />
  </LedgerPage>
);
