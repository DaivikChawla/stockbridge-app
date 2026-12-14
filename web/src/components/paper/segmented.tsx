"use client";

import { cn } from "@/lib/utils";

/**
 * A segmented filter: joined rectangles, one chosen (never a row of pills). Radio semantics, so arrow keys and
 * screen readers treat it as one choice.
 */
export function Segmented<T extends string>({
  label,
  value,
  options,
  onChange,
}: {
  label: string;
  value: T;
  options: { value: T; label: string; count?: number }[];
  onChange: (v: T) => void;
}) {
  return (
    // On a narrow screen the label sits above and the row scrolls sideways (with a thin, visible scrollbar, so the
    // cut-off last option reads as "more this way", p49) instead of wrapping into a box of uneven rows.
    <div role="radiogroup" aria-label={label} className="flex min-w-0 flex-col items-start gap-2 sm:flex-row sm:items-center sm:gap-3">
      <span aria-hidden className="shrink-0 text-title-small text-on-surface-variant">
        {label}
      </span>
      <div className="-my-1 max-w-full min-w-0 overflow-x-auto py-1 [scrollbar-width:thin] sm:[scrollbar-width:none]">
        <div className="inline-flex overflow-hidden rounded-button border border-outline">
        {options.map((o, i) => {
          const on = o.value === value;
          return (
            <button
              key={o.value}
              type="button"
              role="radio"
              aria-checked={on}
              tabIndex={on ? 0 : -1}
              onClick={() => onChange(o.value)}
              onKeyDown={(e) => {
                const step = e.key === "ArrowRight" ? 1 : e.key === "ArrowLeft" ? -1 : 0;
                if (!step) return;
                e.preventDefault();
                const next = options[(i + step + options.length) % options.length];
                onChange(next.value);
                const target = e.currentTarget.parentElement?.children[(i + step + options.length) % options.length] as HTMLElement | undefined;
                target?.focus();
                target?.scrollIntoView({ block: "nearest", inline: "nearest" });
              }}
              className={cn(
                "inline-flex h-touch-target shrink-0 items-center gap-2 px-4 text-label-large whitespace-nowrap outline-none transition-colors duration-(--sb-duration-short) focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset",
                i > 0 && "border-l border-outline",
                on ? "bg-primary text-on-primary focus-visible:ring-on-primary" : "text-on-surface hover:bg-on-surface/8",
              )}
            >
              {o.label}
              {o.count != null ? <span className="tabular-figures opacity-80">{o.count}</span> : null}
            </button>
          );
        })}
        </div>
      </div>
    </div>
  );
}
