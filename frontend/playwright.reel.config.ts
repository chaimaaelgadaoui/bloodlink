import { defineConfig, devices } from "@playwright/test";

// Tests d'intégration : le frontend (VITE_USE_MOCK=false) parle à la vraie gateway (http://localhost:8080)
// et aux microservices. Lancer la pile avant : npx playwright test -c playwright.reel.config.ts
export default defineConfig({
  testDir: "./e2e-reel",
  timeout: 120_000,
  workers: 1,
  use: {
    baseURL: "http://localhost:5173",
    trace: "off",
    locale: "fr-FR",
    timezoneId: "Africa/Casablanca",
  },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
  webServer: {
    command: "npm run dev",
    url: "http://localhost:5173",
    reuseExistingServer: false,
    env: { VITE_USE_MOCK: "false", VITE_API_URL: "http://localhost:8080" },
  },
});
