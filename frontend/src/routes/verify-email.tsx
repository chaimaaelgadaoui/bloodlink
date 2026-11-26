import { useEffect, useState } from "react";
import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { MailCheck } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { authApi, clearPendingProfile, MOCK_OTP, readPendingRegistration } from "@/api/authApi";
import { useMock } from "@/api/client";
import { errorMessage } from "@/lib/errors";
import { AuthLayout } from "@/components/auth-layout";
import { SiteHeader } from "@/components/site-header";

/**
 * [SCRUM-249] Activation du compte apres l'inscription : code a 6 chiffres recu par e-mail (SCRUM-60).
 * Une fois le compte active, la connexion classique (mot de passe + OTP de connexion) prend le relais.
 */
export const Route = createFileRoute("/verify-email")({
  head: () => ({ meta: [{ title: "Activation du compte \u2014 Idammen" }] }),
  component: VerifyEmailPage,
});

// [SCRUM-249] Meme delai que le backend (VerificationEmailService : 1 minute entre deux envois).
const RESEND_DELAY = 60;

function VerifyEmailPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [pending] = useState(readPendingRegistration);
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState(false);
  // Arrive depuis la connexion : l'ancien code a sans doute expire, renvoi possible tout de suite.
  const [wait, setWait] = useState(pending?.depuisConnexion ? 0 : RESEND_DELAY);

  // Sans inscription en cours (page ouverte directement), retour a l'inscription.
  useEffect(() => {
    if (!pending) void navigate({ to: "/register" as "/", replace: true });
  }, [pending, navigate]);

  // Compte a rebours avant de pouvoir demander un nouveau code.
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
      await authApi.verifyEmail(pending.email, code);
      // Sans profil a enregistrer, plus rien a garder.
      if (!pending.profile) clearPendingProfile();
      toast.success(t("emailVerified", "Compte activ\u00e9 ! Connectez-vous pour continuer."));
      void navigate({ to: "/login" as "/", replace: true });
    } catch (e) {
      toast.error(errorMessage(e, t));
      setCode("");
    } finally {
      setBusy(false);
    }
  };

  const resend = async () => {
    try {
      await authApi.resendVerification(pending.email);
      setWait(RESEND_DELAY);
      toast.success(t("otpResent"));
    } catch (e) {
      toast.error(errorMessage(e, t));
    }
  };

  return (
    <>
      <SiteHeader />
      <AuthLayout
        title={t("verifyEmailTitle", "Activez votre compte")}
        description={t("verifyEmailDescription", "Confirmez votre adresse e-mail pour terminer l'inscription.")}
      >
        <MailCheck size={36} aria-hidden style={{ color: "var(--primary)" }} />
        <h1 style={{ fontSize: 24, fontWeight: 800, margin: "12px 0 4px" }}>
          {t("verifyEmailTitle", "Activez votre compte")}
        </h1>
        <p style={{ margin: 0, fontSize: 14, color: "var(--muted-foreground)" }}>
          {t("verifyEmailSentTo", "Un code d'activation \u00e0 6 chiffres a \u00e9t\u00e9 envoy\u00e9 \u00e0")}{" "}
          <strong dir="ltr">{pending.email}</strong>
        </p>

        <form onSubmit={verify} noValidate style={{ display: "grid", gap: 16, marginTop: 20 }}>
          <div className="field">
            <label htmlFor="code-activation">{t("otpCode")}</label>
            <input
              id="code-activation"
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
            {t("verifyEmailSubmit", "Activer mon compte")}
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