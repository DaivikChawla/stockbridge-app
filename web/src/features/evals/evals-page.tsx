"use client";

import { ExternalLink, FlaskConical, Hourglass } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { Tag } from "@/components/common/tag";
import { Skeleton } from "@/components/ui/skeleton";
import type { Locale } from "@/lib/format";
import {
  EVAL_CODE,
  lakh,
  metricByKey,
  metricParts,
  REPO_URL,
  wholePercent,
  type EvalMetric,
  type EvalsOut,
} from "@/lib/insights";
import { useEvals } from "@/lib/queries";
import { cn } from "@/lib/utils";

import { PageHead } from "../agent/page-head";

type Section = EvalsOut["sections"][number];

/**
 * Impact and evals (prompt 29). One job: read what we measured. Every figure is the committed
 * `backend/evals/results/evals.json`, shown with its own label, its source and how many cases it was measured on.
 * Nothing is typed by hand and nothing is re-run here (AGENTS.md §5).
 */
export function EvalsPage() {
  const t = useTranslations("evals");
  const q = useEvals();
  return (
    <div className="mx-auto flex max-w-screen-xl flex-col gap-6 pt-6">
      <PageHead title={t("title")} subtitle={t("subtitle")} />
      {q.isLoadingError ? (
        <Panel>
          <ErrorState onRetry={() => void q.refetch()} />
        </Panel>
      ) : !q.data ? (
        <Skeleton className="h-96 w-full rounded-card" />
      ) : q.data.sections.length === 0 ? (
        <Panel>
          <EmptyState icon={FlaskConical} title={t("empty")} />
        </Panel>
      ) : (
        <>
          <Headline evals={q.data} />
          {q.data.sections.map((s) => (
            <SectionPanel key={s.id} section={s} />
          ))}
          <p className="text-body-medium text-on-surface-variant">
            {t("generated", { at: q.data.generated_at.slice(0, 10), sha: q.data.git_sha })}
          </p>
        </>
      )}
    </div>
  );
}

/** The backtest's two expired-stock figures as two ruled ledger bars, bound to their metric keys. */
function Headline({ evals }: { evals: EvalsOut }) {
  const t = useTranslations("evals");
  const locale = useLocale() as Locale;
  const base = metricByKey(evals, "expired_value_baseline");
  const agent = metricByKey(evals, "expired_value_agent");
  const change = metricByKey(evals, "expired_value_change");
  if (base?.value == null || agent?.value == null) return null;
  const max = Math.max(base.value, agent.value) || 1;
  const bars = [
    { m: base, tone: "bg-munim", ink: "text-munim" },
    { m: agent, tone: "bg-success", ink: "text-success" },
  ];
  return (
    <Panel aria-labelledby="headline-title" className="flex flex-col gap-4 p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <h2 id="headline-title" className="text-title-large text-on-surface">
          {t("headline")}
        </h2>
        <SourceTag m={base} />
      </div>
      <ul className="flex flex-col gap-3">
        {bars.map(({ m, tone, ink }) => (
          <li key={m.key} className="grid gap-1 sm:grid-cols-[minmax(0,14rem)_minmax(0,1fr)_auto] sm:items-center sm:gap-4">
            <span className="text-body-large text-on-surface">{m.label}</span>
            <span aria-hidden className="h-3 border-b border-rule">
              <span className={cn("block h-3 rounded-extra-small", tone)} style={{ width: `${((m.value ?? 0) / max) * 100}%` }} />
            </span>
            <span className={cn("font-wide text-headline-medium font-extrabold tabular-figures", ink)}>{metricParts(m, locale)?.value}</span>
          </li>
        ))}
      </ul>
      {change?.value != null ? (
        <p className="text-body-large text-on-surface">
          {change.label}: <span className="font-wide font-extrabold tabular-figures">{metricParts(change, locale)?.value}</span>
        </p>
      ) : null}
      {/* The deck's rounded line (slide 6), computed from the same two figures, so page and deck read alike. */}
      {change?.value != null ? (
        <p className="text-body-large text-on-surface tabular-figures">
          {t("headlineLakh", {
            from: lakh(base.value, locale),
            to: lakh(agent.value, locale),
            change: wholePercent(change.value),
          })}
        </p>
      ) : null}
      <p className="text-body-medium text-on-surface-variant">{t("headlineNote", { scope: evals.sections.find((s) => s.id === "backtest")?.label ?? "" })}</p>
    </Panel>
  );
}

function SourceTag({ m }: { m: EvalMetric }) {
  const t = useTranslations("evals");
  return <Tag icon={FlaskConical}>{m.n != null ? t(`source_${m.source}`, { n: m.n }) : t(`sourceOnly_${m.source}`)}</Tag>;
}

/** The backtest's headline figures are drawn as bars above; the section lists the rest. */
const HEADLINE = new Set(["expired_value_baseline", "expired_value_agent", "expired_value_change"]);

function SectionPanel({ section }: { section: Section }) {
  const t = useTranslations("evals");
  const locale = useLocale() as Locale;
  const code = EVAL_CODE[section.id];
  const metrics = section.metrics.filter((m) => !HEADLINE.has(m.key));
  const source = section.metrics[0]?.source;
  return (
    <Panel aria-labelledby={`sec-${section.id}`}>
      <PanelHeader
        id={`sec-${section.id}`}
        title={t.has(`section_${section.id}`) ? t(`section_${section.id}`) : section.id}
        subtitle={
          <span className="flex flex-col items-start gap-1">
            {section.label}
            {source ? <Tag icon={FlaskConical}>{t(`sourceOnly_${source}`)}</Tag> : null}
          </span>
        }
        action={
          code ? (
            <a
              href={`${REPO_URL}${code}`}
              target="_blank"
              rel="noreferrer"
              className="inline-flex h-touch-target shrink-0 items-center gap-1 rounded-button px-2 text-label-large text-primary underline-offset-4 outline-none hover:underline focus-visible:ring-2 focus-visible:ring-ring"
            >
              {t("how")}
              <ExternalLink aria-hidden className="size-4" />
            </a>
          ) : null
        }
      />
      {section.status === "pending" ? (
        <EmptyState icon={Hourglass} title={t("pending")} body={t("pendingBody")} />
      ) : (
        <dl>
          {metrics.map((m) => {
            const p = metricParts(m, locale);
            return (
              <div key={m.key} className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1 border-t border-rule px-5 py-3">
                <dt className="flex min-w-0 flex-1 flex-col">
                  <span className="text-body-large text-on-surface">{m.label}</span>
                  {m.source !== source ? (
                    <span>
                      <SourceTag m={m} />
                    </span>
                  ) : null}
                  {m.unit !== "bills" && m.n != null ? (
                    <span className="text-body-small text-on-surface-variant tabular-figures">{t("nCases", { n: m.n })}</span>
                  ) : null}
                </dt>
                <dd className="text-right">
                  {p ? (
                    <>
                      <span className="text-headline-small text-on-surface tabular-figures">{p.value}</span>{" "}
                      <span className="text-body-medium text-on-surface-variant">
                        {p.unit === "bills" && m.n == null ? "" : t(`unit_${p.unit}`, { n: m.n ?? 0 })}
                      </span>
                    </>
                  ) : (
                    <span className="text-body-large text-on-surface-variant">{t("notMeasured")}</span>
                  )}
                </dd>
              </div>
            );
          })}
        </dl>
      )}
    </Panel>
  );
}
