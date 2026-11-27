import { useCallback, useEffect, useState } from "react";
import { QRCodeSVG } from "qrcode.react";
import { ShieldCheck, ShieldOff } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { twoFactorApi, type TwoFactorSetup, type TwoFactorStatus } from "@/api/twoFactorApi";
import { errorMessage } from "@/lib/errors";
import { PageError, PageLoading } from "@/components/app-shell";

const card: React.CSSProperties = {
  background: "var(--card)",
  border: "1px solid var(--border)",
  borderRadius: 8,
  padding: 20,
  display: "grid",
  gap: 16,
  maxWidth: 560,
};

/** Code de l'appli (6 chiffres) ou code de secours (XXXXX-XXXXX). */
export const TOTP_OR_BACKUP = /^(\d{6}|[A-Za-z0-9]{5}-?[A-Za-z0-9]{5})$/;

function CodeInput({
  id,
  value,
  onChange,
}: {
  id: string;
  value: string;
  onChange: (v: string) => void;
}) {
  const { t } = useTranslation();
  return (
    <div className="field">
      <label htmlFor={id}>{t("twoFactorCode")}</label>
      <input
        id={id}
        inputMode="numeric"
        autoComplete="one-time-code"
        maxLength={11}
        dir="ltr"
        placeholder="000000"
        value={value}
        onChange={(e) => onChange(e.target.value.trim())}
        style={{ fontSize: 22, letterSpacing: 6, textAlign: "center" }}
      />
    </div>
  );
}

/** Codes de secours : affichés une seule fois, juste après l'activation. */
export function BackupCodesPanel({
  codes,
  onDone,
  doneLabel,
}: {
  codes: string[];
  onDone: () => void;
  doneLabel?: string;
}) {
  const { t } = useTranslation();
  return (
    <section style={card} aria-labelledby="backup-title">
      <h2 id="backup-title" style={{ margin: 0, fontSize: 18 }}>
        {t("twoFactorBackupTitle")}
      </h2>
      <p style={{ margin: 0, color: "var(--muted-foreground)" }}>{t("twoFactorBackupHelp")}</p>
      <ul
        dir="ltr"
        data-testid="backup-codes"
        style={{
          display: "grid",
          gridTemplateColumns: "repeat(2, 1fr)",
          gap: 8,
          padding: 0,
          margin: 0,
          listStyle: "none",
          fontFamily: "monospace",
          fontSize: 16,
        }}
      >
        {codes.map((c) => (
          <li key={c}>{c}</li>
        ))}
      </ul>
      <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
        <button
          type="button"
          className="btn btn-outline"
          onClick={() => void navigator.clipboard?.writeText(codes.join("\n"))}
        >
          {t("twoFactorCopy")}
        </button>
        <button type="button" className="btn btn-primary" onClick={onDone}>
          {doneLabel ?? t("twoFactorBackupDone")}
        </button>
      </div>
    </section>
  );
}

/** Étapes + QR code + clé à saisir à la main (activation depuis la page Sécurité ou à la 1re connexion). */
export function QrSetup({ setup }: { setup: TwoFactorSetup }) {
  const { t } = useTranslation();
  return (
    <>
      <ol style={{ margin: 0, paddingInlineStart: 20, display: "grid", gap: 6 }}>
        <li>{t("twoFactorStep1")}</li>
        <li>{t("twoFactorStep2")}</li>
        <li>{t("twoFactorStep3")}</li>
      </ol>
      <div style={{ background: "#fff", padding: 12, borderRadius: 8, justifySelf: "center" }}>
        <QRCodeSVG value={setup.lienOtpauth} size={196} aria-label={t("twoFactorQr")} />
      </div>
      <p style={{ margin: 0, fontSize: 14, color: "var(--muted-foreground)" }}>
        {t("twoFactorManual")}{" "}
        <code dir="ltr" style={{ wordBreak: "break-all" }}>
          {setup.secret}
        </code>
      </p>
    </>
  );
}

