"use client";

import { CloudOff, Inbox, RotateCw, type LucideIcon } from "lucide-react";
import { useTranslations } from "next-intl";
import type { ReactNode } from "react";

import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

/** Error: what happened and one way out. Never a dead end. */
export function ErrorState({ onRetry, className }: { onRetry?: () => void; className?: string }) {
  const t = useTranslations("common");
  return (
    <div role="alert" className={cn("flex flex-col items-start gap-3 p-6", className)}>
      <CloudOff aria-hidden className="size-6 text-error" />
      <div>
        <p className="text-title-medium text-on-surface">{t("errorTitle")}</p>
        <p className="mt-1 max-w-prose text-body-medium text-on-surface-variant">{t("errorBody")}</p>
      </div>
      {onRetry ? (
        <Button variant="outline" onClick={onRetry}>
          <RotateCw aria-hidden />
          {t("tryAgain")}
        </Button>
      ) : null}
    </div>
  );
}

export function EmptyState({ title, body, icon: Icon = Inbox, action }: { title: string; body?: string; icon?: LucideIcon; action?: ReactNode }) {
  return (
    <div className="flex flex-col items-start gap-3 p-6">
      <Icon aria-hidden className="size-6 text-on-surface-variant" />
      <div>
        <p className="text-title-medium text-on-surface">{title}</p>
        {body ? <p className="mt-1 max-w-prose text-body-medium text-on-surface-variant">{body}</p> : null}
      </div>
      {action}
    </div>
  );
}
