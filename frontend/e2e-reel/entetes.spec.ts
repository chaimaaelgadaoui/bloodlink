import { appendFileSync } from "node:fs";
import { expect, test } from "@playwright/test";

import { SORTIE, tracerErreurs } from "./aide";

// SCRUM-111 : en-têtes de sécurité réellement servis avec le frontend, et absence de violation CSP.
// À lancer contre le frontend servi par Nginx (FRONT_URL), pas contre le serveur de dev.
const ATTENDUS = {
  "x-content-type-options": "nosniff",
  "x-frame-options": "DENY",
  "referrer-policy": "strict-origin-when-cross-origin",
};

for (const route of ["/", "/login", "/reserves", "/register"]) {
  test(`en-têtes de sécurité sur ${route}`, async ({ page }) => {
    tracerErreurs(page, `H${route}`);
    const reponse = await page.goto(route);
    const h = reponse!.headers();
    for (const [nom, valeur] of Object.entries(ATTENDUS)) expect(h[nom]).toBe(valeur);
    const csp = h["content-security-policy"] ?? "";
    expect(csp).toContain("script-src 'self'");
    expect(csp).toContain("frame-ancestors 'none'");
    appendFileSync(
      `${SORTIE}/entetes.log`,
      `${route}\n` +
        [...Object.keys(ATTENDUS), "content-security-policy", "permissions-policy"]
          .map((n) => `  ${n}: ${h[n]}`)
          .join("\n") +
        "\n",
    );
    await page.waitForLoadState("networkidle");
  });
}

test("un script injecté dans la page est bloqué par la CSP", async ({ page }) => {
  await page.goto("/login");
  const execute = await page.evaluate(async () => {
    (window as unknown as { __xss?: boolean }).__xss = false;
    const s = document.createElement("script");
    s.textContent = "window.__xss = true";
    document.body.appendChild(s);
    await new Promise((r) => setTimeout(r, 200));
    return (window as unknown as { __xss?: boolean }).__xss;
  });
  expect(execute).toBe(false);
});
