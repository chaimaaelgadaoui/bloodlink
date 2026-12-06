import { Link } from "@tanstack/react-router";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";

import dropArtwork from "@/assets/idammen-orbit-drop.webp";
import { DonationVerse } from "./donation-verse";

export function AuthLayout({
  title,
  description,
  stage,
  children,
}: {
  title: string;
  description: string;
  stage?: "register" | "verify";
  children: ReactNode;
}) {
  const { t } = useTranslation();
  return (
    <main className="auth-main public-pattern" data-stage={stage}>
      <div className="auth-art">
        <nav aria-label={t("mainNav")} className="public-crumbs">
          <Link to="/">{t("home")}</Link>
          {stage && (
            <>
              <span aria-hidden>/</span>
              {stage === "verify" ? (
                <>
                  <Link to="/register">{t("register")}</Link>
                  <span aria-hidden>/</span>
                  <span aria-current="page">{t("otpCode")}</span>
                </>
              ) : (
                <span aria-current="page">{t("register")}</span>
              )}
            </>
          )}
        </nav>
        <p className="editorial-title">{title}</p>
        {!stage && <p className="auth-description">{description}</p>}
        {stage === "verify" && (
          <div className="auth-illustration">
            <img src={dropArtwork} alt="" width={507} height={740} />
            <DonationVerse />
          </div>
        )}
        {stage && (
          <ol className="auth-steps">
            <li
              aria-current={stage === "register" ? "step" : undefined}
              data-complete={stage === "verify"}
            >
              {t("register")}
            </li>
            <li aria-current={stage === "verify" ? "step" : undefined}>{t("otpCode")}</li>
          </ol>
        )}
      </div>
      <div className="auth-panel">{children}</div>
    </main>
  );
}
