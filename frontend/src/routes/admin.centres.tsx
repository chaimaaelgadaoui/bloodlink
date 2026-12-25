import { useCallback, useEffect, useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { useForm, type Resolver } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";
import { MailPlus, Plus, Power, PowerOff, RefreshCw } from "lucide-react";

import { adminApi } from "@/api/adminApi";
import type { CompteCentre } from "@/api/models";
import { creationCentreSchema, type CreationCentreValues } from "@/api/validation";
import { errorMessage } from "@/lib/errors";
import { RoleGuard } from "@/components/role-guard";
import { AppShell, EmptyState, PageError, PageLoading } from "@/components/app-shell";

export const Route = createFileRoute("/admin/centres")({
  head: () => ({ meta: [{ title: "Comptes des centres — Idammen" }] }),
  component: () => (
    <RoleGuard role="ADMIN">
      <AdminCentresPage />
    </RoleGuard>
  ),
});

const EMPTY: CreationCentreValues = {
  nom: "",
  email: "",
  adresse: "",
  ville: "",
  latitude: "",
  longitude: "",
  telephone: "",
};

function AdminCentresPage() {
  const { t } = useTranslation();
  const [state, setState] = useState<"loading" | "error" | "ready">("loading");
  const [error, setError] = useState("");
  const [centres, setCentres] = useState<CompteCentre[]>([]);
  const [query, setQuery] = useState("");
  const [creating, setCreating] = useState(false);
  const [busyId, setBusyId] = useState<number | null>(null);

  const form = useForm<CreationCentreValues>({
    resolver: zodResolver(creationCentreSchema) as unknown as Resolver<CreationCentreValues>,
    defaultValues: EMPTY,
  });
  const errors = form.formState.errors;

  const load = useCallback(async () => {
    setState("loading");
    try {
      setCentres(await adminApi.centres());
      setState("ready");
    } catch (e) {
      setError(errorMessage(e, t));
      setState("error");
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const onSubmit = form.handleSubmit(async (values) => {
    try {
      const created = await adminApi.creer(values);
      setCentres(await adminApi.centres());
      setState("ready");
      toast.success(t("adminCentreCreated", { email: created.email }));
      form.reset(EMPTY);
      setCreating(false);
    } catch (e) {
      toast.error(errorMessage(e, t));
    }
  });

  async function toggle(c: CompteCentre) {
    setBusyId(c.id);
    try {
      const updated = await adminApi.changerStatut(c.id, !c.actif);
      setCentres((list) => list.map((x) => (x.id === c.id ? updated : x)));
      toast.success(t(updated.actif ? "adminCentreReactivated" : "adminCentreDeactivated"));
    } catch (e) {
      toast.error(errorMessage(e, t));
    } finally {
      setBusyId(null);
    }
  }

  async function resend(c: CompteCentre) {
    setBusyId(c.id);
    try {
      await adminApi.renvoyerActivation(c.id);
      toast.success(t("adminActivationSent", { email: c.email }));
    } catch (e) {
      toast.error(errorMessage(e, t));
    } finally {
      setBusyId(null);
    }
  }

  const shown = centres.filter((c) =>
    `${c.nom} ${c.email} ${c.ville ?? ""}`.toLowerCase().includes(query.trim().toLowerCase()),
  );

  const field = (
    name: keyof CreationCentreValues,
    label: string,
    props: React.InputHTMLAttributes<HTMLInputElement> = {},
  ) => (
    <div className="field">
      <label htmlFor={`centre-${name}`}>{label}</label>
      <input id={`centre-${name}`} {...props} {...form.register(name)} />
      {errors[name] && (
        <span className="field-error">{t(String(errors[name]?.message ?? "required"))}</span>
      )}
    </div>
  );

  return (
    <AppShell
      space="admin"
      title={t("adminCentres")}
      intro={t("adminCentresIntro")}
      actions={
        <button
          type="button"
          className="btn btn-primary"
          disabled={state !== "ready"}
          onClick={() => setCreating((v) => !v)}
        >
          <Plus size={16} aria-hidden /> {t("adminNewCentre")}
        </button>
      }
    >
      {creating && (
        <section className="surface" aria-label={t("adminNewCentre")}>
          <div className="surface-head">
            <h2 className="surface-title">{t("adminNewCentre")}</h2>
          </div>
          <p className="page-intro" style={{ marginTop: 0 }}>
            {t("adminNewCentreHint")}
          </p>
          <form onSubmit={onSubmit} noValidate style={{ display: "grid", gap: 16 }}>
            <div className="form-grid">
              {field("nom", t("adminCentreName"))}
              {field("email", t("adminCentreEmail"), { type: "email", autoComplete: "off" })}
              {field("ville", t("city"))}
              {field("adresse", t("adminCentreAddress"))}
              {field("latitude", t("adminLatitude"), { type: "number", step: "any" })}
              {field("longitude", t("adminLongitude"), { type: "number", step: "any" })}
              {field("telephone", t("adminCentrePhone"), { type: "tel" })}
            </div>
            <div style={{ display: "flex", gap: 10 }}>
              <button
                type="submit"
                className="btn btn-primary"
                disabled={form.formState.isSubmitting}
              >
                <MailPlus size={16} aria-hidden /> {t("adminCreateAndInvite")}
              </button>
              <button type="button" className="btn btn-outline" onClick={() => setCreating(false)}>
                {t("cancel")}
              </button>
            </div>
          </form>
        </section>
      )}

      <section className="surface">
        <div className="surface-head">
          <h2 className="surface-title">{t("adminCentreList", { count: centres.length })}</h2>
          <div className="admin-tools">
            <input
              type="search"
              className="admin-search"
              placeholder={t("adminSearch")}
              aria-label={t("adminSearch")}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
            />
            <button type="button" className="btn btn-outline btn-sm" onClick={() => void load()}>
              <RefreshCw size={14} aria-hidden /> {t("refresh")}
            </button>
          </div>
        </div>

        {state === "loading" && <PageLoading />}
        {state === "error" && <PageError message={error} onRetry={() => void load()} />}
        {state === "ready" &&
          (shown.length === 0 ? (
            <EmptyState>{t("empty")}</EmptyState>
          ) : (
            <div className="table-scroll">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>{t("adminCentreName")}</th>
                    <th>{t("city")}</th>
                    <th>{t("email")}</th>
                    <th>{t("status")}</th>
                    <th>{t("actions")}</th>
                  </tr>
                </thead>
                <tbody>
                  {shown.map((c) => (
                    <tr key={c.id} data-testid={`centre-${c.id}`}>
                      <td>
                        <strong>{c.nom}</strong>
                      </td>
                      <td>{c.ville ?? "—"}</td>
                      <td dir="ltr">{c.email}</td>
                      <td>
                        <span className={`status ${c.actif ? "good" : "muted"}`}>
                          {c.actif ? t("adminActive") : t("adminInactive")}
                        </span>
                        {!c.emailVerifie && (
                          <span className="status warn" style={{ marginInlineStart: 6 }}>
                            {t("adminPendingActivation")}
                          </span>
                        )}
                      </td>
                      <td>
                        <div className="admin-actions">
                          {!c.emailVerifie && (
                            <button
                              type="button"
                              className="btn btn-outline btn-sm"
                              disabled={busyId === c.id}
                              onClick={() => void resend(c)}
                            >
                              <MailPlus size={14} aria-hidden /> {t("adminResend")}
                            </button>
                          )}
                          <button
                            type="button"
                            className="btn btn-outline btn-sm"
                            disabled={busyId === c.id}
                            onClick={() => void toggle(c)}
                          >
                            {c.actif ? (
                              <PowerOff size={14} aria-hidden />
                            ) : (
                              <Power size={14} aria-hidden />
                            )}{" "}
                            {c.actif ? t("adminDeactivate") : t("adminReactivate")}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ))}
      </section>
    </AppShell>
  );
}
