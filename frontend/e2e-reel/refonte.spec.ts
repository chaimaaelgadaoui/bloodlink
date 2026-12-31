import { appendFileSync } from "node:fs";
import { expect, test, type Page } from "@playwright/test";

import {
  dansJournal,
  GATEWAY,
  jetonApi,
  LOGS,
  preparerCentre,
  seConnecter,
  tracerErreurs,
} from "./aide";

const suffixe = process.env["RUN_ID"] ?? Date.now().toString().slice(-6);
const CENTRE = {
  nom: `Centre Refonte ${suffixe}`,
  email: `centre.${suffixe}@bloodlink.test`,
  password: "Centre#Integ2026",
};
const DONNEUR = {
  nom: "Salma Refonte",
  email: `donneur.${suffixe}@bloodlink.test`,
  telephone: "0612345678",
  naissance: "1995-04-12",
  poids: "68",
  password: "Donneur#Integ2026",
};
const note = (t: string) => appendFileSync(`${LOGS}/constats.log`, `${t}\n`);
const PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=",
  "base64",
);

test.beforeAll(async () => {
  // Idempotent : après l'échec d'un test, le worker redémarre et rejoue ce setup.
  await preparerCentre(CENTRE.nom, CENTRE.email, CENTRE.password).catch((e: Error) => {
    if (!/409|existe/i.test(e.message)) throw e;
  });
});

test("A. accueil et réserves publiques : requêtes réelles vers la passerelle", async ({ page }) => {
  tracerErreurs(page, "A");
  const reponses: string[] = [];
  page.on("response", (r) => {
    if (r.url().includes(":8080"))
      reponses.push(`${r.request().method()} ${new URL(r.url()).pathname} -> ${r.status()}`);
  });
  await page.goto("/");
  await page.waitForLoadState("networkidle");
  await page.goto("/reserves");
  await page.waitForLoadState("networkidle");
  note(`A. appels passerelle : ${[...new Set(reponses)].join(" | ")}`);
  note(
    `A. texte /reserves : ${(await page.locator("main").innerText()).replace(/\s+/g, " ").slice(0, 300)}`,
  );
  await page.screenshot({ path: `${LOGS}/A-reserves.png`, fullPage: true });
  const pub = reponses.find((r) => r.includes("/api/public/reserves"));
  expect.soft(pub, "la page appelle /api/public/reserves").toBeTruthy();
  expect.soft(pub, "GET /api/public/reserves doit répondre 200").toContain("-> 200");
});

async function inscrire(page: Page) {
  await page.goto("/register");
  await page.locator("#nom").fill(DONNEUR.nom);
  await page.locator("#email").fill(DONNEUR.email);
  await page.locator("#telephone").fill(DONNEUR.telephone);
  await page.locator("#dateNaissance").fill(DONNEUR.naissance);
  await page.locator("#groupeSanguin").selectOption("O-");
  await page.locator("#poids").fill(DONNEUR.poids);
  await page.locator("#city").selectOption("Casablanca");
  await page.locator("#password").fill(DONNEUR.password);
  // Cases de consentement : présentes seulement dans certaines versions du formulaire.
  for (const c of await page.locator('input[type="checkbox"]').all()) await c.check();
  await page
    .locator("form")
    .getByRole("button", { name: /Créer|inscri|donneur/i })
    .last()
    .click();
}

test("B. donneur : inscription, activation par e-mail, connexion OTP, profil", async ({ page }) => {
  tracerErreurs(page, "B");
  await inscrire(page);
  await expect(page).toHaveURL(/\/verify-email/);
  const code = await dansJournal(
    "auth-service",
    /Code de verification \[DEV\] pour l'utilisateur \d+ : (\d{6})/,
  );
  await page.getByLabel("Code de vérification").fill(code);
  await page
    .getByRole("button", { name: /Activer|Vérifier|Valider/i })
    .first()
    .click();
  await expect(page).toHaveURL(/\/login/);
  await seConnecter(page, DONNEUR.email, DONNEUR.password, /\/donor\/profile/);
  await expect(page.locator("#nom")).toHaveValue(DONNEUR.nom);
  await expect(page.locator("#groupeSanguin")).toHaveValue("O-");
  note(
    `B. profil — texte : ${(await page.locator("main").innerText()).replace(/\s+/g, " ").slice(0, 400)}`,
  );
  await page.screenshot({ path: `${LOGS}/B-profil.png`, fullPage: true });
});

function dansDeuxHeures() {
  const d = new Date(Date.now() + 2 * 3600_000);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
}

