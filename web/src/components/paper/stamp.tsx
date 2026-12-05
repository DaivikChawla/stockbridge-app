"use client";

import { useAnimate, useReducedMotion } from "motion/react";
import { useTranslations } from "next-intl";
import { useEffect, useRef } from "react";

import { Tag } from "@/components/common/tag";
import type { Stamp } from "@/lib/agent";
import { cn } from "@/lib/utils";
import { paper, reducedMotionFade } from "@/styles/motion";

/** The tokens' standard curve, a strong ease-out: the mark lands fast and settles (Emil review, p28). */
const EASE_OUT = reducedMotionFade.ease;

/** Ink per stamp (design v2 rubber stamps): green yes, ink only/waiting, red refused, soft ink for the rest. */
const INK: Record<Stamp["kind"], string> = {
  yes: "text-success border-success",
  only: "text-on-surface border-on-surface",
  waiting: "text-on-surface border-on-surface",
  refused: "text-error border-error",
  no_answer: "text-on-surface-variant border-on-surface-variant",
  withdrawn: "text-on-surface-variant border-on-surface-variant",
  carried: "text-success border-success",
};

/** The words a stamp prints; also its accessible name. */
export function useStampWord() {
  const t = useTranslations("paper.stamp");
  return (s: Stamp) => (s.kind === "only" ? (s.qty != null ? t("only", { qty: s.qty }) : t("onlySome")) : t(s.kind));
}

/**
 * The rubber stamp. Uppercase in Anek wide (the only capitals in the system), rotated −14°. It lands
 * (scale 1.8 → 0.94 → 1) only when its answer changes while it is on screen; first paint and reduced motion show
 * it in place. A simulated answer carries a "Simulated" tag under the stamp.
 */
export function RubberStamp({ stamp, size = "md", className }: { stamp: Stamp; size?: "sm" | "md"; className?: string }) {
  const word = useStampWord()(stamp);
  const tc = useTranslations("common");
  const reduce = useReducedMotion();
  const [scope, animate] = useAnimate<HTMLSpanElement>();
  const shown = useRef(`${stamp.kind}:${stamp.qty ?? ""}`);

  useEffect(() => {
    const now = `${stamp.kind}:${stamp.qty ?? ""}`;
    if (now === shown.current) return;
    shown.current = now;
    if (reduce || !scope.current) return;
    void animate(
      scope.current,
      { scale: [paper.stamp.fromScale, paper.stamp.overshootScale, 1], opacity: [0, 1, 1] },
      { duration: paper.stamp.durationMs / 1000, times: [0, 0.7, 1], ease: EASE_OUT },
    );
  }, [stamp.kind, stamp.qty, reduce, animate, scope]);

  return (
    <span className={cn("inline-flex flex-col items-center gap-1", className)}>
      <span
        ref={scope}
        role="img"
        aria-label={word}
        style={{ rotate: `${paper.stamp.rotateDeg}deg` }}
        className={cn(
          "inline-flex items-center rounded-badge border-2 font-wide leading-none font-extrabold whitespace-nowrap uppercase",
          size === "sm" ? "px-2 py-1 text-title-small" : "px-3 py-1.5 text-title-large",
          INK[stamp.kind],
        )}
      >
        <span
          aria-hidden
          className={cn(
            "rounded-extra-small px-1.5 py-0.5",
            stamp.kind === "waiting" || stamp.kind === "withdrawn" ? "border border-dashed border-current" : "",
          )}
        >
          {word}
        </span>
      </span>
      {stamp.simulated ? <Tag className="border-dashed">{tc("simulated")}</Tag> : null}
    </span>
  );
}
