import { useEffect, useState } from "react";
import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { MailCheck, Smartphone } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { authApi, clearPendingOtp, MOCK_OTP, readPendingOtp, savePendingOtp } from "@/api/authApi";
import { ApiError, useMock } from "@/api/client";
import { decodeToken, roleHome, saveToken } from "@/api/session";
import { errorMessage } from "@/lib/errors";
import { AuthLayout } from "@/components/auth-layout";
import { SiteHeader } from "@/components/site-header";
import { BackupCodesPanel, QrSetup, TOTP_OR_BACKUP } from "@/components/two-factor-settings";
import { twoFactorApi, type TwoFactorSetup } from "@/api/twoFactorApi";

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
  // Compte avec application d'authentification : pas d'e-mail, code de l'appli ou code de secours
  const setupMode = pending?.methode === "TOTP_SETUP"; // 1re connexion : QR code à scanner
  const totp = pending?.methode === "TOTP" || setupMode;
  const [backup, setBackup] = useState(false);
  const [setup, setSetup] = useState<TwoFactorSetup | null>(null);
  // 1re connexion : codes de secours à noter avant d'entrer dans l'application
  const [done, setDone] = useState<{ token: string; codes: string[] } | null>(null);

  // Sans connexion en cours (page ouverte directement), retour à la connexion.
  useEffect(() => {
    if (!pending) void navigate({ to: "/login", replace: true });
  }, [pending, navigate]);

  // 1re connexion : on demande le QR code (le même si la page est rechargée).
  useEffect(() => {
    if (!pending || !setupMode) return;
    twoFactorApi
      .setupFromLogin(pending.defiId)
      .then(setSetup)
      .catch((e: unknown) => {
        toast.error(errorMessage(e, t));
        clearPendingOtp();
        void navigate({ to: "/login", replace: true });
      });
  }, [pending, setupMode, navigate, t]);

  // Compte à rebours avant de pouvoir demander un nouveau code.
  useEffect(() => {
    if (wait <= 0) return;
    const timer = window.setTimeout(() => setWait((w) => w - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [wait]);

  if (!pending) return null;

  const finish = async (token: string) => {
    if (pending.profile) await authApi.saveProfile(pending.profile, token);
    clearPendingOtp();
    saveToken(token);
    const role = decodeToken(token)?.role ?? "DONNEUR";
    // Cast: the donor/center routes are not in the generated route tree yet.
    void navigate({ to: roleHome(role) as "/", replace: true });
  };

  const verify = async (event: React.FormEvent) => {
    event.preventDefault();
    if (backup ? !TOTP_OR_BACKUP.test(code) : !/^\d{6}$/.test(code)) {
      toast.error(t(backup ? "twoFactorCodeInvalid" : "otpInvalid"));
      return;
    }
    setBusy(true);
    try {
      const { token, codesSecours } = await authApi.verifyOtp(pending.defiId, code);
      if (codesSecours?.length) setDone({ token, codes: codesSecours });
      else await finish(token);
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

  if (done) {
    return (
      <>
        <SiteHeader />
        <AuthLayout
          illustrated
          title={t("twoFactorBackupTitle")}
          description={t("twoFactorBackupHelp")}
        >
          <BackupCodesPanel
            codes={done.codes}
            doneLabel={t("otpContinue")}
            onDone={() =>
              void finish(done.token).catch((e: unknown) => toast.error(errorMessage(e, t)))
            }
          />
        </AuthLayout>
      </>
    );
  }

  return (
    <>
      <SiteHeader />
      <AuthLayout illustrated title={t("otpTitle")} description={t("otpDescription")}>
        {totp ? (
          <Smartphone size={36} aria-hidden style={{ color: "var(--primary)" }} />
        ) : (
          <MailCheck size={36} aria-hidden style={{ color: "var(--primary)" }} />
        )}
        <h1 style={{ fontSize: 24, fontWeight: 800, margin: "12px 0 4px" }}>{t("otpTitle")}</h1>
        <p style={{ margin: 0, fontSize: 14, color: "var(--muted-foreground)" }}>
          {totp ? (
            t(setupMode ? "otpSetupDescription" : "otpTotpDescription")
          ) : (
            <>
              {t("otpSentTo")} <strong dir="ltr">{pending.email}</strong>
            </>
          )}
        </p>

        {setupMode && (
          <div style={{ display: "grid", gap: 12, marginTop: 16 }}>
            {setup ? <QrSetup setup={setup} /> : <p>…</p>}
          </div>
        )}

        <form onSubmit={verify} noValidate style={{ display: "grid", gap: 16, marginTop: 20 }}>
          <div className="field">
            <label htmlFor="otp">
              {t(backup ? "otpBackupCode" : totp ? "twoFactorCode" : "otpCode")}
            </label>
            <input
              id="otp"
              inputMode={backup ? "text" : "numeric"}
              autoComplete="one-time-code"
              maxLength={backup ? 11 : 6}
              dir="ltr"
              placeholder={backup ? "XXXXX-XXXXX" : "000000"}
              value={code}
              onChange={(e) =>
                setCode(
                  backup ? e.target.value.trim().toUpperCase() : e.target.value.replace(/\D/g, ""),
                )
              }
              style={{ fontSize: 24, letterSpacing: 8, textAlign: "center" }}
              autoFocus
            />
          </div>
          <button type="submit" className="btn btn-primary" style={{ height: 46 }} disabled={busy}>
            {t("otpVerify")}
          </button>
        </form>

        {setupMode ? null : totp ? (
          <button
            type="button"
            className="btn btn-outline"
            style={{ width: "100%", marginTop: 12 }}
            onClick={() => {
              setBackup((b) => !b);
              setCode("");
            }}
          >
            {backup ? t("otpUseApp") : t("otpUseBackup")}
          </button>
        ) : (
          <button
            type="button"
            className="btn btn-outline"
            style={{ width: "100%", marginTop: 12 }}
            onClick={resend}
            disabled={wait > 0}
          >
            {wait > 0 ? `${t("otpResend")} (${wait}s)` : t("otpResend")}
          </button>
        )}

        {useMock && (
          <small style={{ display: "block", marginTop: 12, color: "var(--muted-foreground)" }}>
            {t("otpDemoHint")} {MOCK_OTP}
          </small>
        )}
      </AuthLayout>
    </>
  );
}
