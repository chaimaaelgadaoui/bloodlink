import { expect, test } from "@playwright/test";

test.skip(!!process.env["E2E_REEL"], "tests en mode mock");

function jetonValide(role: string) {
  const encode = (o: object) => Buffer.from(JSON.stringify(o)).toString("base64url");
  const exp = Math.floor(Date.now() / 1000) + 3600;
  return `${encode({ alg: "none" })}.${encode({ sub: "1", role, exp })}.signature`;
}

test("l'administrateur crée un centre, le désactive puis le réactive", async ({ page }) => {
  await page.goto("/login");
  await page.getByRole("button", { name: "Entrer comme administrateur de démonstration" }).click();
  await expect(page).toHaveURL(/\/admin\/centres/);
  await expect(page.getByRole("heading", { name: "Comptes des centres", level: 1 })).toBeVisible();

  await page.getByRole("button", { name: "Nouveau centre" }).click();
  await page.getByRole("button", { name: "Créer et envoyer l'invitation" }).click();
  await expect(page.getByText("Ce champ est requis.").first()).toBeVisible();

  await page.locator("#centre-nom").fill("Centre Régional de Test");
  await page.locator("#centre-email").fill("test@centre-demo.ma");
  await page.locator("#centre-ville").fill("Agadir");
  await page.locator("#centre-adresse").fill("1 avenue de la Santé");
  await page.locator("#centre-latitude").fill("30.42");
  await page.locator("#centre-longitude").fill("-9.59");
  await page.getByRole("button", { name: "Créer et envoyer l'invitation" }).click();

  const ligne = page.getByRole("row", { name: /Centre Régional de Test/ });
  await expect(ligne).toBeVisible();
  await expect(ligne.getByText("Activation en attente")).toBeVisible();

  await ligne.getByRole("button", { name: "Désactiver" }).click();
  await expect(ligne.getByText("Désactivé")).toBeVisible();
  await ligne.getByRole("button", { name: "Réactiver" }).click();
  await expect(ligne.getByText("Actif", { exact: true })).toBeVisible();
});

test("l'administrateur consulte et filtre le journal d'audit", async ({ page }) => {
  await page.goto("/login");
  await page.getByRole("button", { name: "Entrer comme administrateur de démonstration" }).click();
  await page.locator(".portal-navigation nav").getByRole("link", { name: "Journal d'audit" }).click();
  await expect(page.getByRole("heading", { name: "Journal d'audit", level: 1 })).toBeVisible();
  await expect(page.getByText("47 accès enregistré(s)")).toBeVisible();
  await expect(page.locator("tbody tr")).toHaveCount(20);

  await page.getByRole("button", { name: "Suivant" }).click();
  await expect(page.getByText("Page 2 sur 3")).toBeVisible();

  await page.locator("#audit-donneur").fill("3");
  await page.getByRole("button", { name: "Filtrer" }).click();
  await expect(page.getByText("Page 1 sur 1")).toBeVisible();
  await expect(page.locator("tbody tr td:nth-child(4)").first()).toHaveText("#3");
});

test("seul l'administrateur ouvre l'espace admin", async ({ page }) => {
  await page.goto("/");
  for (const role of ["DONNEUR", "CENTRE"]) {
    await page.evaluate((t) => localStorage.setItem("bloodlink_token", t), jetonValide(role));
    for (const chemin of ["/admin/centres", "/admin/audit"]) {
      await page.goto(chemin);
      await expect(page, `${role} ${chemin}`).not.toHaveURL(/\/admin\//);
    }
  }
});

test("la page de connexion propose un accès administrateur sans inscription", async ({ page }) => {
  await page.goto("/login");
  await page.getByRole("link", { name: "Accès administrateur" }).click();
  await expect(page).toHaveURL(/espace=admin/);
  await expect(page.getByRole("heading", { name: "Connexion administrateur" })).toBeVisible();
  await expect(page.getByText("Devenir donneur", { exact: true })).toHaveCount(1); // seulement l'en-tête
});

test("un centre choisit son mot de passe avec le lien d'activation", async ({ page }) => {
  await page.goto("/activer-compte");
  await expect(page.getByText("Le lien d'activation est incomplet")).toBeVisible();

  await page.goto("/activer-compte?token=abc123");
  await page.locator("#new-password").fill("court");
  await page.locator("#confirm-password").fill("autre");
  await page.getByRole("button", { name: "Activer le compte" }).click();
  await expect(page.getByText("8 caractères minimum")).toBeVisible();
  await expect(page.getByText("Les deux mots de passe doivent être identiques.")).toBeVisible();

  await page.locator("#new-password").fill("Centre#2026ok");
  await page.locator("#confirm-password").fill("Centre#2026ok");
  await page.getByRole("button", { name: "Activer le compte" }).click();
  await expect(page).toHaveURL(/\/login\?espace=centre/);
});
