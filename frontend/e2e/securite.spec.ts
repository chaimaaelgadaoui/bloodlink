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
