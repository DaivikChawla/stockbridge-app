import {
  BookOpen,
  Calculator,
  ClipboardCheck,
  FileText,
  FlaskConical,
  Grid2x2,
  LayoutDashboard,
  NotebookPen,
  PackageX,
  Scale,
  Settings,
  Tags,
  Truck,
  type LucideIcon,
} from "lucide-react";

/**
 * Pages in the sidebar. The main group follows the story a judge watches (task 33c, D10): the route book where the
 * agent runs, the overview that explains it at a glance, then approve, paperwork and the van. Every other page sits
 * under "More", so the sidebar stays short and nothing leaves it. Keep the "More" pages together: the phone menu
 * prints the "More" heading before the first of them.
 */
export const NAV: {
  href: "/agent" | "/lots" | "/approvals" | "/daybook" | "/delivery" | "/documents" | "/whatif" | "/evals" | "/savings" | "/scheme" | "/overview" | "/twin";
  key: "book" | "lots" | "approvals" | "daybook" | "delivery" | "documents" | "whatif" | "evals" | "savings" | "scheme" | "overview" | "twin";
  icon: LucideIcon;
  more?: true;
}[] = [
  { href: "/agent", key: "book", icon: BookOpen },
  { href: "/overview", key: "overview", icon: LayoutDashboard },
  { href: "/approvals", key: "approvals", icon: ClipboardCheck },
  { href: "/documents", key: "documents", icon: FileText },
  { href: "/delivery", key: "delivery", icon: Truck },
  { href: "/lots", key: "lots", icon: PackageX, more: true },
  { href: "/daybook", key: "daybook", icon: NotebookPen, more: true },
  { href: "/twin", key: "twin", icon: Grid2x2, more: true },
  { href: "/whatif", key: "whatif", icon: Scale, more: true },
  { href: "/evals", key: "evals", icon: FlaskConical, more: true },
  { href: "/savings", key: "savings", icon: Calculator, more: true },
  { href: "/scheme", key: "scheme", icon: Tags, more: true },
];

/** Settings lives behind the gear menu and the command palette, not the sidebar, so the sidebar stays short. */
export const SETTINGS = { href: "/settings", key: "settings", icon: Settings } as const;

export const MAIN_NAV = NAV.filter((n) => !n.more);
export const MORE_NAV = NAV.filter((n) => n.more);

/** Where a role lands after sign-in: the admin on the route book; the accountant on the drafts they approve. */
export function homeFor(role: string | undefined): "/agent" | "/documents" | "/overview" {
  return role === "distributor_admin" ? "/agent" : role === "accountant" ? "/documents" : "/overview";
}
