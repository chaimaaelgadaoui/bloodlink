import { useEffect, useId, useRef, useState } from "react";
import { Link, useNavigate, useRouterState } from "@tanstack/react-router";
import { useTranslation } from "react-i18next";
import { Menu, X } from "lucide-react";

import { useSession } from "@/hooks/use-session";
import { clearSession, roleHome } from "@/api/session";
import { applyLanguage, languages } from "@/i18n";
import { LogoMark } from "./logo";
import { LanguageSelect } from "./language-select";

export function SiteHeader() {
  const { t, i18n } = useTranslation();
  const session = useSession();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [scrolled, setScrolled] = useState(false);
  const menuId = useId();
  const menuButton = useRef<HTMLButtonElement>(null);
  const nav = useRef<HTMLElement>(null);
  const location = useRouterState({ select: (state) => state.location.href });
  const spaceLabel = (role: string) =>
    role === "CENTRE" ? t("centerSpace") : role === "ADMIN" ? t("adminSpace") : t("donorSpace");

  useEffect(() => {
    function syncScroll() {
      setScrolled(window.scrollY > 18);
    }
    syncScroll();
    window.addEventListener("scroll", syncScroll, { passive: true });
    return () => window.removeEventListener("scroll", syncScroll);
  }, []);

  useEffect(() => {
    const bar = nav.current;
    if (!bar) return;
    const active = bar.querySelector<HTMLElement>('a[data-status="active"]');
    function positionIndicator() {
      if (!bar || !active) return;
      bar.style.setProperty("--nav-x", `${active.offsetLeft}px`);
      bar.style.setProperty("--nav-width", `${active.offsetWidth}px`);
    }
    bar.dataset["indicator"] = String(Boolean(active));
    positionIndicator();
    const observer = new ResizeObserver(positionIndicator);
    observer.observe(bar);
    if (active) observer.observe(active);
    return () => observer.disconnect();
  }, [location, i18n.language, session?.role]);

  const logout = () => {
    clearSession();
    setOpen(false);
    void navigate({ to: "/", replace: true });
  };

  return (
    <header
      className="site-header"
      data-scrolled={scrolled}
      data-menu-open={open}
      onKeyDown={(event) => {
        if (event.key === "Escape" && open) {
          setOpen(false);
          menuButton.current?.focus();
        }
      }}
    >
      <div className="container-id header-inner">
        <Link to="/" className="header-brand" aria-label="Idammen BloodLink" dir="ltr">
          <span>IDAMMEN</span>
          <span lang="zgh" aria-hidden="true">
            {t("tifinagh")}
          </span>
          <LogoMark />
          <span className="header-brand-product">BloodLink</span>
        </Link>
        <nav aria-label={t("mainNav")} className="desktop-nav" ref={nav}>
          <Link
            to="/"
            hash="how"
            className="nav-link"
            activeOptions={{ exact: true, includeHash: true }}
          >
            {t("how")}
          </Link>
          <Link to="/reserves" className="nav-link" activeProps={{ "data-status": "active" }}>
            {t("reserves")}
          </Link>
          <Link
            to="/"
            hash="centers"
            className="nav-link"
            activeOptions={{ exact: true, includeHash: true }}
          >
            {t("centers")}
          </Link>
          <Link
            to="/"
            hash="compat"
            className="nav-link"
            activeOptions={{ exact: true, includeHash: true }}
          >
            {t("compatibility")}
          </Link>
          {!session && (
            <Link to="/login" search={{ espace: "centre" }} className="nav-link">
              {t("proSpace")}
            </Link>
          )}
        </nav>
        <div className="header-actions">
          <div className="language-links" role="group" aria-label={t("language")}>
            {languages.map((language) => (
              <button
                key={language}
                type="button"
                aria-label={t(language)}
                aria-pressed={i18n.language === language}
                title={t(language)}
                onClick={() => applyLanguage(language)}
              >
                {language === "zgh" ? "ⵜⵎⵣ" : language.toUpperCase()}
              </button>
            ))}
          </div>
          {session ? (
            <>
              {/* Cast: the donor/center routes are not in the generated route tree yet. */}
              <Link
                to={roleHome(session.role) as "/"}
                className="nav-link"
                style={{ fontWeight: 700 }}
              >
                {spaceLabel(session.role)}
              </Link>
              <button type="button" className="nav-link" onClick={logout}>
                {t("logout")}
              </button>
            </>
          ) : (
            <>
              <Link to="/login" className="btn btn-outline btn-sm">
                {t("login")}
              </Link>
              <Link to="/register" className="btn btn-primary btn-sm">
                {t("register")}
              </Link>
            </>
          )}
        </div>
        <button
          type="button"
          aria-label={t("menu")}
          ref={menuButton}
          aria-controls={menuId}
          aria-expanded={open}
          className="menu-toggle"
          onClick={() => setOpen((v) => !v)}
        >
          {open ? <X size={22} /> : <Menu size={22} />}
        </button>
      </div>
      {open && (
        <nav id={menuId} className="mobile-nav" aria-label={t("menu")}>
          <Link to="/" onClick={() => setOpen(false)}>
            {t("home")}
          </Link>
          <Link to="/" hash="how" onClick={() => setOpen(false)}>
            {t("how")}
          </Link>
          <Link to="/reserves" onClick={() => setOpen(false)}>
            {t("reserves")}
          </Link>
          <Link to="/" hash="centers" onClick={() => setOpen(false)}>
            {t("centers")}
          </Link>
          <Link to="/" hash="compat" onClick={() => setOpen(false)}>
            {t("compatibility")}
          </Link>
          {session ? (
            <>
              <Link to={roleHome(session.role) as "/"} onClick={() => setOpen(false)}>
                {spaceLabel(session.role)}
              </Link>
              <button type="button" onClick={logout}>
                {t("logout")}
              </button>
            </>
          ) : (
            <>
              <Link to="/login" search={{ espace: "centre" }} onClick={() => setOpen(false)}>
                {t("proSpace")}
              </Link>
              <Link to="/login" onClick={() => setOpen(false)}>
                {t("login")}
              </Link>
              <Link to="/register" onClick={() => setOpen(false)}>
                {t("register")}
              </Link>
            </>
          )}
          <LanguageSelect />
        </nav>
      )}
    </header>
  );
}
