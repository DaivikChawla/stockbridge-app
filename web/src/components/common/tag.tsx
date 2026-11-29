import { FlaskConical, type LucideIcon } from "lucide-react";
import { useTranslations } from "next-intl";
import type { ReactNode } from "react";

import { cn } from "@/lib/utils";

/** Icon + word on a container (the shared tag from the phone apps). Not decoration: it always says something. */
export function Tag({ icon: Icon, children, className }: { icon?: LucideIcon; children: ReactNode; className?: string }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 rounded-badge border border-outline-variant bg-surface-container-low px-2 py-0.5 text-label-medium text-on-surface-variant",
        className,
      )}
    >
      {Icon ? <Icon aria-hidden className="size-3.5" /> : null}
      {children}
    </span>
  );
}

/** "Synthetic": every number from the seed route says so (AGENTS.md §5). */
export function SyntheticTag() {
  const t = useTranslations("common");
  return <Tag icon={FlaskConical}>{t("synthetic")}</Tag>;
}
