import { useState } from "react";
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
  const [selectedCity, setSelectedCity] = useState<(typeof cities)[number] | null>(null);
  const [donorGroup, setDonorGroup] = useState<string>("O-");
  const gives = COMPAT.find((row) => row.group === donorGroup)?.gives;
  const recipients = gives === "allGroups" ? bloodGroups : (gives?.split(", ") ?? []);
  const cityCenters = selectedCity
    ? reserves.filter(({ centre }) => centre.ville === selectedCity.key)
    : [];
  const national = nationalReserves(reserves);
  const totalBags = national.reduce((n, r) => n + r.quantitePoches, 0);
  const tension = national.filter((r) => stockLevel(r) !== "ok");

  return (
    <>
      <SiteHeader />
      <main className="public-main spatial-story">
        <svg
          className="story-ribbon"
          viewBox="0 0 100 1000"
          preserveAspectRatio="none"
          aria-hidden="true"
        >
          <path
            pathLength="1"
            d="M 29 0 C 2 130 98 210 69 325 S 3 464 32 565 S 99 692 65 810 S 24 920 44 1000"
          />
        </svg>
        <section className="hero public-pattern">
          <div className="container-id hero-grid spatial-stage">
            <span className="spatial-backtype" aria-hidden="true" dir="ltr">
              IDAMMEN
            </span>
            <h1 className="editorial-title spatial-headline">{t("tagline")}</h1>
            <div className="hero-copy">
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
            </div>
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
                  <button
                    type="button"
                    key={c.key}
                    aria-pressed={selectedCity?.key === c.key}
                    onClick={() => setSelectedCity(selectedCity?.key === c.key ? null : c)}
                  >
                    <span className="map-dot" />
                    {t(c.key)}
                  </button>
                ))}
              </div>
              <div className="city-results" aria-live="polite">
                {cityCenters.map(({ centre }) => (
                  <article className="center-card" key={centre.id}>
                    <strong>{centre.nom}</strong>
                    <small>{centre.adresse}</small>
                  </article>
                ))}
              </div>
            </div>
            <MapView
              focus={selectedCity ? [selectedCity.latitude, selectedCity.longitude] : undefined}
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
              <div className="compat-groups" role="group" aria-label={t("bloodGroup")}>
                {bloodGroups.map((group) => (
                  <button
                    type="button"
                    key={group}
                    className="blood-badge"
                    aria-pressed={donorGroup === group}
                    onClick={() => setDonorGroup(group)}
                  >
                    <bdi>{group}</bdi>
                  </button>
                ))}
              </div>
              <div className="compat-visual" dir="ltr">
                <svg viewBox="0 0 200 200" aria-hidden="true">
                  <circle cx="100" cy="100" r="73" />
                  {bloodGroups.map((group, index) => {
                    const angle = (index * Math.PI) / 4 - Math.PI / 2;
                    return (
                      <line
                        key={group}
                        x1="100"
                        y1="100"
                        x2={100 + 73 * Math.cos(angle)}
                        y2={100 + 73 * Math.sin(angle)}
                        data-compatible={recipients.includes(group)}
                      />
                    );
                  })}
                </svg>
                <strong className="compat-source">
                  <bdi>{donorGroup}</bdi>
                </strong>
                {bloodGroups.map((group, index) => {
                  const angle = (index * Math.PI) / 4 - Math.PI / 2;
                  return (
                    <span
                      key={group}
                      className="compat-node"
                      data-compatible={recipients.includes(group)}
                      style={{
                        left: `${50 + 36.5 * Math.cos(angle)}%`,
                        top: `${50 + 36.5 * Math.sin(angle)}%`,
                      }}
                    >
                      <bdi>{group}</bdi>
                    </span>
                  );
                })}
              </div>
              <p className="compat-result" aria-live="polite">
                {t("redCellRecipients")} <bdi>{recipients.join(", ")}</bdi>
              </p>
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