test("C. centre : demande urgente O- ; matching ; alerte du donneur ; réponse", async ({
  browser,
}) => {
  const ctxC = await browser.newContext({ locale: "fr-FR" });
  const centre = await ctxC.newPage();
  tracerErreurs(centre, "C-centre");
  await seConnecter(centre, CENTRE.email, CENTRE.password, /\/center\/dashboard/);
  await centre.goto("/center/requests");
  await centre.locator("#groupeSanguinDemande").selectOption("O-");
  await centre.locator("#quantiteNecessaire").fill("1");
  await centre.locator("#urgence").selectOption("CRITIQUE");
  await centre.locator("#dateExpiration").fill(dansDeuxHeures());
  await centre.getByRole("button", { name: "Envoyer la demande" }).click();
  await expect(centre.getByText("Demande créée")).toBeVisible();
  await ctxC.close();

  const ctxD = await browser.newContext({ locale: "fr-FR" });
  const donneur = await ctxD.newPage();
  tracerErreurs(donneur, "C-donneur");
  await seConnecter(donneur, DONNEUR.email, DONNEUR.password, /\/donor\/profile/);
  await expect
    .poll(
      async () => {
        await donneur.goto("/donor/alerts");
        await donneur.waitForLoadState("networkidle");
        return donneur.getByRole("button", { name: "Je suis disponible" }).count();
      },
      { timeout: 60_000, intervals: [3000] },
    )
    .toBeGreaterThan(0);
  await donneur.getByRole("button", { name: "Je suis disponible" }).first().click();
  await expect(donneur.getByText("Merci ! Votre disponibilité est confirmée.")).toBeVisible();
  await ctxD.close();
});

test("D. centre valide le don ; stock et points de fidélité", async ({ browser }) => {
  const ctxC = await browser.newContext({ locale: "fr-FR" });
  const centre = await ctxC.newPage();
  tracerErreurs(centre, "D-centre");
  await seConnecter(centre, CENTRE.email, CENTRE.password, /\/center\/dashboard/);
  await centre.goto("/center/responses");
  await centre.getByRole("button", { name: "Valider le don" }).first().click();
  await expect(centre.getByText("Le don a été validé.")).toBeVisible();
  // Stock et statistiques réels du centre, lus à travers la passerelle.
  const jeton = await jetonApi(CENTRE.email, CENTRE.password);
  await expect
    .poll(
      async () => {
        const r = await fetch(`${GATEWAY}/api/stocks/me`, {
          headers: { Authorization: `Bearer ${jeton}` },
        });
        const j = (await r.json()) as {
          stocks: { groupeSanguin: string; quantitePoches: number }[];
        };
        return j.stocks.find((x) => x.groupeSanguin === "O_NEGATIF")?.quantitePoches ?? 0;
      },
      { timeout: 30_000, intervals: [2000] },
    )
    .toBe(1);
  const rs = await fetch(`${GATEWAY}/api/centers/me/stats/dons-mensuels`, {
    headers: { Authorization: `Bearer ${jeton}` },
  });
  const mensuel = (await rs.json()) as { month: number; dons: number }[];
  note(`D. dons mensuels : ${JSON.stringify(mensuel)}`);
  expect(mensuel).toHaveLength(6);
  expect(mensuel.at(-1)?.dons).toBe(1);
  await centre.goto("/center/stock");
  await centre.waitForLoadState("networkidle");
  await expect(centre.getByText("Une erreur est survenue")).toHaveCount(0);
  await ctxC.close();

  const ctxD = await browser.newContext({ locale: "fr-FR" });
  const donneur = await ctxD.newPage();
  tracerErreurs(donneur, "D-donneur");
  await seConnecter(donneur, DONNEUR.email, DONNEUR.password, /\/donor\/profile/);
  await donneur.waitForTimeout(8000);
  await donneur.goto("/donor/loyalty");
  await donneur.waitForLoadState("networkidle");
  const texte = (await donneur.locator("main").innerText()).replace(/\s+/g, " ");
  note(`D. fidélité : ${texte.slice(0, 200)}`);
  await donneur.screenshot({ path: `${LOGS}/D-fidelite.png`, fullPage: true });
  expect(texte).toMatch(/\b100\b/);
  await ctxD.close();
});

