import { CalendarX, Check, FileText, Hourglass, type LucideIcon } from "lucide-react";
import { useTranslations } from "next-intl";

import { cn } from "@/lib/utils";

/** The four fates (design v2): every pack carries one, as a word, an icon and a colour. Never colour alone. */
export type Fate = "sells" | "close" | "expire" | "claim";

const STYLE: Record<Fate, { icon: LucideIcon; className: string }> = {
  sells: { icon: Check, className: "bg-fate-sells text-on-fate-sells" },
  close: { icon: Hourglass, className: "bg-fate-close text-on-fate-close" },
  expire: { icon: CalendarX, className: "bg-fate-expire text-on-fate-expire" },
  claim: { icon: FileText, className: "bg-fate-claim text-on-fate-claim" },
};

export function FateTag({ fate, className }: { fate: Fate; className?: string }) {
  const t = useTranslations("paper.fate");
  const { icon: Icon, className: tone } = STYLE[fate];
  return (
    <span className={cn("inline-flex items-center gap-1.5 rounded-chip px-2.5 py-1 text-label-large", tone, className)}>
      <Icon aria-hidden className="size-4" />
      {t(fate)}
    </span>
  );
}
