import { useEffect, useState } from "react";
import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { LoaderCircle } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { authApi, clearPendingProfile, MOCK_OTP, readPendingRegistration } from "@/api/authApi";
import { useMock } from "@/api/client";
import { errorMessage } from "@/lib/errors";
import { AuthLayout } from "@/components/auth-layout";
import { SiteHeader } from "@/components/site-header";
import { InputOTP, InputOTPGroup, InputOTPSlot } from "@/components/ui/input-otp";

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
  const [feedback, setFeedback] = useState("");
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
      setFeedback(t("otpInvalid"));
      return;
    }
    setFeedback("");
    setBusy(true);
    try {
      await authApi.verifyEmail(pending.email, code);
      // Sans profil a enregistrer, plus rien a garder.
      if (!pending.profile) clearPendingProfile();
      toast.success(t("emailVerified", "Compte activ\u00e9 ! Connectez-vous pour continuer."));
      void navigate({ to: "/login" as "/", replace: true });
    } catch (e) {
      setFeedback(errorMessage(e, t));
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
        stage="verify"
        title={t("verifyEmailTitle", "Activez votre compte")}
        description={t(
          "verifyEmailDescription",
          "Confirmez votre adresse e-mail pour terminer l'inscription.",
        )}
      >
        <h1 className="auth-panel-title">{t("verifyEmailPanelTitle")}</h1>
        <p className="auth-panel-description">
          {t(
            "verifyEmailSentTo",
            "Un code d'activation \u00e0 6 chiffres a \u00e9t\u00e9 envoy\u00e9 \u00e0",
          )}{" "}
          <strong dir="ltr">{pending.email}</strong>
        </p>

        <form onSubmit={verify} noValidate className="auth-panel-form">
          <div className="activation-code" dir="ltr">
            <label className="sr-only" htmlFor="code-activation">
              {t("otpCode")}
            </label>
            <InputOTP
              id="code-activation"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="[0-9]*"
              maxLength={6}
              value={code}
              aria-invalid={Boolean(feedback)}
              aria-describedby={feedback ? "activation-feedback" : undefined}
              onChange={(value) => {
                setCode(value);
                setFeedback("");
              }}
              autoFocus
            >
              <InputOTPGroup className="activation-slots">
                {Array.from({ length: 6 }, (_, index) => (
                  <InputOTPSlot key={index} index={index} />
                ))}
              </InputOTPGroup>
            </InputOTP>
          </div>
          {feedback && (
            <p id="activation-feedback" className="activation-feedback" role="alert">
              {feedback}
            </p>
          )}
          <button type="submit" className="btn btn-primary" disabled={busy}>
            {t("verifyEmailSubmit", "Activer mon compte")}
            {busy && <LoaderCircle className="motion-safe:animate-spin" size={16} aria-hidden />}
          </button>
        </form>

        <button type="button" className="activation-resend" onClick={resend} disabled={wait > 0}>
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
