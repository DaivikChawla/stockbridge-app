import {
  BookOpen,
  ClipboardCheck,
  FileText,
  FlaskConical,
  Grid2x2,
  LayoutDashboard,
  NotebookPen,
  PackageX,
  Scale,
  Settings,
  Truck,
  type LucideIcon,
} from "lucide-react";

/**
 * Pages in the sidebar. The route book first: it is where a judge watches the agent (prompt 28). Four main pages,
 * as on the design v2 board; documents, what-if, evals (prompt 29), the overview and the route twin sit under "More"
 * so the sidebar stays uncluttered. The delivery view (p30)
 * joins them.
 */
export const NAV: {
  href: "/agent" | "/lots" | "/approvals" | "/daybook" | "/delivery" | "/documents" | "/whatif" | "/evals" | "/overview" | "/twin";
  key: "book" | "lots" | "approvals" | "daybook" | "delivery" | "documents" | "whatif" | "evals" | "overview" | "twin";
  icon: LucideIcon;
  more?: true;
}[] = [
  { href: "/agent", key: "book", icon: BookOpen },
  { href: "/lots", key: "lots", icon: PackageX },
  { href: "/approvals", key: "approvals", icon: ClipboardCheck },
  { href: "/daybook", key: "daybook", icon: NotebookPen },
  { href: "/delivery", key: "delivery", icon: Truck, more: true },
  { href: "/documents", key: "documents", icon: FileText, more: true },
  { href: "/whatif", key: "whatif", icon: Scale, more: true },
  { href: "/evals", key: "evals", icon: FlaskConical, more: true },
  { href: "/overview", key: "overview", icon: LayoutDashboard, more: true },
  { href: "/twin", key: "twin", icon: Grid2x2, more: true },
];

/** Settings lives behind the gear menu and the command palette, not the sidebar, so the sidebar stays short. */
export const SETTINGS = { href: "/settings", key: "settings", icon: Settings } as const;

export const MAIN_NAV = NAV.filter((n) => !n.more);
export const MORE_NAV = NAV.filter((n) => n.more);

/** Where a role lands after sign-in: the admin on the route book; the accountant on the drafts they approve. */
export function homeFor(role: string | undefined): "/agent" | "/documents" | "/overview" {
  return role === "distributor_admin" ? "/agent" : role === "accountant" ? "/documents" : "/overview";
}
