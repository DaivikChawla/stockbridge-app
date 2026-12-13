"use client";

import { ChevronRight, Download, FileText, Inbox, Stamp as StampIcon } from "lucide-react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useLocale, useTranslations } from "next-intl";
import { useMemo, useRef, useState, useSyncExternalStore } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel } from "@/components/common/panel";
import { Tag } from "@/components/common/tag";
import { Hand } from "@/components/paper/hand";
import { Segmented } from "@/components/paper/segmented";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { Skeleton } from "@/components/ui/skeleton";
import { ApiError, idempotencyKey } from "@/lib/api/client";
import { istDay, rupees, shortDate, type Locale } from "@/lib/format";
import { DOC_GROUPS, docStage, inGroup, sortDocs, type DocGroup, type DocumentOut } from "@/lib/insights";
import { fetchFile, useApproveExport, useDocuments, useShops } from "@/lib/queries";
import { cn } from "@/lib/utils";
import { paper } from "@/styles/motion";

import { PageHead } from "../agent/page-head";
import { useLatestCycle, useNames } from "../agent/use-agent";

type Names = ReturnType<typeof useNames>;

/** Tailwind's `lg` (64rem): at and above it the slip sits beside the list; below it, in a sheet. */
const WIDE = "(min-width: 64rem)";
function useWide(): boolean {
  return useSyncExternalStore(
    (on) => {
      const m = window.matchMedia(WIDE);
      m.addEventListener("change", on);
      return () => m.removeEventListener("change", on);
    },
    () => window.matchMedia(WIDE).matches,
    () => true,
  );
}

/**
 * Documents (prompt 29). One job: read the agent's drafts, and (the accountant) approve one for the Simulated Tally
 * export. Nothing here is a tax document: every draft says so. A draft that rests on a Simulated answer says that too
 * (issue #60).
 */
export function DocumentsPage() {
  const t = useTranslations("documents");
  const a = useLatestCycle();
  const docs = useDocuments();
  const names = useNames(a.routeId);
  const shops = useShops(a.routeId);
  const wide = useWide();
  const params = useSearchParams();
  const router = useRouter();
  const path = usePathname();

  const group: DocGroup = (DOC_GROUPS as readonly string[]).includes(params.get("show") ?? "")
    ? (params.get("show") as DocGroup)
    : "all";
  const setQuery = (next: Record<string, string | null>) => {
    const q = new URLSearchParams(params.toString());
    for (const [k, v] of Object.entries(next)) {
      if (v) q.set(k, v);
      else q.delete(k);
    }
    const s = q.toString();
    router.replace(s ? `${path}?${s}` : path, { scroll: false });
  };

  // This route's drafts only: the route switcher picks the route, as on every other page.
  const all = useMemo(() => {
    const here = new Set((shops.data ?? []).map((s) => s.id));
    return sortDocs((docs.data ?? []).filter((d) => here.has(d.shop_id)));
  }, [docs.data, shops.data]);
  const shown = all.filter((d) => inGroup(d, group));
  const selectedId = params.get("doc") ?? shown[0]?.id;
  const selected = all.find((d) => d.id === selectedId);
  const waiting = all.filter((d) => docStage(d) === "waiting").length;

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <PageHead
        title={t("title")}
        subtitle={
          <>
            {docs.data && shops.data ? t("subtitle", { count: waiting }) : null}
          </>
        }
      />
      {docs.isLoadingError || names.isError ? (
        <Panel>
          <ErrorState onRetry={() => void Promise.all([docs.refetch(), names.retry()])} />
        </Panel>
      ) : !a.routeId ? (
        <Panel>
          <EmptyState icon={Inbox} title={t("empty")} body={t("emptyBody")} />
        </Panel>
      ) : !docs.data || !names.ready || !shops.data ? (
        <Panel className="p-5">
          <Skeleton className="h-96 w-full" />
        </Panel>
      ) : all.length === 0 ? (
        <Panel>
          <EmptyState icon={Inbox} title={t("empty")} body={t("emptyBody")} />
        </Panel>
      ) : (
        <>
          <Segmented
            label={t("filterLabel")}
            value={group}
            options={DOC_GROUPS.map((g) => ({ value: g, label: t(`group_${g}`), count: all.filter((d) => inGroup(d, g)).length }))}
            onChange={(v) => setQuery({ show: v === "all" ? null : v, doc: null })}
          />
          <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,5fr)_minmax(0,6fr)]">
            <DocList docs={shown} selected={selected?.id} names={names} onSelect={(id) => setQuery({ doc: id })} />
            <div className="hidden lg:sticky lg:top-6 lg:block">
              {selected ? <DocSlip key={selected.id} doc={selected} names={names} /> : null}
            </div>
          </div>
          <Sheet open={!wide && !!params.get("doc") && !!selected} onOpenChange={(o) => !o && setQuery({ doc: null })}>
            <SheetContent side="right" className="w-full overflow-y-auto bg-card sm:max-w-lg lg:hidden">
              {selected ? (
                <>
                  <SheetHeader className="px-6 pt-5">
                    <SheetTitle className="font-code text-headline-small text-on-surface">{selected.number}</SheetTitle>
                    <SheetDescription className="text-body-medium text-on-surface-variant">{t(`type_${selected.type}`)}</SheetDescription>
                  </SheetHeader>
                  <div className="px-4 pb-6">
                    <DocSlip key={selected.id} doc={selected} names={names} />
                  </div>
                </>
              ) : null}
            </SheetContent>
          </Sheet>
          {shown.length === 0 ? <p className="text-body-large text-on-surface-variant">{t("emptyFilter")}</p> : null}
        </>
      )}
    </div>
  );
}

