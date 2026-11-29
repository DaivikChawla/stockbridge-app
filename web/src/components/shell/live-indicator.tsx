"use client";

import { CirclePause, LoaderCircle, Radio } from "lucide-react";
import { useTranslations } from "next-intl";

import { liveStore } from "@/lib/live/use-route-live";
import { cn } from "@/lib/utils";

/** Live · Connecting · Reconnecting · Paused, as icon + word. No looping animation at rest (DESIGN.md motion). */
export function LiveIndicator({ className }: { className?: string }) {
  const t = useTranslations("live");
  const { status } = liveStore.use();
  const Icon = status === "live" ? Radio : status === "paused" ? CirclePause : LoaderCircle;
  return (
    <span
      role="status"
      aria-live="polite"
      className={cn(
        "inline-flex h-8 items-center gap-1.5 rounded-badge px-2 text-label-large",
        status === "live" && "text-success",
        status === "paused" && "bg-error-container text-on-error-container",
        (status === "connecting" || status === "reconnecting") && "text-on-surface-variant",
        className,
      )}
    >
      <Icon aria-hidden className={cn("size-4", status !== "live" && status !== "paused" && "motion-safe:animate-spin")} />
      {t(status)}
    </span>
  );
}
