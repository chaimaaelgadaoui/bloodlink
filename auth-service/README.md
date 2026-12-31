# auth-service

Inscription, connexion et JWT (port 8087). Routes publiques via la gateway : `/api/auth/**`.

## Connexion en deux étapes (OTP)

1. `POST /api/auth/login` `{ email, password }` : si le mot de passe est bon, un code à 6 chiffres est envoyé
   par e-mail. Réponse : `{ otpRequis: true, defiId, email (masqué), expiresIn }`, sans JWT.
2. `POST /api/auth/verify-otp` `{ defiId, code }` : code correct → `{ token, type, userId, email, role, expiresIn }`.
3. `POST /api/auth/resend-otp` `{ defiId }` : nouveau code, au plus toutes les 30 secondes (sinon 429).

Le code est valable 5 minutes, à usage unique, et le défi est annulé après 5 codes faux. Il est gardé haché (SHA-256).

## Envoi des codes par Gmail (sur n'importe quelle machine)

**Sans rien configurer**, l'OTP fonctionne : le code s'affiche dans la console d'auth-service
(`[OTP simule] Code de connexion pour ... : 123456`).

Pour recevoir les codes dans la boîte mail, une fois par machine :

1. Avoir un mot de passe d'application Gmail : https://myaccount.google.com/apppasswords
   (le compte doit avoir la validation en deux étapes). Il se partage en privé, **jamais dans Git**.
2. À la racine du dépôt, dans PowerShell :

   ```powershell
   .\infra\set-gmail-credentials.ps1
   ```

   La saisie est masquée ; les valeurs vont dans `infra/.env`, ignoré par Git.
3. Redémarrer auth-service. Il lit `infra/.env` tout seul, qu'il soit lancé avec `mvnw` depuis `auth-service`
   ou depuis la racine du dépôt (IDE).

## Tests e2e sur le vrai backend

Le test `frontend/e2e/parcours-reel.spec.ts` a besoin d'un code connu : mettre `OTP_CODE_FIXE=424242` et `OTP_CODE_FIXE_AUTORISE=true` dans
`infra/.env` (à retirer ensuite : sans la seconde variable, l'auth-service refuse de démarrer), puis lancer `E2E_REEL=1 npx playwright test e2e/parcours-reel.spec.ts`.
