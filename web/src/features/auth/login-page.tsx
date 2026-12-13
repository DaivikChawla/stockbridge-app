"use client";

import { ArrowLeft, KeyRound, Phone } from "lucide-react";
import { useRouter } from "next/navigation";
import { useTranslations } from "next-intl";
import { useEffect, useState, type FormEvent } from "react";

import { Tag } from "@/components/common/tag";
import { Brand } from "@/components/shell/brand";
import { homeFor } from "@/components/shell/nav";
import { SettingsMenu } from "@/components/shell/settings-menu";
import { Button } from "@/components/ui/button";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { canUseDashboard, isExpired, saveSession, sessionStore } from "@/lib/auth";
import { toE164 } from "@/lib/format";
import { useHydrated } from "@/lib/store";

type Step = { kind: "phone" } | { kind: "code"; phone: string };
type Problem = "badPhone" | "badCode" | "notAllowed" | "tooMany" | "failed" | null;

/** Phone + OTP for the office (distributor admin, accountant). The OTP is simulated in demo mode, and says so. */
export function LoginPage() {
  const t = useTranslations("login");
  const router = useRouter();
  const hydrated = useHydrated();
  const session = sessionStore.use();
  const [step, setStep] = useState<Step>({ kind: "phone" });
  const [phone, setPhone] = useState("");
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<Problem>(null);

  useEffect(() => {
    if (hydrated && session && !isExpired(session) && canUseDashboard(session.me.user.role))
      router.replace(homeFor(session.me.user.role));
  }, [hydrated, session, router]);

  async function sendCode(e: FormEvent) {
    e.preventDefault();
    const e164 = toE164(phone);
    if (!e164) return setProblem("badPhone");
    setBusy(true);
    setProblem(null);
    try {
      unwrap(await api.POST("/v1/auth/otp/request", { body: { phone: e164 } }));
      setStep({ kind: "code", phone: e164 });
    } catch (err) {
      setProblem(err instanceof ApiError && err.status === 429 ? "tooMany" : "failed");
    } finally {
      setBusy(false);
    }
  }

  async function verify(e: FormEvent) {
    e.preventDefault();
    if (step.kind !== "code") return;
    if (!/^\d{6}$/.test(code)) return setProblem("badCode");
    setBusy(true);
    setProblem(null);
    try {
      const s = unwrap(
        await api.POST("/v1/auth/otp/verify", {
          body: { phone: step.phone, code },
        }),
      );
      if (!canUseDashboard(s.me.user.role)) return setProblem("notAllowed");
      saveSession(s);
      router.replace(homeFor(s.me.user.role));
    } catch (err) {
      setProblem(
        err instanceof ApiError && err.status === 429
          ? "tooMany"
          : err instanceof ApiError && err.status < 500
            ? "badCode"
            : "failed",
      );
    } finally {
      setBusy(false);
    }
  }

  async function demoSignIn() {
    setBusy(true);
    setProblem(null);
    try {
      const e164 = "+919000000001";
      unwrap(await api.POST("/v1/auth/otp/request", { body: { phone: e164 } }));
      const s = unwrap(await api.POST("/v1/auth/otp/verify", { body: { phone: e164, code: "123456" } }));
      if (!canUseDashboard(s.me.user.role)) return setProblem("notAllowed");
      saveSession(s);
      router.replace(homeFor(s.me.user.role));
    } catch (err) {
      setProblem(err instanceof ApiError && err.status === 429 ? "tooMany" : "failed");
    } finally {
      setBusy(false);
    }
  }

  const field =
    "h-touch-target w-full rounded-field border border-outline bg-card px-4 text-body-large text-on-surface tabular-figures outline-none placeholder:text-on-surface-variant focus-visible:border-primary focus-visible:ring-2 focus-visible:ring-ring/40";

  return (
    // The ruled paper of the books, with the page's one margin rule; the form is a white slip on it (design v2).
    <div
      className="paper-ruled paper-margin flex min-h-dvh flex-col"
      style={{ ["--paper-margin" as string]: "calc(var(--spacing) * 20)" }}
    >
      <header className="flex h-16 items-center justify-end px-4 md:px-8">
        <SettingsMenu />
      </header>
      <main className="flex flex-1 justify-center px-4 pt-6 pb-16 md:pl-28 md:pt-16">
        <div className="flex w-full max-w-md flex-col gap-8">
          <Brand className="[&_svg]:h-11" />
          <div className="rounded-card border border-outline-variant bg-card">
            <div className="p-6 md:p-8">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <h1 className="font-wide text-headline-medium font-extrabold text-on-surface">{t("title")}</h1>
                <Tag icon={KeyRound} className="border-dashed">
                  {t("simulatedOtp")}
                </Tag>
              </div>
              <p className="mt-1 text-body-large text-on-surface-variant">{t("subtitle")}</p>

              {step.kind === "phone" ? (
                <form onSubmit={sendCode} className="mt-6 flex flex-col gap-4" noValidate>
                  <label className="flex flex-col gap-1.5">
                    <span className="text-label-large text-on-surface">{t("phone")}</span>
                    <span className="relative">
                      <span className="pointer-events-none absolute inset-y-0 left-4 flex items-center text-body-large text-on-surface-variant">
                        +91
                      </span>
                      <input
                        className={`${field} pl-14`}
                        inputMode="numeric"
                        autoComplete="tel-national"
                        name="phone"
                        value={phone}
                        onChange={(e) => setPhone(e.target.value)}
                        aria-describedby="phone-hint"
                        aria-invalid={problem === "badPhone"}
                        autoFocus
                      />
                    </span>
                    <span id="phone-hint" className="text-body-small text-on-surface-variant">
                      {t("phoneHint")}
                    </span>
                  </label>
                  <Button type="submit" disabled={busy}>
                    <Phone aria-hidden />
                    {t("sendCode")}
                  </Button>
                  <Button type="button" variant="outline" disabled={busy} onClick={() => void demoSignIn()}>
                    {t("continueDemo")}
                  </Button>
                </form>
              ) : (
                <form onSubmit={verify} className="mt-6 flex flex-col gap-4" noValidate>
                  <label className="flex flex-col gap-1.5">
                    <span className="text-label-large text-on-surface">{t("codeFor", { phone: step.phone })}</span>
                    <input
                      className={`${field} tracking-widest`}
                      inputMode="numeric"
                      autoComplete="one-time-code"
                      name="code"
                      maxLength={6}
                      value={code}
                      onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
                      aria-invalid={problem === "badCode"}
                      autoFocus
                    />
                  </label>
                  <Button type="submit" disabled={busy}>
                    {t("verify")}
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    onClick={() => {
                      setStep({ kind: "phone" });
                      setCode("");
                      setProblem(null);
                    }}
                  >
                    <ArrowLeft aria-hidden />
                    {t("changePhone")}
                  </Button>
                </form>
              )}

              {problem ? (
                <p
                  role="alert"
                  className="mt-4 rounded-small bg-error-container px-3 py-2 text-body-medium text-on-error-container"
                >
                  {t(problem)}
                </p>
              ) : null}
            </div>
            {/* The demo phones, on the slip's ruled foot: printed fact in ink, not the agent's hand. */}
            <p className="border-t border-outline-variant px-6 py-4 text-body-medium text-on-surface-variant md:px-8">
              {t("demoHint")}
            </p>
          </div>
        </div>
      </main>
    </div>
  );
}
