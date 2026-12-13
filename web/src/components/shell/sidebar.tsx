"use client";

import { ChevronDown, ChevronRight } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useTranslations } from "next-intl";
import { useState } from "react";

import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { sessionStore } from "@/lib/auth";
import { useRouteId } from "@/lib/queries";
import { cn } from "@/lib/utils";

import { Brand } from "./brand";
import { homeFor, MAIN_NAV, MORE_NAV, NAV } from "./nav";

/** Sidebar at 1280 px and up; a rail of icons from 768 px (DESIGN.md "Layout"). */
export function Sidebar() {
  const t = useTranslations("nav");
  const path = usePathname();
  const session = sessionStore.use();
  const role = session?.me.user.role;
  const routeId = useRouteId();
  const route = session?.me.routes.find((r) => r.id === routeId);
  const onMore = MORE_NAV.some((m) => path.startsWith(m.href));
  const [moreOpen, setMoreOpen] = useState(onMore);
  const showMore = moreOpen || onMore;
  return (
    // Opaque ledger-paper sidebar so horizontal page rules never collide with nav links; expanded rail stays at >=1280 px.
    <aside className="sticky top-0 hidden h-dvh shrink-0 flex-col bg-background md:flex md:w-20 xl:w-64">
      <div className="flex h-20 items-center px-6 md:justify-center md:px-0 xl:justify-start xl:px-6">
        <Link href={homeFor(role)} className="rounded-small outline-none focus-visible:ring-2 focus-visible:ring-ring">
          <Brand compact className="xl:hidden" />
          <Brand className="hidden xl:inline-flex" />
        </Link>
      </div>
      <nav aria-label={t("label")} className="flex flex-1 flex-col gap-1 overflow-y-auto px-3 pb-4">
        {MAIN_NAV.map((n) => (
          <NavItem key={n.href} item={n} />
        ))}
        <div className="mt-4 pb-1">
          <button
            type="button"
            onClick={() => setMoreOpen((o) => !o)}
            aria-expanded={showMore}
            className="flex h-10 w-full items-center gap-3 rounded-button px-4 text-label-large text-on-surface-variant outline-none transition-colors hover:bg-on-surface/8 focus-visible:ring-2 focus-visible:ring-ring md:justify-center md:px-0 xl:justify-between xl:px-4"
          >
            <span className="md:sr-only xl:not-sr-only">{t("more")}</span>
            {showMore ? <ChevronDown aria-hidden className="size-4 shrink-0" /> : <ChevronRight aria-hidden className="size-4 shrink-0" />}
          </button>
        </div>
        {showMore
          ? MORE_NAV.map((n) => (
              <NavItem key={n.href} item={n} />
            ))
          : null}
      </nav>
      {session ? (
        // As on the board: whose books these are and which route. The header's "Demo data" note labels the data (ADR-042).
        <div className="hidden flex-col items-start gap-1.5 border-t border-rule px-6 py-4 text-body-small text-on-surface-variant xl:flex">
          <span>{session.me.distributor.name}</span>
          {route ? <span>{route.name}</span> : null}
        </div>
      ) : null}
    </aside>
  );
}

function NavItem({ item }: { item: (typeof NAV)[number] }) {
  const { href, key: k, icon: Icon } = item;
  const t = useTranslations("nav");
  const path = usePathname();
  const active = path.startsWith(href);
  const link = (
    <Link
      href={href}
      aria-current={active ? "page" : undefined}
      className={cn(
        "flex h-touch-target items-center gap-3 rounded-button px-4 text-label-large text-on-surface-variant outline-none transition-colors duration-(--sb-duration-short) hover:bg-on-surface/8 focus-visible:ring-2 focus-visible:ring-ring md:justify-center md:px-0 xl:justify-start xl:px-4",
        active && "bg-primary text-on-primary hover:bg-primary",
      )}
    >
      <Icon aria-hidden className="size-5 shrink-0" />
      <span className="md:sr-only xl:not-sr-only">{t(k)}</span>
    </Link>
  );
  return (
    <Tooltip>
      <TooltipTrigger asChild>{link}</TooltipTrigger>
      <TooltipContent side="right" className="xl:hidden">
        {t(k)}
      </TooltipContent>
    </Tooltip>
  );
}
