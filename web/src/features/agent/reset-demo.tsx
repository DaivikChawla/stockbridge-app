"use client";

import { LoaderCircle, RotateCcw } from "lucide-react";
import { useTranslations } from "next-intl";
import { useState } from "react";

import { Tag } from "@/components/common/tag";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from "@/components/ui/dialog";
import { ApiError } from "@/lib/api/client";
import { useResetDemo } from "@/lib/queries";

/**
 * Demo mode only: "Start the demo again" (p49). Puts the synthetic demo route back to its start for everyone on the
 * demo, after an in-page confirm. Tagged Simulated like every demo control (ADR-042). `primary` when starting again
 * is the suggested next step (a finished run).
 */
export function ResetDemo({ primary = false }: { primary?: boolean }) {
  const t = useTranslations("book");
  const tc = useTranslations("common");
  const reset = useResetDemo();
  const [open, setOpen] = useState(false);
  const status = reset.error instanceof ApiError ? reset.error.status : null;
  const off = status === 404 || status === 403;
  const wait = status === 429;

  const onOpenChange = (next: boolean) => {
    if (!next && reset.isPending) return; // the reset is going in: keep its progress on screen
    setOpen(next);
    if (!next) reset.reset();
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogTrigger asChild>
        <Button variant={primary ? "default" : "outline"}>
          <RotateCcw aria-hidden />
          {t("resetDemo")}
          <Tag className={primary ? "border-dashed border-on-primary/60 bg-transparent text-on-primary" : "border-dashed"}>
            {tc("simulated")}
          </Tag>
        </Button>
      </DialogTrigger>
      <DialogContent className="rounded-card border-outline-variant bg-card">
        <DialogHeader>
          <DialogTitle className="text-headline-small text-on-surface">{t("resetTitle")}</DialogTitle>
          <DialogDescription className="text-body-large text-on-surface-variant">{t("resetBody")}</DialogDescription>
        </DialogHeader>
        {reset.isError ? (
          <p role="alert" className="rounded-small bg-error-container px-3 py-2 text-body-medium text-on-error-container">
            {off ? t("resetOff") : wait ? t("resetWait") : t("resetFailed")}
          </p>
        ) : null}
        <DialogFooter>
          <DialogClose asChild>
            <Button variant="outline" disabled={reset.isPending}>
              {t("resetCancel")}
            </Button>
          </DialogClose>
          <Button
            disabled={reset.isPending}
            onClick={() =>
              reset.mutate(undefined, {
                onSuccess: () => setOpen(false),
              })
            }
          >
            {reset.isPending ? <LoaderCircle aria-hidden className="motion-safe:animate-spin" /> : <RotateCcw aria-hidden />}
            {reset.isPending ? t("resetBusy") : t("resetConfirm")}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
