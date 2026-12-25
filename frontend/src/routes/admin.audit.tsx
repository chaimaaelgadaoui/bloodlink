import { useCallback, useEffect, useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { useTranslation } from "react-i18next";
import { ChevronLeft, ChevronRight, Search } from "lucide-react";

import { adminApi, type AuditFilters } from "@/api/adminApi";
import type { AuditPage } from "@/api/models";
import { errorMessage } from "@/lib/errors";
import { formatDateTime } from "@/lib/format";
import { RoleGuard } from "@/components/role-guard";
import { AppShell, EmptyState, PageError, PageLoading } from "@/components/app-shell";

export const Route = createFileRoute("/admin/audit")({
  head: () => ({ meta: [{ title: "Journal d'audit — Idammen" }] }),
  component: () => (
    <RoleGuard role="ADMIN">
      <AdminAuditPage />
    </RoleGuard>
  ),
});

const PAGE_SIZE = 20;
const NO_FILTER = { donneurId: "", acteurId: "", depuis: "", jusqua: "" };

function AdminAuditPage() {
  const { t } = useTranslation();
  const [state, setState] = useState<"loading" | "error" | "ready">("loading");
  const [error, setError] = useState("");
  const [data, setData] = useState<AuditPage | null>(null);
  const [draft, setDraft] = useState(NO_FILTER);
  const [applied, setApplied] = useState(NO_FILTER);
  const [page, setPage] = useState(0);

  const load = useCallback(
    async (filters: typeof NO_FILTER, pageIndex: number) => {
      setState("loading");
      try {
        const query: AuditFilters = { ...filters, page: pageIndex, taille: PAGE_SIZE };
        setData(await adminApi.audit(query));
        setState("ready");
      } catch (e) {
        setError(errorMessage(e, t));
        setState("error");
      }
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  );

  useEffect(() => {
    void load(applied, page);
  }, [load, applied, page]);

  const lastPage = data ? Math.max(0, Math.ceil(data.total / data.taille) - 1) : 0;
  const set = (key: keyof typeof NO_FILTER) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setDraft((d) => ({ ...d, [key]: e.target.value }));

  return (
    <AppShell space="admin" title={t("adminAudit")} intro={t("adminAuditIntro")}>
      <section className="surface">
        <form
          className="audit-filters"
          onSubmit={(e) => {
            e.preventDefault();
            setPage(0);
            setApplied(draft);
          }}
        >
          <div className="field">
            <label htmlFor="audit-donneur">{t("adminAuditDonor")}</label>
            <input
              id="audit-donneur"
              type="number"
              min={1}
              value={draft.donneurId}
              onChange={set("donneurId")}
            />
          </div>
          <div className="field">
            <label htmlFor="audit-acteur">{t("adminAuditActor")}</label>
            <input
              id="audit-acteur"
              type="number"
              min={1}
              value={draft.acteurId}
              onChange={set("acteurId")}
            />
          </div>
          <div className="field">
            <label htmlFor="audit-depuis">{t("adminAuditFrom")}</label>
            <input
              id="audit-depuis"
              type="datetime-local"
              value={draft.depuis}
              onChange={set("depuis")}
            />
          </div>
          <div className="field">
            <label htmlFor="audit-jusqua">{t("adminAuditTo")}</label>
            <input
              id="audit-jusqua"
              type="datetime-local"
              value={draft.jusqua}
              onChange={set("jusqua")}
            />
          </div>
          <div className="audit-filter-actions">
            <button type="submit" className="btn btn-primary">
              <Search size={15} aria-hidden /> {t("adminAuditFilter")}
            </button>
            <button
              type="button"
              className="btn btn-outline"
              onClick={() => {
                setDraft(NO_FILTER);
                setPage(0);
                setApplied(NO_FILTER);
              }}
            >
              {t("adminAuditReset")}
            </button>
          </div>
        </form>
      </section>

      <section className="surface">
        <div className="surface-head">
          <h2 className="surface-title">{t("adminAuditCount", { count: data?.total ?? 0 })}</h2>
        </div>
        {state === "loading" && <PageLoading />}
        {state === "error" && (
          <PageError message={error} onRetry={() => void load(applied, page)} />
        )}
        {state === "ready" &&
          data &&
          (data.contenu.length === 0 ? (
            <EmptyState>{t("empty")}</EmptyState>
          ) : (
            <>
              <div className="table-scroll">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>{t("adminAuditDate")}</th>
                      <th>{t("adminAuditActorCol")}</th>
                      <th>{t("adminAuditAction")}</th>
                      <th>{t("adminAuditDonor")}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.contenu.map((l) => (
                      <tr key={l.id}>
                        <td>{formatDateTime(l.dateAcces)}</td>
                        <td>
                          <span className="status info">{l.acteurRole}</span> #{l.acteurId}
                        </td>
                        <td>{l.action}</td>
                        <td>#{l.donneurId}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <nav className="pager" aria-label={t("adminAuditPages")}>
                <button
                  type="button"
                  className="btn btn-outline btn-sm"
                  disabled={page === 0}
                  onClick={() => setPage((p) => p - 1)}
                >
                  <ChevronLeft size={14} aria-hidden /> {t("previous")}
                </button>
                <span>{t("adminAuditPage", { page: page + 1, total: lastPage + 1 })}</span>
                <button
                  type="button"
                  className="btn btn-outline btn-sm"
                  disabled={page >= lastPage}
                  onClick={() => setPage((p) => p + 1)}
                >
                  {t("next")} <ChevronRight size={14} aria-hidden />
                </button>
              </nav>
            </>
          ))}
      </section>
    </AppShell>
  );
}
