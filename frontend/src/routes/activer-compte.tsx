import { useState } from "react";
import { Link, createFileRoute, useNavigate } from "@tanstack/react-router";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Eye, EyeOff } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { authApi } from "@/api/authApi";
import { activationSchema } from "@/api/validation";
import { errorMessage } from "@/lib/errors";
import { AuthLayout } from "@/components/auth-layout";
import { SiteHeader } from "@/components/site-header";

export const Route = createFileRoute("/activer-compte")({
  head: () => ({ meta: [{ title: "Activation du compte — Idammen" }] }),
  validateSearch: (search: Record<string, unknown>): { token?: string } =>
    typeof search["token"] === "string" ? { token: search["token"] } : {},
  component: ActivationPage,
});

type Values = { password: string; confirm: string };

/** Le centre choisit son mot de passe avec le lien reçu par e-mail de l'administrateur. */
function ActivationPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { token } = Route.useSearch();
  const [show, setShow] = useState(false);
  const form = useForm<Values>({
    resolver: zodResolver(activationSchema),
    defaultValues: { password: "", confirm: "" },
  });
  const errors = form.formState.errors;

  const onSubmit = form.handleSubmit(async (values) => {
    if (!token) return;
    try {
      await authApi.activerCompte(token, values.password);
      toast.success(t("activationDone"));
      void navigate({ to: "/login", search: { espace: "centre" }, replace: true });
    } catch (e) {
      toast.error(errorMessage(e, t));
    }
  });

  return (
    <>
      <SiteHeader />
      <AuthLayout title={t("activationTitle")} description={t("activationDescription")}>
        {!token ? (
          <div role="alert" className="alert-banner">
            <p style={{ margin: 0 }}>{t("activationMissing")}</p>
            <Link
              to="/login"
              search={{ espace: "centre" }}
              className="btn btn-outline"
              style={{ marginTop: 12 }}
            >
              {t("login")}
            </Link>
          </div>
        ) : (
          <form onSubmit={onSubmit} noValidate style={{ display: "grid", gap: 16 }}>
            <h1 style={{ fontSize: 24, fontWeight: 800, margin: "0 0 4px" }}>
              {t("activationTitle")}
            </h1>
            <div className="field">
              <label htmlFor="new-password">{t("password")}</label>
              <div style={{ position: "relative" }}>
                <input
                  id="new-password"
                  type={show ? "text" : "password"}
                  autoComplete="new-password"
                  style={{ width: "100%" }}
                  {...form.register("password")}
                />
                <button
                  type="button"
                  className="copy-btn"
                  style={{ position: "absolute", insetInlineEnd: 6, top: 8 }}
                  aria-label={show ? t("hidePassword", "Masquer") : t("showPassword", "Afficher")}
                  onClick={() => setShow((v) => !v)}
                >
                  {show ? <EyeOff size={14} aria-hidden /> : <Eye size={14} aria-hidden />}
                </button>
              </div>
              {errors.password && (
                <span className="field-error">{t(errors.password.message ?? "passwordRules")}</span>
              )}
            </div>
            <div className="field">
              <label htmlFor="confirm-password">{t("confirmPassword")}</label>
              <input
                id="confirm-password"
                type={show ? "text" : "password"}
                autoComplete="new-password"
                {...form.register("confirm")}
              />
              {errors.confirm && (
                <span className="field-error">
                  {t(errors.confirm.message ?? "passwordMismatch")}
                </span>
              )}
            </div>
            <button
              type="submit"
              className="btn btn-primary"
              disabled={form.formState.isSubmitting}
            >
              {t("activationSubmit")}
            </button>
          </form>
        )}
      </AuthLayout>
    </>
  );
}
