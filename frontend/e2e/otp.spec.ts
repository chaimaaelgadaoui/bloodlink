import { expect, test } from "@playwright/test";

test.skip(!!process.env["E2E_REEL"], "tests en mode mock");

test("connexion en deux étapes : mot de passe puis code OTP", async ({ page }) => {
  await page.goto("/login");
  await page.getByLabel("Adresse e-mail").fill("salma.bennani@exemple.ma");
  await page.getByLabel("Mot de passe", { exact: true }).fill("Motdepasse2026!");
  await page.getByRole("button", { name: "Se connecter", exact: true }).click();

  // Le mot de passe seul ne suffit pas : on arrive sur la page du code.
  await expect(page).toHaveURL(/\/verify-otp/);
  await expect(page.getByText("salma.bennani@exemple.ma")).toBeVisible();

  // Un mauvais code est refusé.
  await page.getByLabel("Code de vérification").fill("000000");
  await page.getByRole("button", { name: "Vérifier" }).click();
  await expect(page.getByText("Code incorrect")).toBeVisible();
  await expect(page).toHaveURL(/\/verify-otp/);

  // Le bon code ouvre l'espace donneur.
  await page.getByLabel("Code de vérification").fill("123456");
  await page.getByRole("button", { name: "Vérifier" }).click();
  await expect(page).toHaveURL(/\/donor\/profile/);
});

test("la page du code renvoie à la connexion sans mot de passe vérifié", async ({ page }) => {
  await page.goto("/verify-otp");
  await expect(page).toHaveURL(/\/login/);
});
