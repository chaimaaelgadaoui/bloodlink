import { expect, test, type APIRequestContext, type Page } from "@playwright/test";

// Parcours complet sur le VRAI backend (SCRUM-101). Prérequis : tous les services démarrés
// (gateway sur 8080) et le front lancé avec VITE_USE_MOCK=false.
// L'auth-service doit tourner avec un code OTP fixe : OTP_CODE_FIXE=424242 (même valeur que E2E_OTP_CODE).
// Lancement : E2E_REEL=1 npx playwright test e2e/parcours-reel.spec.ts
test.skip(!process.env["E2E_REEL"], "Test sur le vrai backend : définir E2E_REEL=1");

const API = process.env["E2E_API_URL"] ?? "http://localhost:8080";
const PASSWORD = "Idammen2026!";
const OTP = process.env["E2E_OTP_CODE"] ?? "424242";
const suffix = Date.now() % 1_000_000;
const donorEmail = `soukaina.bachir${suffix}@exemple.ma`;
const centreEmail = `crts.casablanca${suffix}@sante.gov.ma`;

/** Crée le compte du centre, sa fiche et son stock O+ par l'API (pas d'écran d'administration). */
async function createCentre(api: APIRequestContext) {
  await api.post(`${API}/api/auth/register`, {
    data: { nom: "CRTS Casablanca", email: centreEmail, password: PASSWORD, role: "CENTRE" },
  });
  const login = await api.post(`${API}/api/auth/login`, {
    data: { email: centreEmail, password: PASSWORD },
  });
  const { defiId } = await login.json();
  const verify = await api.post(`${API}/api/auth/verify-otp`, { data: { defiId, code: OTP } });
  const { token } = await verify.json();
  const headers = { Authorization: `Bearer ${token}` };
  await api.put(`${API}/api/centers/me`, {
    headers,
    data: {
      nom: "Centre Régional de Transfusion Sanguine de Casablanca",
      adresse: "Quartier des Hôpitaux, Casablanca",
      latitude: 33.5779,
      longitude: -7.6185,
      telephone: "+212 522 10 30 40",
    },
  });
  await api.put(`${API}/api/stocks/me/O_POSITIF`, {
    headers,
    data: { quantitePoches: 20, seuilAlerte: 10 },
  });
}

async function menu(page: Page, label: string) {
  await page.locator("aside.sidebar").getByRole("link", { name: label }).click();
}

async function logout(page: Page) {
  await page.locator(".header-actions").getByRole("button", { name: "Déconnexion" }).click();
}

async function login(page: Page, email: string, pro: boolean) {
  const link = pro ? "Espace professionnel" : "Se connecter";
  await page.locator(".header-actions").getByRole("link", { name: link }).click();
  await page
    .getByLabel(/E-mail|Adresse e-mail/)
    .first()
    .fill(email);
  await page.getByLabel("Mot de passe").fill(PASSWORD);
  await page.getByRole("button", { name: "Se connecter", exact: true }).click();
  await otp(page);
}

/** Deuxième étape de la connexion : le code OTP (fixe pendant les tests). */
async function otp(page: Page) {
  await page.getByLabel("Code de vérification").fill(OTP);
  await page.getByRole("button", { name: "Vérifier" }).click();
}

async function stockOPlus(page: Page) {
  const row = page
    .locator(".level-row")
    .filter({ has: page.locator(".blood-badge", { hasText: /^O\+$/ }) });
  return Number(await row.locator(".level-meta strong").innerText());
}

test("parcours réel : inscription, demande, réponse, validation, stock, éligibilité, points", async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  const httpErrors: string[] = [];
  page.on("response", (r) => {
    if (r.url().startsWith(API) && r.status() >= 500) httpErrors.push(`${r.status()} ${r.url()}`);
  });
  await createCentre(request);

  // 1. La donneuse s'inscrit depuis l'interface (auth-service puis donor-service).
  await page.goto("/register");
  await page.getByLabel("Nom complet").fill("Soukaina Bachir");
  await page.getByLabel("Adresse e-mail").fill(donorEmail);
  await page.getByLabel("Téléphone").fill("+212 661 23 45 67");
  await page.getByLabel("Mot de passe").fill(PASSWORD);
  await page.getByLabel("Groupe sanguin").selectOption("O+");
  await page.getByLabel("Date de naissance").fill("2003-05-14");
  await page.getByLabel("Poids (kg)").fill("58");
  await page.getByRole("button", { name: "Créer mon compte" }).click();
  await otp(page);
  await expect(page.getByRole("heading", { name: "Bonjour Soukaina" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Vous pouvez donner votre sang" })).toBeVisible();

  // 2. Le centre publie une demande urgente O+ (request-service, événement demande-creee).
  await logout(page);
  await login(page, centreEmail, true);
  await expect(page).toHaveURL(/\/center\/dashboard/);
  const before = await stockOPlus(page);
  await menu(page, "Demandes urgentes");
  await page.getByLabel("Groupe sanguin").selectOption("O+");
  await page.getByLabel("Quantité").fill("3");
  await page.getByLabel("Urgence").selectOption("CRITIQUE");
  await page.getByLabel(/Date d.expiration/).fill("2099-12-31T10:00");
  await page.getByRole("button", { name: "Envoyer la demande" }).click();
  await expect(
    page.getByText("Demande publiée").or(page.locator(".row-item").first()),
  ).toBeVisible();

  // 3. La donneuse voit l'alerte et confirme.
  await logout(page);
  await login(page, donorEmail, false);
  await menu(page, "Mes alertes");
  const alert = page
    .locator(".alert-card")
    .filter({ has: page.locator(".status", { hasText: "Critique" }) })
    .first();
  await alert.getByRole("button", { name: "Je suis disponible" }).click();
  await expect(alert.getByText("Vous avez confirmé votre disponibilité")).toBeVisible();

  // 4. Le centre valide le don : stock +1 (center-service via l'événement don-valide).
  await logout(page);
  await login(page, centreEmail, true);
  await menu(page, "Réponses des donneurs");
  await page.getByRole("button", { name: "Valider le don" }).first().click();
  await expect(page.getByText("Validé").first()).toBeVisible();
  await menu(page, "Tableau de bord");
  await expect
    .poll(
      async () => {
        await page.reload();
        return stockOPlus(page);
      },
      { timeout: 30_000 },
    )
    .toBe(before + 1);

  // 5. La donneuse : non éligible pendant 56 jours (donor-service) et +100 points (loyalty-service).
  await logout(page);
  await login(page, donorEmail, false);
  await expect(
    page.getByRole("heading", { name: /Prochain don possible dans 56 jours/ }),
  ).toBeVisible({ timeout: 30_000 });
  await menu(page, "Ma fidélité");
  await expect(page.getByTestId("points-balance")).toHaveText("100", { timeout: 30_000 });

  expect(httpErrors).toEqual([]);
});