test("E. donneur : éligibilité, documents (ajout, aperçu, téléchargement)", async ({ page }) => {
  tracerErreurs(page, "E");
  await seConnecter(page, DONNEUR.email, DONNEUR.password, /\/donor\/profile/);
  note(
    `E. éligibilité : ${(await page.locator("main").innerText()).replace(/\s+/g, " ").slice(0, 500)}`,
  );
  await page
    .getByRole("navigation", { name: "Espace donneur" })
    .getByRole("link", { name: "Mes documents" })
    .click();
  await page
    .locator("#document-file")
    .setInputFiles({ name: "carte.png", mimeType: "image/png", buffer: PNG });
  await expect(page.getByText("Document ajouté.")).toBeVisible();
  const list = page.getByRole("list", { name: "Mes documents enregistrés" });
  await expect(list.getByText("carte.png")).toBeVisible();
  await list.getByRole("button", { name: "Aperçu" }).click();
  await expect(page.getByRole("dialog").getByRole("img")).toBeVisible();
  await page.keyboard.press("Escape");
  const [dl] = await Promise.all([
    page.waitForEvent("download"),
    list.getByRole("button", { name: "Télécharger" }).click(),
  ]);
  expect(dl.suggestedFilename()).toBe("carte.png");
});

test("F. pages Centre avec données réelles", async ({ page }) => {
  tracerErreurs(page, "F");
  await seConnecter(page, CENTRE.email, CENTRE.password, /\/center\/dashboard/);
  for (const r of ["dashboard", "requests", "responses", "stock", "stats", "map", "security"]) {
    await page.goto(`/center/${r}`);
    await page.waitForLoadState("networkidle");
    const t = (await page.locator("main").innerText()).replace(/\s+/g, " ");
    note(`F. /center/${r} : ${t.slice(0, 220)}`);
    await page.screenshot({ path: `${LOGS}/F-${r}.png`, fullPage: true });
    await expect(page.getByText(/Une erreur est survenue|Impossible de charger/i)).toHaveCount(0);
  }
});

test("G. routes, rôles, session", async ({ browser }) => {
  const anon = await (await browser.newContext()).newPage();
  for (const r of ["/donor/profile", "/donor/alerts", "/center/dashboard", "/center/stock"]) {
    await anon.goto(r);
    await expect(anon, `anonyme sur ${r}`).toHaveURL(/\/login/);
  }

  const ctxC = await browser.newContext({ locale: "fr-FR" });
  const centre = await ctxC.newPage();
  await seConnecter(centre, CENTRE.email, CENTRE.password, /\/center\/dashboard/);
  for (const r of ["/donor/profile", "/donor/alerts", "/donor/loyalty", "/donor/documents"]) {
    await centre.goto(r);
    await expect(centre, `centre sur ${r}`).not.toHaveURL(/\/donor\//);
  }
  await centre.goto("/center/stock");
  await centre.reload();
  await expect(centre).toHaveURL(/\/center\/stock/);
  await centre.goBack();
  await centre.goForward();
  await expect(centre).toHaveURL(/\/center\/stock/);
  // Expiration de session : jeton invalide -> retour à la connexion.
  await centre.evaluate(() => {
    for (const s of [localStorage, sessionStorage])
      for (const k of Object.keys(s))
        if (/token|jwt|session|auth/i.test(k)) s.setItem(k, "invalide.invalide.invalide");
  });
  await centre.goto("/center/stock");
  await centre.waitForLoadState("networkidle");
  note(`G. après jeton invalide, URL = ${centre.url()}`);
  await expect(centre).toHaveURL(/\/login/);
  await ctxC.close();

  const ctxD = await browser.newContext({ locale: "fr-FR" });
  const donneur = await ctxD.newPage();
  await seConnecter(donneur, DONNEUR.email, DONNEUR.password, /\/donor\/profile/);
  for (const r of ["/center/dashboard", "/center/stock", "/center/requests", "/center/responses"]) {
    await donneur.goto(r);
    await expect(donneur, `donneur sur ${r}`).not.toHaveURL(/\/center\//);
  }
  // Contrôle côté API : un jeton donneur ne passe pas sur les routes centre.
  const tok = await donneur.evaluate(() => {
    for (const s of [localStorage, sessionStorage])
      for (const k of Object.keys(s)) if (/token|jwt|session|auth/i.test(k)) return s.getItem(k);
    return null;
  });
  const bare = tok?.startsWith("{") ? (JSON.parse(tok) as { token?: string }).token : tok;
  const r = await fetch(`${GATEWAY}/api/stocks/me`, {
    headers: { Authorization: `Bearer ${bare}` },
  });
  note(`G. API /api/stocks/me avec jeton donneur -> ${r.status}`);
  expect([401, 403]).toContain(r.status);
  await ctxD.close();
});
