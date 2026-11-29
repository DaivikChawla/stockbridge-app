import { useTranslations } from "next-intl";

import { cn } from "@/lib/utils";

/** The wordmark. The arch mark is drawn in currentColor so it follows the brand token in both themes. */
export function Brand({ compact = false, className }: { compact?: boolean; className?: string }) {
  const t = useTranslations("common");
  return (
    <span className={cn("inline-flex items-center gap-2 text-brand", className)}>
      <svg aria-hidden viewBox="0 0 24 24" className="size-7 shrink-0" fill="none" stroke="currentColor" strokeWidth="2.5">
        <path d="M4 21V11a8 8 0 0 1 16 0v10" />
        <path d="M9 21v-8a3 3 0 0 1 6 0v8" />
      </svg>
      <span className={cn("text-title-large font-semibold tracking-tight", compact && "sr-only")}>{t("brand")}</span>
    </span>
  );
}
