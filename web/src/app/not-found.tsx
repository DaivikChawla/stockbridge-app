"use client";

import { BookOpen } from "lucide-react";
import Link from "next/link";
import { useTranslations } from "next-intl";

import { Brand } from "@/components/shell/brand";
import { Button } from "@/components/ui/button";

/** A page that isn't there (p49): the ruled paper of the books and one way back, to the Route book. */
export default function NotFound() {
  const t = useTranslations("notFound");
  return (
    <div
      className="paper-ruled paper-margin flex min-h-dvh flex-col"
      style={{ ["--paper-margin" as string]: "calc(var(--spacing) * 20)" }}
    >
      <main className="flex flex-1 justify-center px-4 pt-16 pb-16 md:pl-28">
        <div className="flex w-full max-w-md flex-col gap-8">
          <Brand className="[&_svg]:h-11" />
          <div className="flex flex-col items-start gap-4 rounded-card border border-outline-variant bg-card p-6 md:p-8">
            <h1 className="font-wide text-headline-medium font-extrabold text-on-surface">{t("title")}</h1>
            <p className="text-body-large text-on-surface-variant">{t("body")}</p>
            <Button asChild>
              <Link href="/agent">
                <BookOpen aria-hidden />
                {t("back")}
              </Link>
            </Button>
          </div>
        </div>
      </main>
    </div>
  );
}
