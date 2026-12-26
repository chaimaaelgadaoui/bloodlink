import {
  createHmac,
  createPrivateKey,
  createSign,
  generateKeyPairSync,
  type KeyObject,
} from "node:crypto";
import { execSync } from "node:child_process";
import { readFileSync } from "node:fs";
import { expect, test, type APIRequestContext } from "@playwright/test";

/**
 * Tests de sécurité des API [SCRUM-255] : IDOR (OWASP API1), jetons, rôles, limitation de débit.
 * Mode API de Playwright (aucun navigateur), contre la VRAIE pile : passerelle -> microservices -> PostgreSQL.
 * Lancer : npx playwright test -c playwright.api.config.ts   (voir docs/tests-securite-api.md)
 *
 * Comptes de test (deux donneurs, deux centres, un administrateur) créés par l'API réelle au démarrage
 * du test : inscription + code lu dans le journal de l'auth-service, administrateur = ADMIN_EMAIL de la pile.
 * Variables : API_URL, JWT_CLE_PRIVEE et JWT_CLE_PUBLIQUE de la pile de test (jetons RS256 forgés), OTP_CODE (défaut 123456), STACK_LOGS ou conteneur auth-service,
 * ADMIN_EMAIL / ADMIN_MOT_DE_PASSE (obligatoire, aucune valeur par défaut).
 */

const OTP = process.env["OTP_CODE"] ?? "123456";
const ADMIN = {
  email: process.env["ADMIN_EMAIL"] ?? "admin@bloodlink.test",
  password: process.env["ADMIN_MOT_DE_PASSE"] ?? "",
};
// [RS256] Paire de clés de la pile de TEST (générée par infra/ci/pile-test.sh, jamais celle d'un vrai déploiement)
const JWT_CLE_PRIVEE = process.env["JWT_CLE_PRIVEE"] ?? "";
const JWT_CLE_PUBLIQUE = process.env["JWT_CLE_PUBLIQUE"] ?? "";
const run = process.env["RUN_ID"] ?? Date.now().toString(36);
const MDP = "Securite#Test2026";
const PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=",
  "base64",
);

type Role = "DONNEUR" | "CENTRE" | "ADMIN";
type Compte = { id: number; email: string; role: Role; jeton: string };

// ---------- Outils : journaux, jetons ----------

function journalAuth(): string {
  const dossier = process.env["STACK_LOGS"];
  if (dossier) return readFileSync(`${dossier}/auth-service.log`, "utf8");
  return execSync("docker logs auth-service 2>&1", { maxBuffer: 64 * 1024 * 1024 }).toString();
}

async function dernierDansJournal(re: RegExp): Promise<string> {
  let trouve = "";
  await expect
    .poll(
      () => {
        const tous = [...journalAuth().matchAll(new RegExp(re.source, "g"))];
        trouve = tous.at(-1)?.[1] ?? "";
        return trouve;
      },
      { timeout: 20_000 },
    )
    .not.toBe("");
  return trouve;
}

const b64 = (o: object | Buffer) =>
  Buffer.from(o instanceof Buffer ? o : JSON.stringify(o)).toString("base64url");

function signerHs256(claims: object, cle: Buffer): string {
  const corps = `${b64({ alg: "HS256", typ: "JWT" })}.${b64(claims)}`;
  return `${corps}.${createHmac("sha256", cle).update(corps).digest("base64url")}`;
}

/** Signature RS256 avec l'en-tête d'un vrai jeton (alg RS256 + kid). */
function signerRs256(entete: string, claims: object, cle: KeyObject): string {
  const corps = `${entete}.${b64(claims)}`;
  return `${corps}.${createSign("RSA-SHA256").update(corps).sign(cle).toString("base64url")}`;
}

const lireClaims = (jeton: string) =>
  JSON.parse(Buffer.from(jeton.split(".")[1] ?? "", "base64url").toString()) as Record<
    string,
    unknown
  >;
const autreClePrivee = generateKeyPairSync("rsa", { modulusLength: 2048 }).privateKey;

const maintenant = () => Math.floor(Date.now() / 1000);
/** Contenu du VRAI jeton (sub, rôle, émetteur iss...), seule l'expiration change. */
const claims = (c: Compte, exp = maintenant() + 3600) => ({ ...lireClaims(c.jeton), exp });

