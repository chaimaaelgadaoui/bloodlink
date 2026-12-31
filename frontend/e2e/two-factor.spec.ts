import { expect, test } from "@playwright/test";

test.skip(!!process.env["E2E_REEL"], "tests en mode mock");

test("activation de l'application d'authentification depuis la page Sécurité", async ({ page }) => {
  await page.goto("/login");
  await page.getByLabel("Adresse e-mail").fill("salma.bennani@exemple.ma");
  await page.getByLabel("Mot de passe", { exact: true }).fill("Motdepasse2026!");
  await page.getByRole("button", { name: "Se connecter", exact: true }).click();
  await page.getByLabel("Code de vérification").fill("123456");
  await page.getByRole("button", { name: "Vérifier" }).click();
  await expect(page).toHaveURL(/\/donor\/profile/);

  await page.getByRole("link", { name: "Sécurité" }).click();
  await expect(page.getByText("Application d'authentification : désactivée")).toBeVisible();
  await page.getByRole("button", { name: "Activer l'application d'authentification" }).click();

  // QR code + clé à saisir à la main
  await expect(
    page.getByLabel("QR code à scanner avec l'application d'authentification"),
  ).toBeVisible();
  await expect(page.getByText("JBSWY3DPEHPK3PXP")).toBeVisible();

  // Mauvais code refusé, bon code accepté -> 10 codes de secours affichés une fois
  await page.getByLabel("Code de l'application").fill("000000");
  await page.getByRole("button", { name: "Confirmer et activer" }).click();
  await expect(page.getByText("Code incorrect")).toBeVisible();
  await page.getByLabel("Code de l'application").fill("123456");
  await page.getByRole("button", { name: "Confirmer et activer" }).click();
  await expect(page.getByTestId("backup-codes").getByRole("listitem")).toHaveCount(10);

  await page.getByRole("button", { name: "J'ai noté mes codes" }).click();
  await expect(page.getByText("Application d'authentification : activée")).toBeVisible();
});
