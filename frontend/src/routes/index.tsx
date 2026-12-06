import { createFileRoute, Link } from "@tanstack/react-router";
import { useTranslation } from "react-i18next";
import {
  ArrowRight,
  Bell,
  Building2,
  CheckCircle2,
  Gift,
  HandHeart,
  ShieldCheck,
} from "lucide-react";

import { HeroArtwork } from "@/components/hero-artwork";
import { SiteHeader } from "@/components/site-header";
import { SiteFooter } from "@/components/site-footer";
import { MapView } from "@/components/map/map-view";
import { cities, bloodGroups } from "@/api/models";
import { ReserveCard } from "@/components/reserves/reserve-card";
import { useReserves } from "@/hooks/use-reserves";
import { nationalReserves, worstLevel } from "@/lib/reserves";
import { stockLevel } from "@/lib/stock";

export const Route = createFileRoute("/")({
  head: () => ({
    meta: [
      { title: "Idammen — Donner son sang, donner la vie" },
      {
        name: "description",
        content:
          "Idammen relie les donneurs de sang aux centres de transfusion du Maroc : alertes urgentes, profil donneur, fidélité et stocks des centres.",
      },
      { property: "og:title", content: "Idammen — Donner son sang, donner la vie" },
      {
        property: "og:description",
        content: "Ensemble, relions les donneurs aux centres de transfusion du Maroc.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary_large_image" },
    ],
  }),
  component: Home,
});

const COMPAT: { group: string; gives: string; receives: string }[] = [
  { group: "O-", gives: "allGroups", receives: "O-" },
  { group: "O+", gives: "O+, A+, B+, AB+", receives: "O+, O-" },
  { group: "A-", gives: "A+, A-, AB+, AB-", receives: "A-, O-" },
  { group: "A+", gives: "A+, AB+", receives: "A+, A-, O+, O-" },
  { group: "B-", gives: "B+, B-, AB+, AB-", receives: "B-, O-" },
  { group: "B+", gives: "B+, AB+", receives: "B+, B-, O+, O-" },
  { group: "AB-", gives: "AB+, AB-", receives: "AB-, A-, B-, O-" },
  { group: "AB+", gives: "AB+", receives: "allGroups" },
];

