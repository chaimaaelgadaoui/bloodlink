import { readdirSync, readFileSync, statSync } from "node:fs";
import { join, relative } from "node:path";
import { describe, expect, it } from "vitest";

const SRC = join(__dirname, "..");
const NGINX = join(__dirname, "..", "..", "docker", "nginx.conf.template");

function fichiers(dir: string): string[] {
  return readdirSync(dir).flatMap((nom) => {
    const chemin = join(dir, nom);
    if (statSync(chemin).isDirectory()) return fichiers(chemin);
    return /\.(ts|tsx)$/.test(nom) && !/\.test\./.test(nom) ? [chemin] : [];
  });
}

describe("surface XSS et secrets", () => {
  const sources = fichiers(SRC).map((f) => ({
    chemin: relative(SRC, f).replaceAll("\\", "/"),
    contenu: readFileSync(f, "utf8"),
  }));

  it("dangerouslySetInnerHTML n'est utilisé que dans le composant chart", () => {
    const utilisateurs = sources
      .filter((s) => s.contenu.includes("dangerouslySetInnerHTML"))
      .map((s) => s.chemin);
    expect(utilisateurs).toEqual(["components/ui/chart.tsx"]);
  });

  it("aucun eval ni innerHTML direct", () => {
    for (const s of sources) {
      expect(s.contenu, s.chemin).not.toMatch(/\beval\(|new Function\(|\.innerHTML\s*=/);
    }
  });

  it("seules les variables VITE_ publiques attendues sont lues", () => {
    const autorisees = new Set(["VITE_USE_MOCK", "VITE_API_URL", "VITE_DEMO"]);
    for (const s of sources) {
      for (const m of s.contenu.matchAll(/import\.meta\.env\.([A-Z_]+)/g)) {
        expect(autorisees.has(m[1] ?? ""), `${s.chemin}: ${m[1]}`).toBe(true);
      }
    }
  });
});

describe("en-têtes Nginx", () => {
  const conf = readFileSync(NGINX, "utf8");
  const entetes = [
    "Content-Security-Policy",
    "X-Content-Type-Options",
    "X-Frame-Options",
    "Referrer-Policy",
  ];

  function bloc(debut: string): string {
    const i = conf.indexOf(debut);
    expect(i).toBeGreaterThan(-1);
    return conf.slice(i);
  }

  it.each(entetes)("%s est présent au niveau serveur et dans location /", (nom) => {
    const serveur = conf.slice(0, conf.indexOf("location = /healthz"));
    expect(serveur).toContain(`add_header ${nom} `);
    expect(bloc("location / {")).toContain(`add_header ${nom} `);
  });

  it("la CSP interdit les scripts externes et l'inclusion en iframe", () => {
    const csp = /Content-Security-Policy "([^"]+)"/.exec(conf)?.[1] ?? "";
    expect(csp).toContain("script-src 'self'");
    expect(csp).not.toMatch(/script-src[^;]*'unsafe-(inline|eval)'/);
    expect(csp).toContain("frame-ancestors 'none'");
    expect(csp).toContain("object-src 'none'");
  });
});
