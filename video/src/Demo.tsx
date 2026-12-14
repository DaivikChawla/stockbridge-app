// The 3-minute demo video: paper page, the six beats joined by a short dip through the paper, the chapter
// rail, burned-in captions and the optional voice.
import { Audio } from "@remotion/media";
import { linearTiming, TransitionSeries } from "@remotion/transitions";
import React from "react";
import { Sequence, useVideoConfig } from "remotion";
import { CaptionBand } from "./components/captions";
import { LedgerPage } from "./components/paper";
import { ChapterRail, TopLabel } from "./components/rail";
import { dip } from "./components/dip";
import { AbsoluteStart } from "./components/time";
import { motion } from "./design";
import { voiceSrc } from "./media";
import { Agent } from "./scenes/Agent";
import { Close } from "./scenes/Close";
import { Counter } from "./scenes/Counter";
import { Evals } from "./scenes/Evals";
import { Hook } from "./scenes/Hook";
import { Van } from "./scenes/Van";
import { beatOrder, beats, DURATION_FRAMES, FPS, labels, voiceBeatStarts, type BeatId } from "./timeline";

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

const scenes: Record<BeatId, React.FC> = { hook: Hook, counter: Counter, agent: Agent, van: Van, evals: Evals, close: Close };
const T = motion.beatTransition;

// Each beat but the last runs T frames past its end; the transition overlaps those frames with
// the next beat's first T, so every beat still starts exactly on its time and the total stays 3:00.
const Beats: React.FC = () => {
  const { fps } = useVideoConfig();
  return (
    <TransitionSeries name="Beats">
      {beatOrder.flatMap((id, i) => {
        const { start, end } = beats[id];
        const last = i === beatOrder.length - 1;
        const len = Math.round(end * FPS) - Math.round(start * FPS) + (last ? 0 : T);
        const Scene = scenes[id];
        const seq = (
          <TransitionSeries.Sequence key={id} durationInFrames={len} premountFor={fps} name={`Beat ${i + 1}: ${id}`}>
            <AbsoluteStart frame={Math.round(start * FPS)}>
              <Scene />
            </AbsoluteStart>
          </TransitionSeries.Sequence>
        );
        return last
          ? [seq]
          : [seq, <TransitionSeries.Transition key={`${id}-fade`} presentation={dip()} timing={linearTiming({ durationInFrames: T, easing: motion.fadeEase })} />];
      })}
    </TransitionSeries>
  );
};

export const Demo: React.FC = () => (
  <LedgerPage desk>
    <Beats />
    <ChapterRail />
    {labels.map((l) => (
      <TopLabel key={l.text} from={l.from} to={l.to} kind={l.kind} text={l.text} />
    ))}
    <CaptionBand />
    <Voice />
  </LedgerPage>
);
