import type { ReactNode } from "react";

/** A ledger page's heading: the title in Anek wide, one line under it, and the page's one action. */
export function PageHead({ title, subtitle, action }: { title: ReactNode; subtitle?: ReactNode; action?: ReactNode }) {
  return (
    <header className="flex flex-wrap items-end justify-between gap-4 border-b border-outline-variant bg-background pt-2 pb-5">
      <div className="min-w-0">
        <h1 className="text-headline-large text-on-surface">{title}</h1>
        {subtitle ? (
          <div className="mt-1 flex flex-wrap items-center gap-2 text-body-large text-on-surface-variant">{subtitle}</div>
        ) : null}
      </div>
      {action}
    </header>
  );
}