/** Activation / désactivation de l'application d'authentification (page « Sécurité »). */
export function TwoFactorSettings() {
  const { t } = useTranslation();
  const [state, setState] = useState<"loading" | "error" | "ready">("loading");
  const [error, setError] = useState("");
  const [status, setStatus] = useState<TwoFactorStatus | null>(null);
  const [setup, setSetup] = useState<TwoFactorSetup | null>(null);
  const [backupCodes, setBackupCodes] = useState<string[] | null>(null);
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setState("loading");
    try {
      setStatus(await twoFactorApi.status());
      setState("ready");
    } catch (e) {
      setError(errorMessage(e, t));
      setState("error");
    }
  }, [t]);

  useEffect(() => {
    void load();
  }, [load]);

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    try {
      await action();
    } catch (e) {
      toast.error(errorMessage(e, t));
    } finally {
      setBusy(false);
      setCode("");
    }
  };

  const start = () => run(async () => setSetup(await twoFactorApi.setup()));

  const activate = (event: React.FormEvent) => {
    event.preventDefault();
    if (!/^\d{6}$/.test(code)) {
      toast.error(t("otpInvalid"));
      return;
    }
    void run(async () => {
      const { codesSecours } = await twoFactorApi.activate(code);
      setBackupCodes(codesSecours);
      setSetup(null);
      setStatus({ active: true, codesSecoursRestants: codesSecours.length });
      toast.success(t("twoFactorEnabled"));
    });
  };

  const deactivate = (event: React.FormEvent) => {
    event.preventDefault();
    if (!TOTP_OR_BACKUP.test(code)) {
      toast.error(t("twoFactorCodeInvalid"));
      return;
    }
    void run(async () => {
      await twoFactorApi.deactivate(code);
      setBackupCodes(null);
      setStatus({ active: false, codesSecoursRestants: 0 });
      toast.success(t("twoFactorDisabled"));
    });
  };

  if (state === "loading") return <PageLoading />;
  if (state === "error" || !status)
    return <PageError message={error} onRetry={() => void load()} />;

  // Codes de secours : affichés une seule fois, juste après l'activation
  if (backupCodes)
    return <BackupCodesPanel codes={backupCodes} onDone={() => setBackupCodes(null)} />;

  if (status.active) {
    return (
      <section style={card}>
        <p style={{ margin: 0, display: "flex", gap: 8, alignItems: "center", fontWeight: 700 }}>
          <ShieldCheck size={22} aria-hidden style={{ color: "var(--primary)" }} />{" "}
          {t("twoFactorOn")}
        </p>
        <p style={{ margin: 0, color: "var(--muted-foreground)" }}>
          {t("twoFactorBackupLeft")} : <strong>{status.codesSecoursRestants}</strong>
        </p>
        <form onSubmit={deactivate} noValidate style={{ display: "grid", gap: 12 }}>
          <p style={{ margin: 0 }}>{t("twoFactorDisableHelp")}</p>
          <CodeInput id="code-off" value={code} onChange={setCode} />
          <button type="submit" className="btn btn-outline" disabled={busy}>
            {t("twoFactorDisable")}
          </button>
        </form>
      </section>
    );
  }

  if (setup) {
    return (
      <section style={card}>
        <QrSetup setup={setup} />
        <form onSubmit={activate} noValidate style={{ display: "grid", gap: 12 }}>
          <CodeInput
            id="code-on"
            value={code}
            onChange={(v) => setCode(v.replace(/\D/g, "").slice(0, 6))}
          />
          <button type="submit" className="btn btn-primary" disabled={busy}>
            {t("twoFactorActivate")}
          </button>
        </form>
      </section>
    );
  }

  return (
    <section style={card}>
      <p style={{ margin: 0, display: "flex", gap: 8, alignItems: "center", fontWeight: 700 }}>
        <ShieldOff size={22} aria-hidden /> {t("twoFactorOff")}
      </p>
      <p style={{ margin: 0, color: "var(--muted-foreground)" }}>{t("twoFactorIntro")}</p>
      <button
        type="button"
        className="btn btn-primary"
        onClick={() => void start()}
        disabled={busy}
      >
        {t("twoFactorStart")}
      </button>
    </section>
  );
}
