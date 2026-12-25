import { expect, test } from "@playwright/test";

import { ADMIN, OTP, dansJournal, tracerErreurs } from "./aide";

// Espace administrateur contre la vraie gateway : connexion, création d'un centre,
// renvoi du lien, désactivation, réactivation, activation par le centre, journal d'audit.
test("l'administrateur gère les comptes des centres de bout en bout", async ({ page }) => {
  tracerErreurs(page, "admin");
  const suffixe = Date.now();
  const nom = `Centre de test ${suffixe}`;
  const email = `centre.${suffixe}@bloodlink.test`;

  await page.goto("/login?espace=admin");
  await expect(page.getByRole("heading", { name: "Connexion administrateur" })).toBeVisible();
  await page.locator("#email").fill(ADMIN.email);
  await page.locator("#password").fill(ADMIN.password);
  await page.getByRole("button", { name: "Se connecter", exact: true }).click();
  await expect(page).toHaveURL(/\/verify-otp/);
  await page.getByLabel("Code de vérification").fill(OTP);
  await page.getByRole("button", { name: "Vérifier" }).click();
  await expect(page).toHaveURL(/\/admin\/centres/);
  await expect(page.getByRole("heading", { name: "Comptes des centres", level: 1 })).toBeVisible();

  await expect(page.locator("tbody tr").first()).toBeVisible();
  await page.getByRole("button", { name: "Nouveau centre" }).click();
  await page.getByLabel("Nom du centre").fill(nom);
  await page.getByLabel("E-mail professionnel").fill(email);
  await page.getByLabel("Ville").fill("Marrakech");
  await page.getByLabel("Adresse").fill("Avenue Mohammed VI");
  await page.getByLabel("Latitude").fill("31.6295");
  await page.getByLabel("Longitude").fill("-7.9811");
  await page.getByRole("button", { name: "Créer et envoyer l'invitation" }).click();
  await expect(page.getByText(`Une invitation part vers ${email}`)).toBeVisible();

  const ligne = page.locator("tbody tr", { hasText: email });
  await expect(ligne).toContainText("Activation en attente");

  await ligne.getByRole("button", { name: "Renvoyer le lien" }).click();
  await expect(page.getByText(`Lien d'activation renvoyé à ${email}`)).toBeVisible();

  await ligne.getByRole("button", { name: "Désactiver" }).click();
  await expect(ligne).toContainText("Désactivé");
  await ligne.getByRole("button", { name: "Réactiver" }).click();
  await expect(ligne).toContainText("Actif");

  await page
    .locator(".portal-navigation nav")
    .getByRole("link", { name: "Journal d'audit" })
    .click();
  await expect(page.getByRole("heading", { name: "Journal d'audit", level: 1 })).toBeVisible();
  await expect(page.getByText(/accès enregistré\(s\)/)).toBeVisible();

  // Le centre active son compte avec le dernier lien reçu, puis se connecte.
  const token = await dansJournal("auth-service", /activer-compte\?token=(\S+)/);
  await page.getByRole("button", { name: "Déconnexion" }).first().click();
  await page.goto(`/activer-compte?token=${token}`);
  const motDePasse = "Centre#Test2026!";
  await page.locator("#new-password").fill(motDePasse);
  await page.locator("#confirm-password").fill(motDePasse);
  await page.getByRole("button", { name: "Activer le compte" }).click();
  await expect(page.getByText("Compte activé : vous pouvez vous connecter.")).toBeVisible();

  await page.goto("/login?espace=centre");
  await page.locator("#email").fill(email);
  await page.locator("#password").fill(motDePasse);
  await page.getByRole("button", { name: "Se connecter", exact: true }).click();
  await expect(page).toHaveURL(/\/verify-otp/);
  await page.getByLabel("Code de vérification").fill(OTP);
  await page.getByRole("button", { name: "Vérifier" }).click();
  await expect(page).toHaveURL(/\/center\/dashboard/);
});

test("un donneur ne peut pas ouvrir l'espace administrateur", async ({ page }) => {
  await page.goto("/admin/centres");
  await expect(page).toHaveURL(/\/login/);
});
