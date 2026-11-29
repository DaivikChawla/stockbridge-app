import { Grid2x2, LayoutDashboard, type LucideIcon } from "lucide-react";

/** Pages in the sidebar. Later prompts add theirs here (at-risk lots, agent run, approvals, …). */
export const NAV: { href: "/overview" | "/twin"; key: "overview" | "twin"; icon: LucideIcon }[] = [
  { href: "/overview", key: "overview", icon: LayoutDashboard },
  { href: "/twin", key: "twin", icon: Grid2x2 },
];