function DocList({
  docs,
  selected,
  names,
  onSelect,
}: {
  docs: DocumentOut[];
  selected?: string;
  names: Names;
  onSelect: (id: string) => void;
}) {
  const t = useTranslations("documents");
  const locale = useLocale() as Locale;
  return (
    <Panel aria-label={t("listLabel")}>
      <ul>
        {docs.map((d) => {
          const on = d.id === selected;
          return (
            <li key={d.id} className="border-b border-rule last:border-b-0">
              <button
                type="button"
                aria-current={on ? "true" : undefined}
                onClick={() => onSelect(d.id)}
                className={cn(
                  "flex w-full items-start gap-3 px-5 py-3 text-left outline-none hover:bg-on-surface/4 focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset",
                  on && "bg-on-surface/6",
                )}
              >
                <span className="flex min-w-0 flex-1 flex-col gap-1">
                  <span className="flex flex-wrap items-baseline gap-x-2">
                    <span className="font-code text-title-medium text-on-surface">{d.number}</span>
                    <span className={cn("text-body-medium", d.type === "brand_claim" ? "text-carbon" : "text-on-surface-variant")}>
                      {t(`type_${d.type}`)}
                    </span>
                  </span>
                  <span className="text-body-medium text-on-surface-variant">
                    {names.shop(d.shop_id)}
                    {d.counterparty_shop_id ? ` → ${names.shop(d.counterparty_shop_id)}` : ""} · {shortDate(istDay(d.created_at), locale)}
                  </span>
                  <span className="flex flex-wrap items-center gap-2">
                    <span className="text-label-large text-on-surface">{t(`stage_${docStage(d)}`)}</span>
                  </span>
                </span>
                <span className={cn("flex shrink-0 flex-col items-end text-title-large tabular-figures", d.status === "void" ? "text-on-surface-variant line-through" : "text-on-surface")}>
                  <span>{rupees(d.amount_paise, locale)}</span>
                  <span className="mt-1 inline-flex items-center gap-0.5 text-label-medium text-primary lg:hidden">
                    {t("tapToView")}
                    <ChevronRight aria-hidden className="size-4" />
                  </span>
                </span>
              </button>
            </li>
          );
        })}
      </ul>
    </Panel>
  );
}

