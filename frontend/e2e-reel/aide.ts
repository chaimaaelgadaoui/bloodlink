import { appendFileSync, readFileSync } from "node:fs";
import { expect, type Page } from "@playwright/test";

export const LOGS = process.env["STACK_LOGS"] ?? "";
export const GATEWAY = "http://localhost:8080";
export const OTP = "123456";
/**
 * Compte administrateur de la pile locale : lu dans l'environnement, jamais écrit dans le code
 * (dépôt public). Mêmes valeurs que ADMIN_EMAIL et ADMIN_MOT_DE_PASSE dans infra/.env.
 */
function variable(nom: string): string {
  const valeur = process.env[nom];
  if (!valeur) {
    throw new Error(
      `Définir ${nom} (compte administrateur de la pile locale) avant les tests réels`,
    );
  }
  return valeur;
}
export const ADMIN = {
  get email() {
    return variable("E2E_ADMIN_EMAIL");
  },
  get password() {
    return variable("E2E_ADMIN_PASSWORD");
  },
};

/** Dernière correspondance d'une expression dans le journal d'un service (code ou lien « envoyé par e-mail »). */
export async function dansJournal(service: string, re: RegExp): Promise<string> {
  let found = "";
  await expect
    .poll(
      () => {
        const texte = readFileSync(`${LOGS}/${service}.log`, "utf8");
        const all = [...texte.matchAll(new RegExp(re.source, "g"))];
        found = all.at(-1)?.[1] ?? "";
        return found;
      },
      { timeout: 20_000 },
    )
    .not.toBe("");
  return found;
}

/** Consigne dans un fichier chaque réponse HTTP >= 400 reçue par la page (pour le rapport). */
export function tracerErreurs(page: Page, etiquette: string) {
  // Violations de la politique de sécurité de contenu (CSP) vues par le navigateur.
  page.on("console", (m) => {
    if (/Content Security Policy|Refused to (load|connect|apply|execute)/i.test(m.text())) {
      appendFileSync(`${SORTIE}/csp-violations.log`, `${etiquette} ${m.text()}\n`);
    }
  });
  page.on("response", (r) => {
    if (r.status() >= 400 && r.url().includes(":8080")) {
      appendFileSync(
        `${LOGS}/http-erreurs.log`,
        `${etiquette} ${r.request().method()} ${r.url()} -> ${r.status()}\n`,
      );
    }
  });
}

export async function seConnecter(page: Page, email: string, password: string, url: RegExp) {
  await page.goto("/login");
  await page.locator("#email").fill(email);
  await page.locator("#password").fill(password);
  await page.getByRole("button", { name: "Se connecter", exact: true }).click();
  await expect(page).toHaveURL(/\/verify-otp/);
  await page.getByLabel("Code de vérification").fill(OTP);
  await page.getByRole("button", { name: "Vérifier" }).click();
  await expect(page).toHaveURL(url);
}

async function appel<T>(
  chemin: string,
  methode: string,
  corps?: unknown,
  jeton?: string,
): Promise<T> {
  const r = await fetch(`${GATEWAY}${chemin}`, {
    method: methode,
    headers: {
      "Content-Type": "application/json",
      ...(jeton ? { Authorization: `Bearer ${jeton}` } : {}),
    },
    body: corps ? JSON.stringify(corps) : undefined,
  });
  if (!r.ok) throw new Error(`${methode} ${chemin} -> ${r.status} ${await r.text()}`);
  return (await r.json()) as T;
}

/** Jeton d'un compte, via l'API réelle (mot de passe puis OTP de test). */
export async function jetonApi(email: string, password: string): Promise<string> {
  const ch = await appel<{ defiId: string }>("/api/auth/login", "POST", { email, password });
  const r = await appel<{ token: string }>("/api/auth/verify-otp", "POST", {
    defiId: ch.defiId,
    code: OTP,
  });
  return r.token;
}

/** Prépare un centre actif : création par l'admin (API), activation par le lien lu dans le journal. */
export async function preparerCentre(nom: string, email: string, password: string) {
  const jeton = await jetonApi(ADMIN.email, ADMIN.password);
  await appel(
    "/api/admin/centres",
    "POST",
    {
      nom,
      email,
      ville: "Casablanca",
      adresse: "10 boulevard Zerktouni",
      latitude: 33.5731,
      longitude: -7.5898,
    },
    jeton,
  );
  const token = await dansJournal("auth-service", /activer-compte\?token=(\S+)/);
  await appel("/api/auth/activer-compte", "POST", { token, password });
}
