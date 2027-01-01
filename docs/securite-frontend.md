# Sécurité du frontend (SCRUM-111)

## Contrôle d'accès
- Les routes sont protégées par rôle (DONOR, CENTER, ADMIN) dans le routeur ; un rôle non autorisé est redirigé.
- Un jeton absent, expiré ou modifié à la main renvoie vers `/login` et la session locale est purgée.
- Côté serveur, la passerelle revalide le jeton à chaque appel : `401` si le jeton est invalide, `403` si le rôle ne convient pas (`/api/admin/**` réservé à ADMIN).
- Tests : `e2e/securite.spec.ts` (mode mock) et test G de `e2e-reel/refonte.spec.ts` (vraie pile).

## Stockage du jeton
- Le jeton JWT est conservé dans `localStorage` sous la clé `bloodlink_token` (`src/api/session.ts`) et envoyé en `Authorization: Bearer`.
- Risque : un script injecté (XSS) pourrait lire `localStorage`. Un cookie `HttpOnly` évite ce risque mais impose une protection CSRF et un domaine commun entre le frontend et la passerelle, ce qui n'est pas le cas ici (API sur un autre port/origine, CORS limité aux origines du frontend).
- Mesures retenues pour limiter le risque :
  - durée de vie du jeton : 1 h (`expiration-ms: 3600000`) ; l'expiration est aussi vérifiée côté client ;
  - purge de la session sur `401` et à l'expiration ;
  - le jeton n'apparaît jamais dans une URL ni dans un journal ;
  - CSP `script-src 'self'` : aucun script externe ni en ligne ne peut s'exécuter ;
  - aucun `eval`, aucun `innerHTML` ; le seul `dangerouslySetInnerHTML` (`components/ui/chart.tsx`) injecte du CSS dont les couleurs et identifiants passent par une liste blanche (`src/lib/css-safe.ts`) ;
  - `X-Frame-Options: DENY` et `frame-ancestors 'none'` contre le détournement de clic.
- `style-src 'unsafe-inline'` est conservé car les composants graphiques et Leaflet posent des styles en ligne ; il n'autorise pas l'exécution de script.

## Secrets
- Seules trois variables sont lues par le build : `VITE_USE_MOCK`, `VITE_API_URL`, `VITE_DEMO`. Aucune n'est un secret ; elles sont publiques par construction.
- `MOCK_SECRET` (`twoFactorApi.ts`) est une constante de démonstration du mode mock, sans lien avec un compte réel.
- Un test (`src/test/securite-statique.test.ts`) échoue si une autre variable `import.meta.env` est lue ou si `dangerouslySetInnerHTML` apparaît ailleurs.

## En-têtes HTTP (Nginx, `frontend/docker/nginx.conf.template`)
Définis au niveau du serveur et répétés dans `location /` (Nginx n'hérite pas des `add_header`).

| En-tête | Valeur |
|---|---|
| Content-Security-Policy | `default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self' data: blob: https://*.tile.openstreetmap.org; connect-src 'self' ${API_ORIGIN}; frame-ancestors 'none'; base-uri 'self'; form-action 'self'; object-src 'none'` |
| X-Content-Type-Options | `nosniff` |
| X-Frame-Options | `DENY` |
| Referrer-Policy | `strict-origin-when-cross-origin` |
| Permissions-Policy | `camera=(), microphone=(), geolocation=(self)` |

### Vérification
- Test statique des fichiers de configuration : `npx vitest run src/test/securite-statique.test.ts`.
- Test navigateur sur le frontend servi avec ces en-têtes : `FRONT_URL=http://localhost:5173 npx playwright test -c playwright.reel.config.ts entetes.spec.ts` (écrit la capture dans `entetes.log` du dossier `STACK_LOGS`).
- Le parcours complet de `e2e-reel/refonte.spec.ts` (inscription, OTP, demande, don, documents avec aperçu, carte, statistiques) a été rejoué avec ces en-têtes : 7 tests réussis, aucune violation CSP relevée.

### Hors périmètre
HTTPS et HSTS relèvent du déploiement (reverse proxy TLS) ; les tests IDOR de l'API sont traités dans SCRUM-255.
