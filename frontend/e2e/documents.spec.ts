import { expect, test } from "@playwright/test";

test.skip(!!process.env["E2E_REEL"], "tests en mode mock");

// Plus petit PNG valide (1 pixel) et un faux fichier texte, créés en mémoire.
const PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=",
  "base64",
);

test("le donneur ajoute, voit et télécharge ses documents", async ({ page }) => {
  await page.goto("/login");
  await page.getByRole("button", { name: "Entrer comme donneur de démonstration" }).click();
  await page
    .getByRole("navigation", { name: "Espace donneur" })
    .getByRole("link", { name: "Mes documents" })
    .click();
  await expect(page.getByRole("heading", { name: "Mes documents", level: 1 })).toBeVisible();
  await expect(page.getByText("Aucun document pour l'instant.")).toBeVisible();

  // Mauvais type : refusé avant l'envoi.
  await page.locator("#document-file").setInputFiles({
    name: "notes.txt",
    mimeType: "text/plain",
    buffer: Buffer.from("bonjour"),
  });
  await expect(page.getByText("Seuls les fichiers PDF, PNG et JPEG sont acceptés.")).toBeVisible();

  // Trop gros : refusé avant l'envoi.
  await page.locator("#document-file").setInputFiles({
    name: "scan.png",
    mimeType: "image/png",
    buffer: Buffer.alloc(5 * 1024 * 1024 + 1),
  });
  await expect(page.getByText("Fichier trop volumineux : 5\u00a0Mo maximum.")).toBeVisible();

  // Bon fichier : il apparaît dans la liste.
  await page.locator("#document-file").setInputFiles({
    name: "carte-groupe-sanguin.png",
    mimeType: "image/png",
    buffer: PNG,
  });
  await expect(page.getByText("Document ajouté.")).toBeVisible();
  const list = page.getByRole("list", { name: "Mes documents enregistrés" });
  await expect(list.getByText("carte-groupe-sanguin.png")).toBeVisible();

  await list.getByRole("button", { name: "Aperçu" }).click();
  const preview = page.getByRole("dialog");
  await expect(preview.getByRole("img")).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(preview).toBeHidden();
  await expect(list.getByRole("button", { name: "Aperçu" })).toBeFocused();

  // Téléchargement sous le nom d'origine, avec le même contenu.
  const [download] = await Promise.all([
    page.waitForEvent("download"),
    list.getByRole("button", { name: "Télécharger carte-groupe-sanguin.png" }).click(),
  ]);
  expect(download.suggestedFilename()).toBe("carte-groupe-sanguin.png");
  const path = await download.path();
  const { readFileSync } = await import("node:fs");
  expect(readFileSync(path).equals(PNG)).toBe(true);
});
