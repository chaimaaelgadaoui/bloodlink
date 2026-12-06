import { useState } from "react";
import { ArrowLeft, Eye, EyeOff, LoaderCircle } from "lucide-react";
import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useForm, type Resolver } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { authApi } from "@/api/authApi";
import { ApiError } from "@/api/client";
import { registerSchema } from "@/api/validation";
import { cities, bloodGroups } from "@/api/models";
import { errorMessage } from "@/lib/errors";
import { AuthLayout } from "@/components/auth-layout";
import { SiteHeader } from "@/components/site-header";

export const Route = createFileRoute("/register")({
  head: () => ({
    meta: [
      { title: "Devenir donneur — Idammen" },
      {
        name: "description",
        content: "Créez votre compte donneur Idammen et rejoignez la solidarité marocaine.",
      },
      { property: "og:title", content: "Devenir donneur — Idammen" },
      {
        property: "og:description",
        content: "Rejoignez les donneurs qui font battre le cœur du Maroc.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary_large_image" },
    ],
  }),
  component: RegisterPage,
});

type RegisterValues = {
  nom: string;
  email: string;
  telephone: string;
  password: string;
  groupeSanguin: string;
  dateNaissance: string;
  poids: string;
  latitude: string;
  longitude: string;
};

function RegisterPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [showPassword, setShowPassword] = useState(false);
  const form = useForm<RegisterValues>({
    // Cast: le formulaire manipule des strings (inputs HTML), le schéma Zod
    // les convertit/valide (nombre, enum). Les deux types diffèrent volontairement.
    resolver: zodResolver(registerSchema) as unknown as Resolver<RegisterValues>,
    defaultValues: {
      nom: "",
      email: "",
      telephone: "",
      password: "",
      groupeSanguin: "",
      dateNaissance: "",
      poids: "",
      latitude: String(cities[0]?.latitude ?? ""),
      longitude: String(cities[0]?.longitude ?? ""),
    },
  });
  const errors = form.formState.errors;

  const onSubmit = form.handleSubmit(async (values) => {
    try {
      // Compte créé : on vérifie l'adresse e-mail avec le code reçu, puis on enregistre le profil.
      await authApi.register(values);
      // [SCRUM-249] Le compte doit d'abord etre active avec le code recu par e-mail.
      void navigate({ to: "/verify-email" as "/" });
    } catch (e) {
      // [SCRUM-246] E-mail deja pris (409) : message clair et traduit, au lieu du texte brut du backend
      if (e instanceof ApiError && e.status === 409) {
        form.setError("email", { message: "emailTaken" }, { shouldFocus: true });
      } else {
        toast.error(errorMessage(e, t));
      }
    }
  });

  return (
    <>
      <SiteHeader />
      <AuthLayout
        stage="register"
        title={t("registerTitle")}
        description={t("registerDescription")}
      >
        <h1 style={{ fontSize: 24, fontWeight: 800 }}>{t("register")}</h1>
        <p style={{ fontSize: 12, color: "var(--muted-foreground)", marginTop: 6 }}>
          {t("registerDescription")}
        </p>
        <form onSubmit={onSubmit} noValidate style={{ display: "grid", gap: 16, marginTop: 20 }}>
          <div className="form-grid">
            <div className="field">
              <label htmlFor="nom">{t("name")}</label>
              <input id="nom" autoComplete="name" {...form.register("nom")} />
              {errors.nom && (
                <span className="field-error">{t(errors.nom.message ?? "invalid")}</span>
              )}
            </div>
            <div className="field">
              <label htmlFor="email">{t("email")}</label>
              <input
                id="email"
                type="email"
                autoComplete="email"
                aria-invalid={Boolean(errors.email)}
                aria-describedby={errors.email ? "register-email-error" : undefined}
                {...form.register("email")}
              />
              {errors.email && (
                <span id="register-email-error" className="field-error" role="alert">
                  {t(errors.email.message ?? "invalid")}
                </span>
              )}
            </div>
            <div className="field">
              <label htmlFor="telephone">{t("phone")}</label>
              <input
                id="telephone"
                type="tel"
                autoComplete="tel"
                placeholder="+212 6 12 34 56 78"
                {...form.register("telephone")}
              />
              {errors.telephone && (
                <span className="field-error">{t(errors.telephone.message ?? "invalid")}</span>
              )}
            </div>
            <div className="field">
              <label htmlFor="dateNaissance">{t("birthDate")}</label>
              <input id="dateNaissance" type="date" {...form.register("dateNaissance")} />
              {errors.dateNaissance && (
                <span className="field-error">{t(errors.dateNaissance.message ?? "invalid")}</span>
              )}
            </div>
            <div className="field">
              <label htmlFor="groupeSanguin">{t("bloodGroup")}</label>
              <select id="groupeSanguin" {...form.register("groupeSanguin")}>
                <option value="">—</option>
                {bloodGroups.map((g) => (
                  <option key={g} value={g}>
                    {g}
                  </option>
                ))}
              </select>
              {errors.groupeSanguin && (
                <span className="field-error">{t(errors.groupeSanguin.message ?? "invalid")}</span>
              )}
            </div>
            <div className="field">
              <label htmlFor="poids">{t("weight")}</label>
              <input id="poids" type="number" min={1} {...form.register("poids")} />
              {errors.poids && (
                <span className="field-error">{t(errors.poids.message ?? "invalid")}</span>
              )}
            </div>
            <div className="field">
              <label htmlFor="city">{t("city")}</label>
              <select
                id="city"
                onChange={(e) => {
                  const city = cities.find((c) => c.key === e.target.value);
                  if (city) {
                    form.setValue("latitude", String(city.latitude));
                    form.setValue("longitude", String(city.longitude));
                  }
                }}
              >
                {cities.map((c) => (
                  <option key={c.key} value={c.key}>
                    {t(c.key)}
                  </option>
                ))}
              </select>
            </div>
            <div className="field form-wide">
              <label htmlFor="password">{t("password")}</label>
              <div className="password-control">
                <input
                  id="password"
                  type={showPassword ? "text" : "password"}
                  autoComplete="new-password"
                  aria-invalid={Boolean(errors.password)}
                  aria-describedby="password-hint"
                  {...form.register("password")}
                />
                <button
                  type="button"
                  aria-label={t("showPassword")}
                  aria-pressed={showPassword}
                  onClick={() => setShowPassword((visible) => !visible)}
                >
                  {showPassword ? <EyeOff size={16} aria-hidden /> : <Eye size={16} aria-hidden />}
                </button>
              </div>
              <small
                id="password-hint"
                className={errors.password ? "field-error" : "registration-note"}
              >
                {t(errors.password?.message ?? "invalidPassword")}
              </small>
            </div>
          </div>
          <small className="registration-note">
            {t("consent")} · {t("demoHint")}
          </small>
          <div className="registration-actions">
            <button
              type="submit"
              className="btn btn-primary"
              disabled={form.formState.isSubmitting}
            >
              {t("createAccount")}
              {form.formState.isSubmitting && (
                <LoaderCircle className="motion-safe:animate-spin" size={16} aria-hidden />
              )}
            </button>
            <Link to="/" className="back-home">
              <ArrowLeft size={15} aria-hidden />
              {t("backHome")}
            </Link>
          </div>
          <p style={{ fontSize: 12, color: "var(--muted-foreground)" }}>
            {t("hasAccount")}{" "}
            <Link to="/login" style={{ color: "var(--primary)", fontWeight: 700 }}>
              {t("login")}
            </Link>
          </p>
        </form>
      </AuthLayout>
    </>
  );
}
