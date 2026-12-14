// Burned-in captions: a lower-third subtitle, ink on a paper band at 92%, centred in the safe
// area. The band stays up across chunks that follow each other closely; only the words change.
import React from "react";
import { interpolate, interpolateColors } from "remotion";
import { captions, type Caption } from "../captions";
import { colour, grid, leading, motion, type } from "../design";
import { FINAL_CARD_AT } from "../timeline";
import { font, radius, space, withAlpha } from "../tokens";
import { useSeconds } from "./time";

/** Gaps shorter than this keep the band (and the last words) on screen. */
const HOLD_MS = 600;
const FADE_MS = (motion.dissolveFrames / 30) * 1000;

const shownAt = (ms: number): { c: Caption; opacity: number } | null => {
  const i = captions.findIndex((c) => ms < c.endMs);
  if (i < 0) return null;
  const c = captions[i];
  const prev = captions[i - 1];
  if (ms >= c.startMs) {
    const freshStart = !prev || c.startMs - prev.endMs >= HOLD_MS;
    const next = captions[i + 1];
    const freshEnd = !next || next.startMs - c.endMs >= HOLD_MS;
    const fadeIn = freshStart ? interpolate(ms - c.startMs, [0, FADE_MS], [0, 1], { extrapolateRight: "clamp" }) : 1;
    const fadeOut = freshEnd ? interpolate(c.endMs - ms, [0, FADE_MS], [0, 1], { extrapolateRight: "clamp" }) : 1;
    return { c, opacity: Math.min(fadeIn, fadeOut) };
  }
  // In a short gap: hold the previous words.
  if (prev && c.startMs - prev.endMs < HOLD_MS) return { c: prev, opacity: 1 };
  return null;
};

export const CaptionBand: React.FC = () => {
  const seconds = useSeconds();
  const shown = shownAt(seconds * 1000);
  // On the closing carbon-sheet card the band turns dark with it.
  const dark = interpolate(seconds, [FINAL_CARD_AT, FINAL_CARD_AT + 0.4], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });
  if (!shown) return null;
  const { c, opacity } = shown;
  return (
    <div style={{ position: "absolute", left: grid.marginX, right: grid.marginX, bottom: grid.height - grid.captionBottom, display: "flex", justifyContent: "center", opacity }}>
      <div
        style={{
          maxWidth: 980,
          padding: `${space.s}px ${space.xl}px`,
          background: interpolateColors(dark, [0, 1], [withAlpha(colour.ground, 0.92), withAlpha(colour.dark.paper, 0.92)]),
          borderRadius: radius.small,
          color: interpolateColors(dark, [0, 1], [colour.ink, colour.dark.ink]),
          fontFamily: font.body,
          fontSize: type.caption,
          fontWeight: font.weight.semibold,
          lineHeight: leading.caption,
          textAlign: "center",
          textWrap: "balance",
        }}
      >
        {c.kind === "customer" ? <span style={{ color: colour.quiet, fontWeight: font.weight.medium }}>Customer: </span> : null}
        {c.kind === "customer" ? `“${c.text}”` : c.text}
      </div>
      {c.gloss ? (
        <div style={{ position: "absolute", top: "100%", marginTop: space.xs, fontFamily: font.body, fontSize: type.label, color: colour.quiet, background: withAlpha(colour.ground, 0.92), padding: `0 ${space.s}px`, borderRadius: radius.small }}>
          {c.gloss}
        </div>
      ) : null}
    </div>
  );
};
