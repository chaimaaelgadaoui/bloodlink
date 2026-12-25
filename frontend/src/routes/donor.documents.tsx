import { useCallback, useEffect, useRef, useState } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { Download, Eye, FileImage, FileText, Upload } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { Dialog, DialogContent, DialogTitle, DialogTrigger } from "@/components/ui/dialog";
import { documentApi, documentProblem, saveBlob } from "@/api/documentApi";
import type { DocumentDonneur } from "@/api/models";
import { errorMessage } from "@/lib/errors";
import { formatDateTime } from "@/lib/format";
import { RoleGuard } from "@/components/role-guard";
import { AppShell, EmptyState, PageError, PageLoading } from "@/components/app-shell";

export const Route = createFileRoute("/donor/documents")({
  head: () => ({ meta: [{ title: "Mes documents — Idammen" }] }),
  component: () => (
    <RoleGuard role="DONNEUR">
      <DonorDocumentsPage />
    </RoleGuard>
  ),
});

/** 1 234 567 octets -> « 1,2 Mo ». */
function formatSize(bytes: number, locale: string) {
  const units = ["o", "Ko", "Mo"];
  let value = bytes;
  let unit = 0;
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024;
    unit += 1;
  }
  const digits = unit === 0 ? 0 : 1;
  return `${value.toLocaleString(locale, { maximumFractionDigits: digits })} ${units[unit]}`;
}

