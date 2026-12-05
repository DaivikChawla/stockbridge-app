import { BookOpen, ClipboardCheck, Grid2x2, LayoutDashboard, NotebookPen, PackageX, type LucideIcon } from "lucide-react";

/** Pages in the sidebar. The route book first: it is where a judge watches the agent (prompt 28). */
export const NAV: {
  href: "/agent" | "/lots" | "/approvals" | "/daybook" | "/overview" | "/twin";
  key: "book" | "lots" | "approvals" | "daybook" | "overview" | "twin";
  icon: LucideIcon;
}[] = [
  { href: "/agent", key: "book", icon: BookOpen },
  { href: "/lots", key: "lots", icon: PackageX },
  { href: "/approvals", key: "approvals", icon: ClipboardCheck },
  { href: "/daybook", key: "daybook", icon: NotebookPen },
  { href: "/overview", key: "overview", icon: LayoutDashboard },
  { href: "/twin", key: "twin", icon: Grid2x2 },
];

/** Where a role lands after sign-in: the admin on the route book; the accountant (no trace) on the overview. */
export function homeFor(role: string | undefined): "/agent" | "/overview" {
  return role === "distributor_admin" ? "/agent" : "/overview";
}
