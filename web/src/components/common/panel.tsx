import type { ReactNode } from "react";

import { cn } from "@/lib/utils";

/** A ruled ledger panel: lowest surface with an outline-variant hairline, no shadow (DESIGN.md "A ledger"). */
export function Panel({ className, children, ...rest }: { className?: string; children: ReactNode } & React.HTMLAttributes<HTMLElement>) {
  return (
    <section
      className={cn("rounded-card border border-outline-variant bg-surface-container-lowest", className)}
      {...rest}
    >
      {children}
    </section>
  );
}

export function PanelHeader({ title, subtitle, action, id }: { title: ReactNode; subtitle?: ReactNode; action?: ReactNode; id?: string }) {
  return (
    <header className="flex items-start justify-between gap-4 px-5 pt-4 pb-3">
      <div className="min-w-0">
        <h2 id={id} className="text-title-large text-on-surface">
          {title}
        </h2>
        {subtitle ? <p className="mt-0.5 text-body-medium text-on-surface-variant">{subtitle}</p> : null}
      </div>
      {action}
    </header>
  );
}
