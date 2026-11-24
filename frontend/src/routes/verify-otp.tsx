import { useEffect, useState } from "react";
import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { MailCheck } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { authApi, clearPendingOtp, MOCK_OTP, readPendingOtp, savePendingOtp } from "@/api/authApi";
import { ApiError, useMock } from "@/api/client";
import { decodeToken, roleHome, saveToken } from "@/api/session";
import { errorMessage } from "@/lib/errors";
import { AuthLayout } from "@/components/auth-layout";
import { SiteHeader } from "@/components/site-header";

export const Route = createFileRoute("/verify-otp")({
  head: () => ({ meta: [{ title: "Vérification du code — Idammen" }] }),
  component: VerifyOtpPage,
});

const RESEND_DELAY = 30;

function VerifyOtpPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [pending] = useState(readPendingOtp);
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState(false);
  const [wait, setWait] = useState(RESEND_DELAY);

  // Sans connexion en cours (page ouverte directement), retour à la connexion.
  useEffect(() => {
    if (!pending) void navigate({ to: "/login", replace: true });
  }, [pending, navigate]);

  // Compte à rebours avant de pouvoir demander un nouveau code.
  useEffect(() => {
    if (wait <= 0) return;
    const timer = window.setTimeout(() => setWait((w) => w - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [wait]);

  if (!pending) return null;

  const verify = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!/^\d{6}$/.test(code)) {
      toast.error(t("otpInvalid"));
      return;
    }
    setBusy(true);
    try {
      const { token } = await authApi.verifyOtp(pending.defiId, code);
      if (pending.profile) await authApi.saveProfile(pending.profile, token);
      clearPendingOtp();
      saveToken(token);
      const role = decodeToken(token)?.role ?? "DONNEUR";
      // Cast: the donor/center routes are not in the generated route tree yet.
      void navigate({ to: roleHome(role) as "/", replace: true });
    } catch (e) {
      toast.error(errorMessage(e, t));
      setCode("");
      // Code expiré ou trop d'essais : il faut recommencer la connexion.
      if (e instanceof ApiError && e.message.includes("reconnectez")) {
        clearPendingOtp();
        void navigate({ to: "/login", replace: true });
      }
    } finally {
      setBusy(false);
    }
  };

  const resend = async () => {
    try {
      const { expiresIn } = await authApi.resendOtp(pending.defiId);
      savePendingOtp({ ...pending, expiresIn });
      setWait(RESEND_DELAY);
      toast.success(t("otpResent"));
    } catch (e) {
      toast.error(errorMessage(e, t));
    }
  };

  return (
    <>
      <SiteHeader />
      <AuthLayout title={t("otpTitle")} description={t("otpDescription")}>
        <MailCheck size={36} aria-hidden style={{ color: "var(--primary)" }} />
        <h1 style={{ fontSize: 24, fontWeight: 800, margin: "12px 0 4px" }}>{t("otpTitle")}</h1>
        <p style={{ margin: 0, fontSize: 14, color: "var(--muted-foreground)" }}>
          {t("otpSentTo")} <strong dir="ltr">{pending.email}</strong>
        </p>

        <form onSubmit={verify} noValidate style={{ display: "grid", gap: 16, marginTop: 20 }}>
          <div className="field">
            <label htmlFor="otp">{t("otpCode")}</label>
            <input
              id="otp"
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              dir="ltr"
              placeholder="000000"
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
              style={{ fontSize: 24, letterSpacing: 8, textAlign: "center" }}
              autoFocus
            />
          </div>
          <button type="submit" className="btn btn-primary" style={{ height: 46 }} disabled={busy}>
            {t("otpVerify")}
          </button>
        </form>

        <button
          type="button"
          className="btn btn-outline"
          style={{ width: "100%", marginTop: 12 }}
          onClick={resend}
          disabled={wait > 0}
        >
          {wait > 0 ? `${t("otpResend")} (${wait}s)` : t("otpResend")}
        </button>

        {useMock && (
          <small style={{ display: "block", marginTop: 12, color: "var(--muted-foreground)" }}>
            {t("otpDemoHint")} {MOCK_OTP}
          </small>
        )}
      </AuthLayout>
    </>
  );
}
