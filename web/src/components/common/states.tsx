import { Ban, CircleCheck, CircleX, Clock, Package, TrendingDown, type LucideIcon } from "lucide-react";

import type { LotState } from "@/lib/twin";

/**
 * One visual per state, shared by the map, the grid and the drawer: an icon, a word and a container colour
 * (DESIGN.md "Colour roles"). Colour never carries meaning alone.
 */
export const STATE_STYLE: Record<LotState, { icon: LucideIcon; container: string; ink: string; pin: string }> = {
  wont_sell: {
    icon: Clock,
    container: "bg-warning-container text-on-warning-container",
    ink: "text-warning",
    pin: "bg-warning text-on-warning",
  },
  claim: {
    icon: Ban,
    container: "bg-info-container text-on-info-container",
    ink: "text-info",
    pin: "bg-info text-on-info",
  },
  expired: {
    icon: CircleX,
    container: "bg-error-container text-on-error-container",
    ink: "text-error",
    pin: "bg-error text-on-error",
  },
  running_out: {
    icon: TrendingDown,
    container: "bg-error-container text-on-error-container",
    ink: "text-error",
    pin: "bg-error text-on-error",
  },
  ok: {
    icon: CircleCheck,
    container: "bg-surface-container-lowest text-on-surface",
    ink: "text-success",
    pin: "bg-surface-container-lowest text-success border-2 border-success",
  },
  stock: {
    icon: Package,
    container: "bg-surface-container-lowest text-on-surface",
    ink: "text-on-surface-variant",
    pin: "bg-surface-container-lowest text-on-surface-variant border-2 border-outline",
  },
};

/** Map and legend order: the states a shop's pin can take. */
export const PIN_STATES: LotState[] = ["wont_sell", "claim", "running_out", "ok"];