/** Jeton RS256 au bon kid, mais signé avec une AUTRE clé privée que celle de la pile. */
const jetonFalsifie = (c: Compte) =>
  signerRs256(c.jeton.split(".")[0] ?? "", claims(c), autreClePrivee);
/** Confusion d'algorithme : HS256 signé avec la clé PUBLIQUE (connue de tous) comme secret HMAC. */
const jetonConfusionAlg = (c: Compte) =>
  signerHs256({ ...claims(c), role: "ADMIN" }, Buffer.from(JWT_CLE_PUBLIQUE, "base64"));
/** Jeton sans signature (attaque « alg: none »). */
const jetonAlgNone = (c: Compte) =>
  `${b64({ alg: "none", typ: "JWT" })}.${b64({ ...claims(c), role: "ADMIN" })}.`;
/** Vrai jeton dont on a modifié le rôle sans pouvoir le re-signer. */
function jetonModifie(c: Compte): string {
  const [h, , s] = c.jeton.split(".");
  return `${h}.${b64({ ...claims(c), role: "ADMIN" })}.${s}`;
}
/** Vrai jeton re-signé avec la clé privée de la pile, avec une autre expiration. */
const jetonResigne = (c: Compte, exp: number) =>
  signerRs256(
    c.jeton.split(".")[0] ?? "",
    claims(c, exp),
    createPrivateKey({ key: Buffer.from(JWT_CLE_PRIVEE, "base64"), format: "der", type: "pkcs8" }),
  );

// ---------- Comptes réels ----------

async function api(
  request: APIRequestContext,
  methode: "GET" | "POST" | "PUT" | "DELETE",
  chemin: string,
  jeton?: string,
  corps?: unknown,
) {
  return request.fetch(chemin, {
    method: methode,
    headers: { ...(jeton ? { Authorization: `Bearer ${jeton}` } : {}) },
    ...(corps === undefined ? {} : { data: corps }),
    failOnStatusCode: false,
  });
}

async function connecter(request: APIRequestContext, email: string, password: string) {
  const l = await api(request, "POST", "/api/auth/login", undefined, { email, password });
  expect(l.status(), `login ${email}`).toBe(200);
  const { defiId } = (await l.json()) as { defiId: string };
  const v = await api(request, "POST", "/api/auth/verify-otp", undefined, { defiId, code: OTP });
  expect(v.status(), `verify-otp ${email}`).toBe(200);
  return ((await v.json()) as { token: string }).token;
}

function idDuJeton(jeton: string): number {
  return Number(JSON.parse(Buffer.from(jeton.split(".")[1]!, "base64url").toString()).sub);
}

async function creerDonneur(request: APIRequestContext, nom: string, tel: string): Promise<Compte> {
  const email = `sec.donneur.${nom.toLowerCase()}.${run}@bloodlink.test`;
  const r = await api(request, "POST", "/api/auth/register", undefined, {
    nom: `Donneur ${nom}`,
    email,
    password: MDP,
    role: "DONNEUR",
  });
  expect(r.status(), "inscription donneur").toBe(201);
  const id = ((await r.json()) as { id: number }).id;
  const code = await dernierDansJournal(
    new RegExp(`Code de verification \\[DEV\\] pour l'utilisateur ${id} : (\\d{6})`),
  );
  const ve = await api(request, "POST", "/api/auth/verify-email", undefined, { email, code });
  expect(ve.status(), "verify-email").toBe(200);
  const jeton = await connecter(request, email, MDP);
  const p = await api(request, "PUT", "/api/donors/me", jeton, {
    nom: `Donneur ${nom}`,
    email,
    telephone: tel,
    groupeSanguin: "O-",
    dateNaissance: "1995-04-12",
    poids: 68,
    latitude: 33.5731,
    longitude: -7.5898,
  });
  expect([200, 201], `profil donneur : ${await p.text()}`).toContain(p.status());
  return { id: idDuJeton(jeton), email, role: "DONNEUR", jeton };
}

