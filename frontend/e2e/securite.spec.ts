import { expect, test } from "@playwright/test";

test.skip(!!process.env["E2E_REEL"], "tests en mode mock");

// Fabrique un faux jeton JWT dont la date d'expiration est déjà passée.
function jetonExpire(role: string) {
  const encode = (o: object) => Buffer.from(JSON.stringify(o)).toString("base64url");
  const exp = Math.floor(Date.now() / 1000) - 60;
  return `${encode({ alg: "none" })}.${encode({ sub: "1", role, exp })}.signature`;
}

test("un jeton expiré déconnecte l'utilisateur et le renvoie à la connexion", async ({ page }) => {
  await page.goto("/");
  await page.evaluate((t) => localStorage.setItem("bloodlink_token", t), jetonExpire("DONNEUR"));
  await page.goto("/donor/profile");
  await expect(page).toHaveURL(/\/login/);
  expect(await page.evaluate(() => localStorage.getItem("bloodlink_token"))).toBeNull();
});

test("un jeton modifié à la main est refusé", async ({ page }) => {
  await page.goto("/");
  await page.evaluate(() => localStorage.setItem("bloodlink_token", "nimporte.quoi.ici"));
  await page.goto("/center/dashboard");
  await expect(page).toHaveURL(/\/login/);
});

// Fabrique un faux jeton JWT encore valide (le mode démo ne vérifie pas la signature).
function jetonValide(role: string) {
  const encode = (o: object) => Buffer.from(JSON.stringify(o)).toString("base64url");
  const exp = Math.floor(Date.now() / 1000) + 3600;
  return `${encode({ alg: "none" })}.${encode({ sub: "1", role, exp })}.signature`;
}

const pagesCentre = [
  "/center/dashboard",
  "/center/stock",
  "/center/requests",
  "/center/responses",
  "/center/map",
  "/center/stats",
];

test("un donneur ne peut ouvrir aucune page du centre", async ({ page }) => {
  await page.goto("/");
  await page.evaluate((t) => localStorage.setItem("bloodlink_token", t), jetonValide("DONNEUR"));
  for (const chemin of pagesCentre) {
    await page.goto(chemin);
    // Renvoyé vers son propre espace, et la page du centre n'est jamais affichée.
    await expect(page, chemin).toHaveURL(/\/donor\/profile/);
  }
});

test("un centre ne peut ouvrir aucune page de l'espace donneur", async ({ page }) => {
  await page.goto("/");
  await page.evaluate((t) => localStorage.setItem("bloodlink_token", t), jetonValide("CENTRE"));
  for (const chemin of ["/donor/profile", "/donor/alerts", "/donor/loyalty", "/donor/documents"]) {
    await page.goto(chemin);
    await expect(page, chemin).toHaveURL(/\/center\/dashboard/);
  }
});