function Home() {
  const { t, i18n } = useTranslation();
  const { reserves } = useReserves();
  const national = nationalReserves(reserves);
  const totalBags = national.reduce((n, r) => n + r.quantitePoches, 0);
  const tension = national.filter((r) => stockLevel(r) !== "ok");

  return (
    <>
      <SiteHeader />
      <main className="public-main">
        <section className="hero public-pattern">
          <div className="container-id hero-grid">
            <div className="hero-visual">
              <HeroArtwork />
              <div className="hero-note">
                <HandHeart size={20} aria-hidden />
                <span>
                  <strong>{t("heroNote")}</strong>
                  <small>{t("heroNoteSub")}</small>
                </span>
              </div>
            </div>
            <div className="hero-copy">
              <h1 className="editorial-title">{t("tagline")}</h1>
              <p className="hero-brand">
                {t("brand")} <span aria-hidden>·</span> {t("tifinagh")} — {t("technical")}
              </p>
              <p className="hero-description">{t("heroDescription")}</p>
              <div className="hero-actions">
                <Link to="/register" className="btn btn-primary">
                  <HandHeart size={17} aria-hidden /> {t("register")}
                  <ArrowRight className="cta-arrow" size={15} aria-hidden />
                </Link>
                <Link to="/login" className="btn btn-outline">
                  {t("login")}
                </Link>
              </div>
              <Link to="/login" search={{ espace: "centre" }} className="hero-pro-link">
                {t("proSpace")} <ArrowRight size={14} aria-hidden />
              </Link>
              <section className="stat-grid" aria-label={t("todayReserves")}>
                <div className="stat-item">
                  <strong className="stat-number">{reserves.length || "—"}</strong>
                  <span className="stat-label">{t("partners")}</span>
                </div>
                <div className="stat-item">
                  <strong className="stat-number">
                    {reserves.length ? totalBags.toLocaleString(i18n.language) : "—"}
                  </strong>
                  <span className="stat-label">{t("bagsNational")}</span>
                </div>
                <div className="stat-item">
                  <strong className="stat-number">{reserves.length ? tension.length : "—"}</strong>
                  <span className="stat-label">{t("groupsInTension")}</span>
                  {tension.length > 0 && (
                    <ul className="stat-groups">
                      {tension.map((r) => (
                        <li key={r.groupeSanguin}>
                          <bdi>{r.groupeSanguin}</bdi>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </section>
            </div>
            <section className="hero-how" id="how">
              <h2>{t("how")}</h2>
              <p className="section-description">{t("howDescription")}</p>
              <div className="steps">
                {[Bell, Building2, CheckCircle2, Gift].map((Icon, index) => {
                  const n = index + 1;
                  return (
                    <article className="step" key={n}>
                      <div className="step-icon">
                        <Icon size={18} aria-hidden />
                      </div>
                      <h3>{t(`step${n}`)}</h3>
                      <p>{t(`step${n}Desc`)}</p>
                    </article>
                  );
                })}
              </div>
              <div className="community-proof">{t("proof")}</div>
            </section>
          </div>
        </section>

        {reserves.length > 0 && (
          <section className="section public-pattern" id="reserves">
            <div className="container-id">
              <div className="surface-head" style={{ marginBottom: 26 }}>
                <div>
                  <span className="eyebrow">{t("reserves")}</span>
                  <h2 className="section-title">{t("todayReserves")}</h2>
                  <p className="section-description">{t("todayReservesText")}</p>
                </div>
                <Link to="/reserves" className="btn btn-outline">
                  {t("seeReserves")} <ArrowRight size={16} aria-hidden />
                </Link>
              </div>
              <div className="drop-grid">
                {national.map((r) => (
                  <ReserveCard key={r.groupeSanguin} reserve={r} />
                ))}
              </div>
            </div>
          </section>
        )}

        <section className="section section-alternate public-pattern" id="centers">
          <div className="container-id city-grid">
            <div>
              <span className="eyebrow">{t("nearEyebrow")}</span>
              <h2 className="section-title">{t("cityTitle")}</h2>
              <p className="section-description">{t("cityDescription")}</p>
              <div className="city-list">
                {cities.map((c) => (
                  <span key={c.key}>
                    <span className="map-dot" />
                    {t(c.key)}
                  </span>
                ))}
              </div>
            </div>
            <MapView
              center={[31.8, -7.5]}
              zoom={5}
              markers={reserves.map((r) => ({
                latitude: r.centre.latitude,
                longitude: r.centre.longitude,
                label: r.centre.nom,
                detail: r.centre.adresse,
                kind: worstLevel(r.stock),
              }))}
            />
          </div>
        </section>

        <section className="section public-pattern">
          <div className="container-id">
            <div className="pro-band">
              <div>
                <span className="eyebrow">
                  <ShieldCheck size={14} aria-hidden /> {t("proSpace")}
                </span>
                <h2>{t("proBandTitle")}</h2>
                <p>{t("proBandText")}</p>
              </div>
              <Link to="/login" search={{ espace: "centre" }} className="btn btn-primary">
                {t("proBandCta")} <ArrowRight size={16} aria-hidden />
              </Link>
            </div>
          </div>
        </section>

        <section className="section public-pattern" id="compat">
          <div className="container-id compat-grid">
            <div>
              <span className="eyebrow">{t("compatEyebrow")}</span>
              <h2 className="section-title">{t("compatTitle")}</h2>
              <p className="section-description">{t("compatDescription")}</p>
              <div style={{ marginTop: 22, display: "flex", flexWrap: "wrap", gap: 8 }}>
                {bloodGroups.map((g) => (
                  <span key={g} className="blood-badge">
                    {g}
                  </span>
                ))}
              </div>
            </div>
            <table className="data-table">
              <thead>
                <tr>
                  <th>{t("bloodGroup")}</th>
                  <th>{t("givesTo")}</th>
                  <th>{t("receivesFrom")}</th>
                </tr>
              </thead>
              <tbody>
                {COMPAT.map((row) => (
                  <tr key={row.group}>
                    <td>
                      <span className="blood-badge">{row.group}</span>
                    </td>
                    <td>{row.gives === "allGroups" ? t("allGroups") : row.gives}</td>
                    <td>{row.receives === "allGroups" ? t("allGroups") : row.receives}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      </main>
      <SiteFooter />
    </>
  );
}