/** The draft as a paper slip: carbon for a brand claim, white for the rest. Its stamp shows where it stands. */
function DocSlip({ doc, names }: { doc: DocumentOut; names: Names }) {
  const t = useTranslations("documents");
  const locale = useLocale() as Locale;
  const a = useLatestCycle();
  const approve = useApproveExport();
  const key = useRef<{ id: string; key: string } | null>(null);
  const [fileError, setFileError] = useState<string | null>(null);
  const [busy, setBusy] = useState<"pdf" | "tally" | null>(null);
  const claim = doc.type === "brand_claim";
  const stage = docStage(doc);
  const conflict = approve.error instanceof ApiError && approve.error.status === 409;

  const open = async (kind: "pdf" | "tally") => {
    setFileError(null);
    setBusy(kind);
    try {
      const f = await fetchFile(`/v1/documents/${doc.id}/${kind}`);
      const link = document.createElement("a");
      link.href = f.url;
      if (kind === "tally") link.download = f.name;
      else link.target = "_blank";
      link.rel = "noopener";
      link.click();
      setTimeout(() => URL.revokeObjectURL(f.url), 60_000);
    } catch (e) {
      // The move was cancelled after this list loaded: say so, not "try again".
      const reversal = e instanceof ApiError && e.status === 409 && e.code === "reversal_needed";
      setFileError(kind === "pdf" ? t("pdfError") : reversal ? t("reversalBody") : t("tallyError"));
    } finally {
      setBusy(null);
    }
  };
  const onApprove = () => {
    // One key per draft, reused on retry, so a lost response replays instead of approving twice.
    if (key.current?.id !== doc.id) key.current = { id: doc.id, key: idempotencyKey() };
    approve.mutate({ documentId: doc.id, key: key.current.key });
  };

  return (
    <article
      aria-label={t("slipLabel", { number: doc.number })}
      className={cn(
        "flex flex-col gap-4 rounded-card p-5",
        claim ? "border-2 border-dashed border-carbon bg-card text-carbon" : "border border-outline-variant bg-card text-on-surface",
      )}
    >
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex flex-col">
          <span className="text-title-medium">{t(`type_${doc.type}`)}</span>
          <span className="font-code text-headline-small">{doc.number}</span>
          <span className="text-body-medium opacity-80">{t("draftLabel")}</span>
        </div>
        <span
          role="img"
          aria-label={t(`stamp_${stage}`)}
          style={{ rotate: `${paper.stamp.rotateDeg}deg` }}
          className={cn(
            "inline-flex items-center rounded-badge border-2 px-3 py-1 font-wide text-title-large leading-none font-extrabold uppercase",
            stage === "exported"
              ? "border-success text-success"
              : stage === "void" || stage === "reversal"
                ? "border-error text-error"
                : "border-dashed border-current",
          )}
        >
          {t(`stamp_${stage}`)}
        </span>
      </header>

      {doc.simulated ? (
        <div className="flex flex-col gap-1 border-y border-rule py-3">
          <Hand>{t("simulatedHand")}</Hand>
          <p className="text-body-medium text-on-surface-variant">{t("simulatedBody")}</p>
        </div>
      ) : null}

      <dl className="grid grid-cols-1 gap-x-6 sm:grid-cols-2">
        <div className="border-b border-rule py-2">
          <dt className="text-body-small opacity-80">{t(claim ? "from" : doc.type === "clearance_bill" ? "seller" : "shop")}</dt>
          <dd className="text-title-medium">{claim ? a.distributor : names.shop(doc.shop_id)}</dd>
        </div>
        <div className="border-b border-rule py-2">
          <dt className="text-body-small opacity-80">{t(claim ? "to" : doc.type === "clearance_bill" ? "buyer" : "issuedBy")}</dt>
          <dd className="text-title-medium">
            {claim ? t("brandDesk") : doc.counterparty_shop_id ? names.shop(doc.counterparty_shop_id) : a.distributor}
          </dd>
        </div>
      </dl>

      <table className="w-full text-left">
        <caption className="sr-only">{t("linesCaption")}</caption>
        <thead className="text-body-small opacity-80">
          <tr className="border-b border-rule">
            <th scope="col" className="py-2 font-medium">{t("colItem")}</th>
            <th scope="col" className="py-2 text-right font-medium">{t("colQty")}</th>
            <th scope="col" className="py-2 text-right font-medium">{t("colRate")}</th>
            <th scope="col" className="py-2 text-right font-medium">{t("colAmount")}</th>
          </tr>
        </thead>
        <tbody>
          {doc.lines.map((ln, i) => (
            <tr key={i} className="border-b border-rule align-top">
              <td className="py-2 pr-2">
                <span className="text-body-large">{String(ln.name ?? "")}</span>
                <span className="block font-code text-label-large opacity-80">{String(ln.batch_code ?? "")}</span>
              </td>
              <td className="py-2 text-right text-body-large tabular-figures">{Number(ln.qty ?? 0)}</td>
              <td className="py-2 text-right text-body-large tabular-figures">{rupees(Number(ln.unit_price_paise ?? 0), locale)}</td>
              <td className="py-2 text-right text-body-large tabular-figures">{rupees(Number(ln.amount_paise ?? 0), locale)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="flex items-baseline justify-between gap-3">
        <span className="text-title-medium">{t("total")}</span>
        <span className="border-b-4 border-double border-current pb-1 font-wide text-headline-medium font-extrabold tabular-figures">
          {rupees(doc.amount_paise, locale)}
        </span>
      </p>

      {stage === "waiting" && !a.isAccountant ? <p className="text-body-medium text-on-surface-variant">{t("waitingAccountant")}</p> : null}
      {stage === "void" ? <p className="text-body-medium text-on-surface-variant">{t("voidBody")}</p> : null}
      {stage === "reversal" ? <p className="text-body-medium text-on-surface">{t("reversalBody")}</p> : null}
      {approve.isError ? (
        <p role="alert" className="text-body-medium text-error">
          {conflict ? t("approveConflict") : t("approveError")}
        </p>
      ) : null}
      {fileError ? (
        <p role="alert" className="text-body-medium text-error">
          {fileError}
        </p>
      ) : null}
      <div className="sticky bottom-0 z-10 -mx-5 -mb-5 flex flex-wrap items-center gap-3 rounded-b-card border-t border-rule bg-card/95 px-5 py-4 backdrop-blur-sm">
        <Button variant="outline" onClick={() => void open("pdf")} disabled={busy === "pdf"}>
          <FileText aria-hidden />
          {t("openPdf")}
        </Button>
        {stage === "waiting" && a.isAccountant ? (
          <Button onClick={onApprove} disabled={approve.isPending}>
            <StampIcon aria-hidden />
            {approve.isPending ? t("approving") : t("approve")}
          </Button>
        ) : null}
        {stage === "exported" ? (
          <Button variant="outline" onClick={() => void open("tally")} disabled={busy === "tally"}>
            <Download aria-hidden />
            {t("download")}
          </Button>
        ) : null}
        {stage === "waiting" || stage === "exported" ? <Tag className="border-dashed">{t("tallySimulated")}</Tag> : null}
      </div>
    </article>
  );
}
