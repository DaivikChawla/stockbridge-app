"use client";

import { LoaderCircle, Play } from "lucide-react";
import { useTranslations } from "next-intl";

import { Button } from "@/components/ui/button";
import { BUSY } from "@/lib/agent";
import type { AgentCycleOut } from "@/lib/api/types";
import { useRunAgent } from "@/lib/queries";

/**
 * The one Run agent button (the route book). It waits while a cycle is open; progress arrives live. `primary` only
 * when running the agent is the next step (the "Start here" line decides); otherwise it is an outline button, so a
 * disabled "Waiting" never looks like the main action.
 */
export function RunAgent({
  routeId,
  latest,
  primary = true,
  again = false,
}: {
  routeId: string | null;
  latest?: AgentCycleOut;
  primary?: boolean;
  /** After a finished run: "Start a new run"; unless `primary`, a quiet link-style button, never the next step. */
  again?: boolean;
}) {
  const t = useTranslations("overview");
  const run = useRunAgent(routeId);
  const busy = latest && BUSY.has(latest.status) ? latest.status : null;
  const label =
    busy === "pending"
      ? t("agentQueued")
      : busy === "running"
        ? t("agentRunning")
        : busy
          ? t("agentWaiting")
          : again
            ? t("runAgentAgain")
            : t("runAgent");
  return (
    <div className="flex flex-col items-stretch gap-1 sm:items-end">
      <Button
        variant={busy ? "outline" : primary ? "default" : again ? "link" : "outline"}
        onClick={() => run.mutate()}
        disabled={!!busy || run.isPending || !routeId}
        aria-live="polite"
      >
        {busy === "running" || busy === "pending" || run.isPending ? (
          <LoaderCircle aria-hidden className="motion-safe:animate-spin" />
        ) : (
          <Play aria-hidden />
        )}
        {label}
      </Button>
      {run.isError ? (
        <p role="alert" className="rounded-small bg-error-container px-3 py-1 text-body-small text-on-error-container">
          {t("runFailed")}
        </p>
      ) : null}
    </div>
  );
}
