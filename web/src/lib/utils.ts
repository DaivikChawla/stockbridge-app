import { clsx, type ClassValue } from "clsx";
import { extendTailwindMerge } from "tailwind-merge";

/**
 * tailwind-merge must know our type-scale and radius tokens (tokens.css), or it treats `text-body-small` and
 * `text-on-surface` as the same group and drops one.
 */
const twMerge = extendTailwindMerge({
  extend: {
    classGroups: {
      "font-size": [
        {
          text: [
            ...["display", "headline", "title", "body", "label"].flatMap((r) =>
              ["large", "medium", "small"].map((s) => `${r}-${s}`),
            ),
          ],
        },
      ],
      rounded: [
        {
          rounded: [
            "extra-small",
            "small",
            "medium",
            "large",
            "large-increased",
            "extra-large",
            "extra-large-increased",
            "extra-extra-large",
            "card",
            "button",
            "chip",
            "field",
            "sheet",
            "dialog",
            "table",
            "badge",
          ],
        },
      ],
    },
  },
});

/** Merge Tailwind classes (shadcn convention). */
export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}
