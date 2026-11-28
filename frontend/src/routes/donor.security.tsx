import { createFileRoute } from "@tanstack/react-router";
import { useTranslation } from "react-i18next";

import { RoleGuard } from "@/components/role-guard";
import { AppShell } from "@/components/app-shell";
import { TwoFactorSettings } from "@/components/two-factor-settings";

export const Route = createFileRoute("/donor/security")({
  head: () => ({ meta: [{ title: "Sécurité — Idammen" }] }),
  component: () => (
    <RoleGuard role="DONNEUR">
      <SecurityPage />
    </RoleGuard>
  ),
});

function SecurityPage() {
  const { t } = useTranslation();
  return (
    <AppShell space="donor" title={t("security")} intro={t("securityIntro")}>
      <TwoFactorSettings />
    </AppShell>
  );
}
