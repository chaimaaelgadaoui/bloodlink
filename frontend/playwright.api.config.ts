import { defineConfig } from "@playwright/test";

// Tests de sécurité des API [SCRUM-255] : mode API (request), sans navigateur ni serveur Vite.
// Ils visent la VRAIE pile (passerelle, microservices, PostgreSQL, Kafka), jamais un mock.
//   API_URL      passerelle (défaut http://localhost:8080)
//   JWT_CLE_PRIVEE / JWT_CLE_PUBLIQUE  clés RS256 de la pile de test (jeton expiré, confusion d'algorithme)
//   STACK_LOGS   dossier des journaux (<service>.log) ; sinon `docker logs auth-service`
// Lancer : npx playwright test -c playwright.api.config.ts
export default defineConfig({
  testDir: "./e2e",
  testMatch: "securite-api.spec.ts",
  timeout: 60_000,
  workers: 1,
  fullyParallel: false,
  reporter: [["list"], ["json", { outputFile: "test-results/securite-api.json" }]],
  use: { baseURL: process.env["API_URL"] ?? "http://localhost:8080", trace: "off" },
});
