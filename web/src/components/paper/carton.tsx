"use client";

import { AnimatePresence, motion, useReducedMotion } from "motion/react";
import type { ReactNode } from "react";

import { cn } from "@/lib/utils";
import { dashboardSprings, paper } from "@/styles/motion";

/** Die-cut flap above or below a panel: a trapezoid of the same kraft. */
const FLAP = { clipPath: "polygon(8% 0, 92% 0, 100% 100%, 0 100%)" } as const;
const FLAP_DOWN = { clipPath: "polygon(0 0, 100% 0, 92% 100%, 8% 100%)" } as const;
/** The corrugated edge: the flute of the board, seen where the carton is cut. */
const FLUTE = {
  backgroundImage: "repeating-linear-gradient(180deg, var(--sb-kraft-score) 0 2px, transparent 2px 6px)",
} as const;

export type CartonPanel = { id: string; node: ReactNode };

/**
 * The carton unfold (design v2, the dashboard's hero): kraft card with score lines and a corrugated edge. Opening a
 * lot unfolds its panels from the centre fold in a short stagger on a spring with a firm stop; a panel added by a
 * re-plan folds in where it belongs (layout). Reduced motion: the panels are already open.
 *
 * The carton is a printed object, so it keeps its light print in the dark theme (class "light" re-scopes tokens).
 */
export function Carton({ unfoldKey, panels, label }: { unfoldKey: string; panels: CartonPanel[]; label: string }) {
  const reduce = useReducedMotion();
  const u = paper.unfold;
  return (
    <div className="light relative" role="group" aria-label={label}>
      <div className="flex">
        <div aria-hidden className="hidden w-3 shrink-0 self-stretch rounded-l-small bg-kraft sm:block" style={FLUTE} />
        <ol key={unfoldKey} className="grid min-w-0 flex-1 grid-cols-2 gap-y-6 [perspective:1200px] sm:flex sm:gap-y-0">
          <AnimatePresence initial={!reduce}>
            {panels.map((p, i) => (
              <motion.li
                key={p.id}
                layout={!reduce}
                className="relative flex min-w-0 flex-1 flex-col text-on-surface sm:min-w-36"
                style={{ transformOrigin: i < panels.length / 2 ? "right center" : "left center" }}
                initial={reduce ? false : { rotateY: i < panels.length / 2 ? 90 : -90, opacity: 0 }}
                animate={{ rotateY: 0, opacity: 1 }}
                transition={
                  reduce
                    ? { duration: 0 }
                    : {
                        ...dashboardSprings.spatialSlow,
                        delay: (Math.abs(i - (panels.length - 1) / 2) * u.panelStaggerMs) / 1000,
                      }
                }
              >
                <div aria-hidden className="mx-1 h-4 bg-kraft" style={FLAP} />
                <div
                  className={cn(
                    "flex flex-1 flex-col gap-1 border-y border-kraft-score bg-kraft px-4 py-4",
                    i > 0 && "sm:border-l sm:border-l-kraft-score sm:[border-left-style:dashed]",
                  )}
                >
                  {p.node}
                </div>
                <div aria-hidden className="mx-1 h-4 bg-kraft" style={FLAP_DOWN} />
              </motion.li>
            ))}
          </AnimatePresence>
        </ol>
      </div>
    </div>
  );
}
