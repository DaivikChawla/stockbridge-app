"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useTranslations } from "next-intl";

import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { cn } from "@/lib/utils";

import { Brand } from "./brand";
import { NAV } from "./nav";

/** Sidebar at 1280 px and up; a rail of icons from 768 px (DESIGN.md "Layout"). */
export function Sidebar() {
  const t = useTranslations("nav");
  const path = usePathname();
  return (
    <aside className="sticky top-0 hidden h-dvh shrink-0 flex-col border-r border-outline-variant bg-surface-container-low md:flex md:w-20 xl:w-64">
      <div className="flex h-20 items-center px-6 md:justify-center md:px-0 xl:justify-start xl:px-6">
        <Link href="/overview" className="rounded-small outline-none focus-visible:ring-2 focus-visible:ring-ring">
          <Brand compact className="xl:hidden" />
          <Brand className="hidden xl:inline-flex" />
        </Link>
      </div>
      <nav aria-label={t("label")} className="flex flex-col gap-1 px-3">
        {NAV.map(({ href, key, icon: Icon }) => {
          const active = path.startsWith(href);
          const link = (
            <Link
              href={href}
              aria-current={active ? "page" : undefined}
              className={cn(
                "flex h-touch-target items-center gap-3 rounded-full px-4 text-label-large text-on-surface-variant outline-none transition-colors duration-(--sb-duration-short) hover:bg-on-surface/8 focus-visible:ring-2 focus-visible:ring-ring md:justify-center md:px-0 xl:justify-start xl:px-4",
                active && "bg-secondary-container text-on-secondary-container hover:bg-secondary-container",
              )}
            >
              <Icon aria-hidden className="size-5 shrink-0" />
              <span className="md:sr-only xl:not-sr-only">{t(key)}</span>
            </Link>
          );
          return (
            <Tooltip key={href}>
              <TooltipTrigger asChild>{link}</TooltipTrigger>
              <TooltipContent side="right" className="xl:hidden">
                {t(key)}
              </TooltipContent>
            </Tooltip>
          );
        })}
      </nav>
    </aside>
  );
}
