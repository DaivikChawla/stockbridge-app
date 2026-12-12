"use client";

import { FlaskConical, Menu, Search } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useTranslations } from "next-intl";
import { Fragment, useEffect, useState, type ReactNode } from "react";

import { Skeleton } from "@/components/ui/skeleton";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import { canUseDashboard, isExpired, sessionStore, signOut } from "@/lib/auth";
import { useRouteLive } from "@/lib/live/use-route-live";
import { useRouteId } from "@/lib/queries";
import { useHydrated } from "@/lib/store";
import { cn } from "@/lib/utils";

import { Brand } from "./brand";
import { CommandPalette, paletteStore } from "./command-palette";
import { LiveIndicator } from "./live-indicator";
import { NAV } from "./nav";
import { RouteSwitcher } from "./route-switcher";
import { SettingsMenu } from "./settings-menu";
import { Sidebar } from "./sidebar";

/** Signed-in frame: auth gate, live connection for the route, sidebar/rail/top bar, command palette. */
export function AppShell({ children }: { children: ReactNode }) {
  const hydrated = useHydrated();
  const session = sessionStore.use();
  const router = useRouter();
  const routeId = useRouteId();
  const ok = hydrated && !!session && !isExpired(session) && canUseDashboard(session.me.user.role);

  useEffect(() => {
    if (!hydrated) return;
    if (session && (isExpired(session) || !canUseDashboard(session.me.user.role))) signOut();
    else if (!session) router.replace("/login");
  }, [hydrated, session, router]);

  useRouteLive(ok ? routeId : null);

  if (!ok) return <ShellSkeleton />;
  return (
    <div className="paper-ruled paper-margin flex min-h-dvh">
      <a
        href="#main"
        className="sr-only z-50 rounded-small bg-primary px-4 py-3 text-on-primary focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        <SkipLabel />
      </a>
      <Sidebar />
      <div className="flex min-w-0 flex-1 flex-col">
        <TopBar />
        <main id="main" className="flex-1 px-4 pb-24 md:px-8 md:pb-10">
          {children}
        </main>
      </div>
      <CommandPalette />
    </div>
  );
}

function SkipLabel() {
  return <>{useTranslations("nav")("skip")}</>;
}

function TopBar() {
  const t = useTranslations();
  const synthetic = !!sessionStore.use()?.me.distributor.synthetic;
  return (
    <header className="sticky top-0 z-30 flex h-16 items-center gap-2 border-b border-outline-variant bg-background/95 px-2 backdrop-blur-sm md:px-6">
      <MobileMenu />
      <RouteSwitcher />
      <LiveIndicator className="ml-1" />
      <div className="ml-auto flex items-center gap-1">
        {synthetic ? (
          // The one data label on every page (ADR-042): the full list of what is simulated is one click away.
          <Link
            href="/settings?view=simulated"
            title={t("shell.demoDataHint")}
            aria-label={t("shell.demoDataHint")}
            className="inline-flex h-touch-target items-center gap-1.5 rounded-button px-2 text-label-large whitespace-nowrap text-on-surface-variant underline-offset-4 outline-none hover:underline focus-visible:ring-2 focus-visible:ring-ring sm:px-3"
          >
            <FlaskConical aria-hidden className="size-4" />
            {/* Phones: one short word, so the route name keeps its room. */}
            <span className="sm:hidden">{t("shell.demoDataShort")}</span>
            <span className="hidden sm:inline">{t("shell.demoData")}</span>
          </Link>
        ) : null}
        <Button
          variant="ghost"
          className="hidden rounded-button border border-outline-variant bg-surface-container-lowest px-4 text-on-surface-variant hover:bg-surface-container-low lg:inline-flex"
          onClick={() => paletteStore.set(true)}
        >
          <Search aria-hidden />
          {t("shell.search")}
          <kbd className="ml-3 rounded-extra-small border border-outline-variant px-1.5 text-label-small">⌘K</kbd>
        </Button>
        <Button variant="ghost" size="icon" className="lg:hidden" aria-label={t("shell.searchShort")} onClick={() => paletteStore.set(true)}>
          <Search aria-hidden />
        </Button>
        <SettingsMenu />
      </div>
    </header>
  );
}

/** Below 768 px: the nav lives in a sheet behind the menu button. */
function MobileMenu() {
  const t = useTranslations("nav");
  const path = usePathname();
  const [open, setOpen] = useState(false);
  return (
    // Closes when a page is chosen, so the page (not a modal over it) is what screen readers and taps reach.
    <Sheet open={open} onOpenChange={setOpen}>
      <SheetTrigger asChild>
        <Button variant="ghost" size="icon" className="md:hidden" aria-label={t("openMenu")}>
          <Menu aria-hidden />
        </Button>
      </SheetTrigger>
      <SheetContent side="left" className="paper-ruled w-72 overflow-y-auto pb-6">
        <SheetTitle className="px-6 pt-6">
          <Brand />
        </SheetTitle>
        <nav aria-label={t("label")} className="flex flex-col gap-1 px-3 pt-4">
          {NAV.map(({ href, key, icon: Icon, more }, i) => (
            <Fragment key={href}>
              {more && !NAV[i - 1]?.more ? <p className="mt-4 px-4 pb-1 text-label-medium text-on-surface-variant">{t("more")}</p> : null}
              <Link
                href={href}
                aria-current={path.startsWith(href) ? "page" : undefined}
                onClick={() => setOpen(false)}
                className={cn(
                  "flex h-touch-target items-center gap-3 rounded-button px-4 text-label-large text-on-surface-variant hover:bg-on-surface/8",
                  path.startsWith(href) && "bg-primary text-on-primary hover:bg-primary",
                )}
              >
                <Icon aria-hidden className="size-5" />
                {t(key)}
              </Link>
            </Fragment>
          ))}
        </nav>
      </SheetContent>
    </Sheet>
  );
}

function ShellSkeleton() {
  const t = useTranslations("common");
  return (
    <div className="paper-ruled paper-margin flex min-h-dvh" aria-busy="true" aria-label={t("loading")}>
      <div className="hidden w-20 md:block xl:w-64" />
      <div className="flex-1 space-y-6 p-8">
        <Skeleton className="h-10 w-64" />
        <Skeleton className="h-28 w-full" />
        <Skeleton className="h-96 w-full" />
      </div>
    </div>
  );
}