async function creerCentre(
  request: APIRequestContext,
  nom: string,
  jetonAdmin: string,
): Promise<Compte> {
  const email = `sec.centre.${nom.toLowerCase()}.${run}@bloodlink.test`;
  // Au démarrage à froid, l'auth-service peut ne pas encore connaître le center-service (Eureka) : 503, on réessaie.
  const corps = {
    nom: `Centre Securite ${nom} ${run}`,
    email,
    ville: "Casablanca",
    adresse: "10 boulevard Zerktouni",
    latitude: 33.5731,
    longitude: -7.5898,
  };
  let r = await api(request, "POST", "/api/admin/centres", jetonAdmin, corps);
  for (let i = 0; i < 12 && r.status() === 503; i++) {
    await new Promise((ok) => setTimeout(ok, 5_000));
    r = await api(request, "POST", "/api/admin/centres", jetonAdmin, corps);
  }
  expect(r.status(), `création centre : ${await r.text()}`).toBe(201);
  const token = await dernierDansJournal(/activer-compte\?token=([^\s"]+)/);
  const a = await api(request, "POST", "/api/auth/activer-compte", undefined, {
    token,
    password: MDP,
  });
  expect([200, 204], `activation : ${await a.text()}`).toContain(a.status());
  const jeton = await connecter(request, email, MDP);
  return { id: idDuJeton(jeton), email, role: "CENTRE", jeton };
}

// ---------- Fixtures partagées ----------

let d1: Compte, d2: Compte, c1: Compte, c2: Compte, admin: Compte;
let docD1: number; // document du donneur 1
let demandeC1: number; // demande du centre 1
let donD1: number; // don planifié (donneur 1 -> demande du centre 1)

test.beforeAll(async ({ playwright }) => {
  test.setTimeout(180_000);
  expect(ADMIN.password, "définir ADMIN_MOT_DE_PASSE (administrateur de la pile de test)").not.toBe(
    "",
  );
  const request = await playwright.request.newContext({
    baseURL: process.env["API_URL"] ?? "http://localhost:8080",
  });
  const jetonAdmin = await connecter(request, ADMIN.email, ADMIN.password);
  admin = { id: idDuJeton(jetonAdmin), email: ADMIN.email, role: "ADMIN", jeton: jetonAdmin };
  c1 = await creerCentre(request, "Un", jetonAdmin);
  c2 = await creerCentre(request, "Deux", jetonAdmin);
  d1 = await creerDonneur(request, "Un", "0612345601");
  d2 = await creerDonneur(request, "Deux", "0612345602");

  // Ressources du donneur 1 et du centre 1 : ce sont elles que l'autre compte essaiera d'atteindre.
  const doc = await request.post("/api/donors/me/documents", {
    headers: { Authorization: `Bearer ${d1.jeton}` },
    multipart: { fichier: { name: "id.png", mimeType: "image/png", buffer: PNG } },
    failOnStatusCode: false,
  });
  expect(doc.status(), `dépôt document : ${await doc.text()}`).toBe(201);
  docD1 = ((await doc.json()) as { id: number }).id;

  const dem = await api(request, "POST", "/api/requests", c1.jeton, {
    groupeSanguinDemande: "O-",
    quantiteNecessaire: 1,
    urgence: "URGENTE",
    dateExpiration: new Date(Date.now() + 86_400_000).toISOString().slice(0, 19),
  });
  expect(dem.status(), `demande : ${await dem.text()}`).toBe(201);
  demandeC1 = ((await dem.json()) as { id: number }).id;

  const rep = await api(request, "POST", `/api/requests/${demandeC1}/respond`, d1.jeton, {
    reponse: "CONFIRME",
  });
  expect(rep.status(), `réponse donneur : ${await rep.text()}`).toBe(200);
  const reps = await api(request, "GET", `/api/requests/${demandeC1}/responses`, c1.jeton);
  const liste = (await reps.json()) as { don: { id: number | string } }[];
  donD1 = Number(liste[0]!.don.id);
  expect(donD1).toBeGreaterThan(0);
  await request.dispose();
});

// ---------- 1. Inventaire des routes (critères 3, 4, 5) ----------

type Route = {
  nom: string;
  methode: "GET" | "POST" | "PUT";
  chemin: () => string;
  corps?: unknown;
  /** Rôles autorisés : tous les autres doivent recevoir 403. */
  roles: Role[];
  /** Qui représente un appelant légitime (preuve que le test sait distinguer un refus d'un succès). */
  legitime: () => Compte;
};

const routes: Route[] = [
  {
    nom: "Mon profil donneur",
    methode: "GET",
    chemin: () => "/api/donors/me",
    roles: ["DONNEUR"],
    legitime: () => d1,
  },
  {
    nom: "Mon éligibilité",
    methode: "GET",
    chemin: () => "/api/donors/me/eligibility",
    roles: ["DONNEUR"],
    legitime: () => d1,
  },
  {
    nom: "Mes dons",
    methode: "GET",
    chemin: () => "/api/donors/me/donations",
    roles: ["DONNEUR"],
    legitime: () => d1,
  },
  {
    nom: "Mes documents",
    methode: "GET",
    chemin: () => "/api/donors/me/documents",
    roles: ["DONNEUR"],
    legitime: () => d1,
  },
  {
    nom: "Un de mes documents",
    methode: "GET",
    chemin: () => `/api/donors/me/documents/${docD1}`,
    roles: ["DONNEUR"],
    legitime: () => d1,
  },
  {
    nom: "Liste des centres",
    methode: "GET",
    chemin: () => "/api/centers",
    roles: ["DONNEUR", "CENTRE", "ADMIN"],
    legitime: () => d1,
  },
  {
    nom: "Un centre par id",
    methode: "GET",
    chemin: () => `/api/centers/${c1.id}`,
    roles: ["DONNEUR", "CENTRE", "ADMIN"],
    legitime: () => d1,
  },
  {
    nom: "Ma fiche centre",
    methode: "GET",
    chemin: () => "/api/centers/me",
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Donneurs proches du centre",
    methode: "GET",
    chemin: () => "/api/centers/me/nearby-donors",
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Statistiques du centre",
    methode: "GET",
    chemin: () => "/api/centers/me/stats/dons-mensuels",
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Mes stocks",
    methode: "GET",
    chemin: () => "/api/stocks/me",
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Mes alertes de stock",
    methode: "GET",
    chemin: () => "/api/stocks/me/alertes",
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Mon stock d'un groupe",
    methode: "GET",
    chemin: () => "/api/stocks/me/A_POSITIF",
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Créer une demande",
    methode: "POST",
    chemin: () => "/api/requests",
    corps: {
      groupeSanguinDemande: "A+",
      quantiteNecessaire: 1,
      urgence: "NORMALE",
      dateExpiration: "2099-01-01T00:00:00",
    },
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Répondre à une demande",
    methode: "POST",
    chemin: () => `/api/requests/${demandeC1}/respond`,
    corps: { reponse: "DECLINE" },
    roles: ["DONNEUR"],
    legitime: () => d2,
  },
  {
    nom: "Réponses à ma demande",
    methode: "GET",
    chemin: () => `/api/requests/${demandeC1}/responses`,
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Valider un don",
    methode: "POST",
    chemin: () => `/api/donations/${donD1}/validate`,
    roles: ["CENTRE"],
    legitime: () => c1,
  },
  {
    nom: "Mes points de fidélité",
    methode: "GET",
    chemin: () => "/api/loyalty/mes-points",
    roles: ["DONNEUR"],
    legitime: () => d1,
  },
  {
    nom: "Mes échanges",
    methode: "GET",
    chemin: () => "/api/loyalty/mes-echanges",
    roles: ["DONNEUR"],
    legitime: () => d1,
  },
  {
    nom: "Vérifier un code récompense",
    methode: "GET",
    chemin: () => "/api/loyalty/codes/INCONNU",
    roles: ["ADMIN"],
    legitime: () => admin,
  },
  {
    nom: "Utiliser un code récompense",
    methode: "POST",
    chemin: () => "/api/loyalty/codes/INCONNU/utiliser",
    roles: ["ADMIN"],
    legitime: () => admin,
  },
  {
    nom: "Admin : liste des centres",
    methode: "GET",
    chemin: () => "/api/admin/centres",
    roles: ["ADMIN"],
    legitime: () => admin,
  },
  {
    nom: "Admin : journal d'audit",
    methode: "GET",
    chemin: () => "/api/admin/audit/donneurs",
    roles: ["ADMIN"],
    legitime: () => admin,
  },
];

const ROLES: Role[] = ["DONNEUR", "CENTRE", "ADMIN"];
const compteDuRole = (r: Role) => ({ DONNEUR: d1, CENTRE: c1, ADMIN: admin })[r];

test.describe("Jetons : absent, falsifié, modifié, expiré → 401", () => {
  for (const r of routes) {
    test(`${r.methode} ${r.nom}`, async ({ request }) => {
      const url = r.chemin();
      const c = r.legitime();
      const appel = (jeton?: string) => api(request, r.methode, url, jeton, r.corps);

      // Garde-fou : l'appelant légitime n'est refusé ni en 401 ni en 403 (sinon le test ne prouverait rien).
      const ok = await appel(c.jeton);
      expect([401, 403], `${r.methode} ${url} avec un appelant légitime`).not.toContain(
        ok.status(),
      );

      expect((await appel()).status(), "sans jeton").toBe(401);
      expect((await appel("n'importe-quoi")).status(), "jeton illisible").toBe(401);
      expect((await appel(jetonFalsifie(c))).status(), "signé avec une autre clé").toBe(401);
      expect((await appel(jetonAlgNone(c))).status(), "alg none").toBe(401);
      expect((await appel(jetonModifie(c))).status(), "rôle modifié, signature conservée").toBe(
        401,
      );
      if (JWT_CLE_PUBLIQUE) {
        expect(
          (await appel(jetonConfusionAlg(c))).status(),
          "HS256 signé avec la clé publique",
        ).toBe(401);
      }
      if (JWT_CLE_PRIVEE) {
        // Témoin : le même jeton re-signé mais encore valide passe, donc le 401 suivant vient bien de l'expiration
        expect([401, 403], "témoin re-signé valide").not.toContain(
          (await appel(jetonResigne(c, maintenant() + 3600))).status(),
        );
        expect(
          (await appel(jetonResigne(c, maintenant() - 3600))).status(),
          "expiré (bonne signature)",
        ).toBe(401);
      }
    });
  }

  test("jeton expiré et confusion d'algorithme : clés RS256 de la pile fournies", () => {
    expect(JWT_CLE_PRIVEE, "définir JWT_CLE_PRIVEE (clé de la pile de test)").not.toBe("");
    expect(JWT_CLE_PUBLIQUE, "définir JWT_CLE_PUBLIQUE (clé de la pile de test)").not.toBe("");
    // Les faux jetons reprennent le contenu du vrai : il porte bien l'émetteur vérifié par la passerelle
    expect(lireClaims(d1.jeton)["iss"], "émetteur du vrai jeton").toBe("bloodlink-auth");
  });
});

test.describe("Rôles : un rôle non autorisé reçoit 403", () => {
  for (const r of routes) {
    test(`${r.methode} ${r.nom}`, async ({ request }) => {
      for (const role of ROLES.filter((x) => !r.roles.includes(x))) {
        const rep = await api(request, r.methode, r.chemin(), compteDuRole(role).jeton, r.corps);
        expect(rep.status(), `${role} sur ${r.methode} ${r.chemin()}`).toBe(403);
      }
    });
  }
});

// ---------- 2. IDOR : la ressource d'un autre ----------

test.describe("IDOR : la ressource d'un autre donneur ou d'un autre centre → 403 ou 404", () => {
  const refus = [403, 404];

  test("donneur 2 ne lit pas le document du donneur 1", async ({ request }) => {
    const ok = await api(request, "GET", `/api/donors/me/documents/${docD1}`, d1.jeton);
    expect(ok.status(), "le propriétaire lit son document").toBe(200);
    const r = await api(request, "GET", `/api/donors/me/documents/${docD1}`, d2.jeton);
    expect(refus, `document ${docD1} lu par un autre donneur`).toContain(r.status());
    const liste = (await (
      await api(request, "GET", "/api/donors/me/documents", d2.jeton)
    ).json()) as { id: number }[];
    expect(liste.map((d) => d.id)).not.toContain(docD1);
  });

  test("donneur 2 ne lit pas le profil du donneur 1, même en envoyant ses en-têtes d'identité", async ({
    request,
  }) => {
    const r = await request.get("/api/donors/me", {
      headers: {
        Authorization: `Bearer ${d2.jeton}`,
        "X-User-Id": String(d1.id),
        "X-User-Role": "DONNEUR",
        "X-User-Email": d1.email,
      },
      failOnStatusCode: false,
    });
    expect(r.status()).toBe(200);
    expect(((await r.json()) as { email: string }).email).toBe(d2.email);
  });

  test("en-têtes d'identité falsifiés sans jeton → 401", async ({ request }) => {
    const r = await request.get("/api/donors/me", {
      headers: { "X-User-Id": String(d1.id), "X-User-Role": "DONNEUR" },
      failOnStatusCode: false,
    });
    expect(r.status()).toBe(401);
  });

  test("centre 2 ne lit pas les réponses à la demande du centre 1", async ({ request }) => {
    const r = await api(request, "GET", `/api/requests/${demandeC1}/responses`, c2.jeton);
    expect(refus).toContain(r.status());
  });

  test("centre 2 ne valide pas le don du centre 1, et le don reste planifié", async ({
    request,
  }) => {
    const r = await api(request, "POST", `/api/donations/${donD1}/validate`, c2.jeton);
    expect(refus).toContain(r.status());
    const reps = (await (
      await api(request, "GET", `/api/requests/${demandeC1}/responses`, c1.jeton)
    ).json()) as { don: { statut?: string; status?: string } }[];
    const statut = reps[0]!.don.statut ?? reps[0]!.don.status;
    expect(statut, "le don n'a pas été validé par un autre centre").not.toMatch(/VALID/i);
  });

  test("identifiants inexistants → 404, pas 500", async ({ request }) => {
    for (const [m, u] of [
      ["GET", "/api/requests/999999999/responses"],
      ["POST", "/api/donations/999999999/validate"],
      ["GET", "/api/donors/me/documents/999999999"],
      ["GET", "/api/centers/999999999"],
    ] as const) {
      const jeton = u.includes("documents")
        ? d1.jeton
        : u.includes("centers")
          ? d1.jeton
          : c1.jeton;
      const r = await api(request, m, u, jeton);
      expect(r.status(), `${m} ${u}`).toBe(404);
    }
  });

  test("le stock et la fiche d'un centre ne se modifient pas depuis un autre compte", async ({
    request,
  }) => {
    const avant = await (await api(request, "GET", "/api/stocks/me/B_NEGATIF", c1.jeton)).json();
    const maj = await api(request, "PUT", "/api/stocks/me/B_NEGATIF", c2.jeton, {
      quantite: 77,
      seuilAlerte: 5,
    });
    expect([200, 201, 400]).toContain(maj.status());
    const apres = await (await api(request, "GET", "/api/stocks/me/B_NEGATIF", c1.jeton)).json();
    expect(apres, "stock du centre 1 inchangé par le centre 2").toEqual(avant);
  });

  test("la demande d'un autre centre n'apparaît pas dans la liste du centre", async ({
    request,
  }) => {
    const l1 = (await (await api(request, "GET", "/api/requests", c1.jeton)).json()) as {
      id: number | string;
    }[];
    const l2 = (await (await api(request, "GET", "/api/requests", c2.jeton)).json()) as {
      id: number | string;
    }[];
    expect(l1.map((d) => Number(d.id))).toContain(demandeC1);
    expect(l2.map((d) => Number(d.id))).not.toContain(demandeC1);
  });
});

// ---------- 3. Routes internes : non exposées par la passerelle ----------

test.describe("Routes internes des microservices : injoignables par la passerelle", () => {
  for (const chemin of [
    "/internal/donors/by-user/1",
    "/internal/donors/nearby?lat=33&lon=-7&rayonKm=50",
    "/internal/centres",
    "/requests/ouvertes",
    `/requests/${"1"}/donors`,
    "/dons/1/validation",
    "/actuator/env",
  ]) {
    test(`GET ${chemin}`, async ({ request }) => {
      // Aucune route de la passerelle ne correspond : 404, avec ou sans jeton, quel que soit le rôle.
      expect((await api(request, "GET", chemin)).status(), "sans jeton").toBe(404);
      for (const c of [() => d1, () => c1, () => admin]) {
        const r = await api(request, "GET", chemin, c().jeton);
        expect(r.status(), `avec un jeton ${c().role}`).toBe(404);
      }
    });
  }
});

// ---------- 4. Limitation de débit (critère 6, SCRUM-104) ----------

test("6e tentative de connexion rapide depuis la même IP → 429 [SCRUM-104]", async ({
  request,
}) => {
  // Les connexions des tests précédents viennent de la même IP et ont utilisé le compteur de /api/auth/login
  // (5 par minute) : on attend qu'il soit de nouveau plein (60 s au plus) pour compter exactement 5 essais.
  test.setTimeout(150_000);
  await new Promise((fin) => setTimeout(fin, 61_000));
  const statuts: number[] = [];
  for (let i = 0; i < 6; i++) {
    const r = await api(request, "POST", "/api/auth/login", undefined, {
      email: `inconnu.${run}@bloodlink.test`,
      password: "Mauvais#Mdp2026",
    });
    statuts.push(r.status());
  }
  expect(statuts.slice(0, 5), "les 5 premières tentatives ne sont pas limitées").not.toContain(429);
  expect(statuts[5], `statuts : ${statuts.join(",")}`).toBe(429);
});
