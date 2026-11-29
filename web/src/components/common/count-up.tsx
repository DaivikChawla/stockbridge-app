"use client";

import { animate, useReducedMotion } from "motion/react";
import { useEffect, useRef } from "react";

import { dashboardSprings } from "@/styles/motion";

/**
 * A number that counts to its new value when it changes (DESIGN.md motion table: effects spring, never overshoots).
 * First render shows the value as is; reduced motion swaps instantly.
 */
export function CountUp({ value, format }: { value: number; format: (n: number) => string }) {
  const ref = useRef<HTMLSpanElement>(null);
  const shown = useRef(value);
  const reduce = useReducedMotion();

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const from = shown.current;
    if (from === value || reduce) {
      shown.current = value;
      el.textContent = format(value);
      return;
    }
    const controls = animate(from, value, {
      ...dashboardSprings.effectsSlow,
      onUpdate: (n) => {
        shown.current = n;
        el.textContent = format(Math.round(n));
      },
    });
    return () => controls.stop();
  }, [value, format, reduce]);

  return (
    <span ref={ref} className="tabular-figures">
      {format(value)}
    </span>
  );
}
