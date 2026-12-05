"use client";

import { motion, useReducedMotion } from "motion/react";
import { useState } from "react";

import { cn } from "@/lib/utils";
import { paper, reducedMotionFade } from "@/styles/motion";

/** The tokens' standard curve, a strong ease-out: the mark lands fast and settles (Emil review, p28). */
const EASE_OUT = reducedMotionFade.ease;

/**
 * Strike and rewrite (design v2): a ledger correction. The old figure is struck in red and the new one is written
 * beside it in the agent's hand. When the figure changes while on screen the line draws, the new figure is written
 * and a haldi sweep fades behind it; otherwise (first paint, reduced motion) it is drawn at rest.
 */
export function StrikeRewrite({
  from,
  to,
  className,
  label,
  animate,
}: {
  from: number | string;
  to: number | string;
  className?: string;
  label: string;
  /** Set by a parent that saw the change happen (it mounts this only after the cut); otherwise a change of figure. */
  animate?: boolean;
}) {
  const reduce = useReducedMotion();
  const key = `${from}>${to}`;
  const [firstKey] = useState(key); // what was on screen at first paint: drawn at rest
  const live = !reduce && (animate ?? key !== firstKey);

  const s = paper.strike;
  return (
    <span className={cn("relative inline-flex items-baseline gap-1.5", className)} aria-label={label} role="img">
      {live ? (
        <motion.span
          key={`sweep-${key}`}
          aria-hidden
          className="absolute -inset-x-1 inset-y-0 rounded-extra-small bg-haldi"
          initial={{ opacity: 0.5 }}
          animate={{ opacity: 0 }}
          transition={{ duration: s.sweepMs / 1000, delay: (s.strikeMs + s.rewriteMs) / 1000 }}
        />
      ) : null}
      <span aria-hidden className="relative text-on-surface-variant">
        {from}
        <motion.span
          key={`line-${key}`}
          className="absolute inset-x-0 top-1/2 h-1 origin-left -translate-y-1/2 rounded-full bg-munim"
          initial={live ? { scaleX: 0 } : false}
          animate={{ scaleX: 1 }}
          transition={{ duration: s.strikeMs / 1000, ease: EASE_OUT }}
        />
      </span>
      <motion.span
        key={`new-${key}`}
        aria-hidden
        className="relative font-hand text-munim"
        initial={live ? { opacity: 0, y: -4 } : false}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: s.rewriteMs / 1000, delay: live ? s.strikeMs / 1000 : 0 }}
      >
        {to}
      </motion.span>
    </span>
  );
}
