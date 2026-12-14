// Kinetic type: a line builds word by word with the voice. Each word rises 16 px, fades in and sharpens
// from a 6 px blur over 14 frames; at rest it has no transform and no filter, so it is as sharp as any text.
import React from "react";
import { interpolate, useVideoConfig } from "remotion";
import { motion, signature } from "../design";
import { useFramesSince } from "./time";

/** 0 to 1 for one word that starts at absolute second `at` plus `delay` frames. */
const useWord = (at: number, delay: number) => {
  const since = useFramesSince(at) - delay;
  return interpolate(since, [0, signature.word.frames], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.countEase });
};

const Word: React.FC<{ at: number; delay: number; children: React.ReactNode; style?: React.CSSProperties }> = ({ at, delay, children, style }) => {
  const e = useWord(at, delay);
  const { rise, blur } = signature.word;
  return (
    <span
      style={{
        display: "inline-block",
        whiteSpace: "pre",
        opacity: e,
        translate: e < 1 ? `0px ${(1 - e) * rise}px` : undefined,
        filter: e < 1 ? `blur(${((1 - e) * blur).toFixed(2)}px)` : undefined,
        ...style,
      }}
    >
      {children}
    </span>
  );
};

/**
 * A line that builds word by word from `at` (absolute seconds). With `until`, the words are spread over the
 * voice window as the narrator says them (by length); otherwise they follow each other 3 frames apart.
 */
export const Words: React.FC<{ text: string; at: number; until?: number; style?: React.CSSProperties; wordStyle?: React.CSSProperties }> = ({ text, at, until, style, wordStyle }) => {
  const { fps } = useVideoConfig();
  const words = text.split(" ");
  const total = words.reduce((n, w) => n + w.length + 1, 0);
  let before = 0;
  return (
    <span style={style}>
      {words.map((w, i) => {
        const delay = until === undefined ? i * signature.word.stagger : Math.max(i * signature.word.stagger, Math.round(((before / total) * (until - at) * fps)));
        before += w.length + 1;
        return (
          <Word key={`${w}-${i}`} at={at} delay={delay} style={wordStyle}>
            {i < words.length - 1 ? `${w} ` : w}
          </Word>
        );
      })}
    </span>
  );
};
