import type { ReactNode } from "react";

import { cn } from "@/lib/utils";

/**
 * The agent's red hand (design v2): Kalam in munim red, short notes only (12 words at most), never body text.
 * At least 24 px on the web, so munim red stays at or above its 19 px bold contrast floor.
 */
export function Hand({ children, className, as: As = "p" }: { children: ReactNode; className?: string; as?: "p" | "span" }) {
  return <As className={cn("font-hand text-headline-small text-munim", className)}>{children}</As>;
}