function DonorDocumentsPage() {
  const { t, i18n } = useTranslation();
  const [state, setState] = useState<"loading" | "error" | "ready">("loading");
  const [error, setError] = useState("");
  const [documents, setDocuments] = useState<DocumentDonneur[]>([]);
  const [uploading, setUploading] = useState(false);
  const [downloadingId, setDownloadingId] = useState<number | null>(null);
  const [preview, setPreview] = useState<DocumentDonneur | null>(null);
  const [previewUrl, setPreviewUrl] = useState("");
  const [previewError, setPreviewError] = useState(false);
  const uploadPending = useRef(false);
  const previewOrigin = useRef<DOMRect | null>(null);
  const previewPanel = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLInputElement>(null);

  const load = useCallback(async () => {
    setState("loading");
    try {
      setDocuments(await documentApi.list());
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

  useEffect(() => {
    if (!preview) return;
    let active = true;
    let objectUrl: string | undefined;
    void documentApi
      .download(preview)
      .then((blob) => {
        if (!active) return;
        if (blob.type !== "image/png" && blob.type !== "image/jpeg") {
          setPreviewError(true);
          return;
        }
        objectUrl = URL.createObjectURL(blob);
        setPreviewUrl(objectUrl);
      })
      .catch(() => {
        if (active) setPreviewError(true);
      });
    return () => {
      active = false;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [preview]);

  async function upload(file: File) {
    if (uploadPending.current) return;
    const problem = documentProblem(file);
    if (problem) {
      toast.error(t(problem));
      return;
    }
    uploadPending.current = true;
    setUploading(true);
    try {
      const doc = await documentApi.upload(file);
      setDocuments((list) => [doc, ...list]);
      toast.success(t("documentUploaded"));
    } catch (e) {
      toast.error(errorMessage(e, t));
    } finally {
      uploadPending.current = false;
      setUploading(false);
      if (input.current) input.current.value = "";
    }
  }

  async function download(doc: DocumentDonneur) {
    setDownloadingId(doc.id);
    try {
      saveBlob(await documentApi.download(doc), doc.nomOriginal);
    } catch (e) {
      toast.error(errorMessage(e, t));
    } finally {
      setDownloadingId(null);
    }
  }

  return (
    <AppShell space="donor" title={t("documents")} intro={t("documentsIntro")}>
      {state === "loading" && <PageLoading />}
      {state === "error" && <PageError message={error} onRetry={() => void load()} />}
      {state === "ready" && (
        <div style={{ display: "grid", gap: 20 }}>
          <section
            className="surface document-upload"
            aria-busy={uploading}
            onDragOver={(event) => {
              if (event.dataTransfer.types.includes("Files")) event.preventDefault();
            }}
            onDrop={(event) => {
              if (!event.dataTransfer.types.includes("Files")) return;
              event.preventDefault();
              const file = event.dataTransfer.files[0];
              if (file) void upload(file);
            }}
          >
            <h2 className="surface-title" style={{ marginBottom: 6 }}>
              {t("documentAddTitle")}
            </h2>
            <p style={{ margin: "0 0 14px", fontSize: 14, color: "var(--muted-foreground)" }}>
              {t("documentRules")}
            </p>
            <input
              ref={input}
              id="document-file"
              type="file"
              accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg"
              hidden
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (file) void upload(file);
              }}
            />
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => input.current?.click()}
              disabled={uploading}
            >
              <Upload size={16} aria-hidden /> {uploading ? t("loading") : t("documentChoose")}
            </button>
            {uploading && <progress className="document-progress" aria-label={t("loading")} />}
          </section>

          <section className="surface">
            <h2 className="surface-title" style={{ marginBottom: 14 }}>
              {t("documentListTitle")}
            </h2>
            {documents.length === 0 ? (
              <div className="document-stack">
                <FileText size={38} aria-hidden />
                <EmptyState>{t("documentNone")}</EmptyState>
              </div>
            ) : (
              <ul
                aria-label={t("documentListTitle")}
                style={{ listStyle: "none", margin: 0, padding: 0, display: "grid", gap: 10 }}
              >
                {documents.map((doc) => {
                  const Icon = doc.typeMime === "application/pdf" ? FileText : FileImage;
                  return (
                    <li
                      key={doc.id}
                      className="document-row"
                      style={{
                        display: "flex",
                        alignItems: "center",
                        gap: 12,
                        flexWrap: "wrap",
                        border: "1px solid var(--border)",
                        borderRadius: 8,
                        padding: "12px 14px",
                      }}
                    >
                      <Icon
                        size={22}
                        aria-hidden
                        style={{ color: "var(--primary)", flexShrink: 0 }}
                      />
                      <div style={{ flex: "1 1 200px", minWidth: 0 }}>
                        <strong
                          dir="auto"
                          style={{ display: "block", overflowWrap: "anywhere", fontSize: 15 }}
                        >
                          {doc.nomOriginal}
                        </strong>
                        <small style={{ color: "var(--muted-foreground)" }}>
                          {formatSize(doc.taille, i18n.language)} · {formatDateTime(doc.dateDepot)}
                        </small>
                      </div>
                      {doc.typeMime !== "application/pdf" && (
                        <Dialog
                          open={preview?.id === doc.id}
                          onOpenChange={(open) => {
                            setPreviewUrl("");
                            setPreviewError(false);
                            setPreview(open ? doc : null);
                          }}
                        >
                          <DialogTrigger asChild>
                            <button
                              type="button"
                              className="btn btn-outline"
                              onClick={(event) => {
                                previewOrigin.current =
                                  event.currentTarget.closest("li")?.getBoundingClientRect() ??
                                  null;
                              }}
                            >
                              <Eye size={16} aria-hidden /> {t("documentPreview")}
                            </button>
                          </DialogTrigger>
                          <DialogContent
                            className="spatial-dialog"
                            aria-describedby={undefined}
                            ref={previewPanel}
                            onOpenAutoFocus={() => {
                              const panel = previewPanel.current;
                              const first = previewOrigin.current;
                              if (
                                !panel ||
                                !first ||
                                matchMedia("(prefers-reduced-motion: reduce)").matches
                              )
                                return;
                              const last = panel.getBoundingClientRect();
                              if (!last.width || !last.height) return;
                              panel.animate(
                                [
                                  {
                                    transform: `translate(${first.left + (first.width - last.width) / 2 - last.left}px, ${first.top + (first.height - last.height) / 2 - last.top}px) scale(${Math.min(first.width / last.width, 1)}, ${Math.max(0.35, Math.min(first.height / last.height, 1))})`,
                                  },
                                  { transform: "none" },
                                ],
                                { duration: 360, easing: "cubic-bezier(.23,1,.36,1)" },
                              );
                            }}
                          >
                            <DialogTitle dir="auto">{doc.nomOriginal}</DialogTitle>
                            {previewUrl ? (
                              <img src={previewUrl} alt={doc.nomOriginal} />
                            ) : (
                              <p role="status">{t(previewError ? "error" : "loading")}</p>
                            )}
                          </DialogContent>
                        </Dialog>
                      )}
                      <button
                        type="button"
                        className="btn btn-outline"
                        onClick={() => void download(doc)}
                        disabled={downloadingId === doc.id}
                        aria-label={`${t("documentDownload")} ${doc.nomOriginal}`}
                      >
                        <Download size={16} aria-hidden /> {t("documentDownload")}
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </section>
        </div>
      )}
    </AppShell>
  );
}
