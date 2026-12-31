# Tests de sécurité des API [SCRUM-255]

Tests automatiques de la faille n°1 du Top 10 OWASP API (BOLA / IDOR) et des contrôles d'accès, dans la phase « Tests » du cycle DevSecOps. Ils visent la **vraie pile** (passerelle, microservices, PostgreSQL, Kafka, Redis), jamais un mock.

- Fichier : `frontend/e2e/securite-api.spec.ts` (Playwright en mode API, sans navigateur)
- Configuration : `frontend/playwright.api.config.ts` (le test est exclu de `npm run e2e`, qui tourne en mode mock)
- Pile de test : `infra/ci/pile-test.sh start|stop` (clés générées à chaque lancement, dont la paire RSA des jetons RS256 ; rien de versionné)
- CI : `.github/workflows/securite-api.yml`, à chaque pull request vers `main` (check **Tests de sécurité des API**)

## Lancer en local

```bash
for s in config-server eureka-server auth-service api-gateway donor-service center-service request-service loyalty-service; do (cd $s && ./mvnw -q -DskipTests package); done
infra/ci/pile-test.sh start                 # Docker + JDK 21 ; ~1 minute
source /tmp/bloodlink-pile/env              # JWT_CLE_PRIVEE, JWT_CLE_PUBLIQUE, ADMIN_*, STACK_LOGS
cd frontend && npx --no-install playwright test -c playwright.api.config.ts
infra/ci/pile-test.sh stop
```

Avec la pile Docker Compose complète (`docker compose up`), définir `API_URL`, `JWT_CLE_PRIVEE` et `JWT_CLE_PUBLIQUE` (celles de `infra/.env`), `ADMIN_EMAIL`, `ADMIN_MOT_DE_PASSE`, `OTP_CODE` (pile avec `TOTP_OBLIGATOIRE=false`, `OTP_CODE_FIXE` et `OTP_CODE_FIXE_AUTORISE=true`) ; sans `STACK_LOGS`, le test lit `docker logs auth-service`.

## Comptes de test

Créés par l'API réelle au début de chaque exécution, avec un identifiant d'exécution unique : 2 donneurs (inscription, code de vérification lu dans le journal de l'auth-service, profil), 2 centres (créés par l'administrateur, lien d'activation lu dans le journal), 1 administrateur (`ADMIN_EMAIL`). Le donneur 1 dépose un document et répond à la demande du centre 1 : ce sont les ressources que l'autre compte tente d'atteindre.

## Routes testées (critères 1, 3, 4, 5)

Pour chaque ligne : sans jeton, jeton illisible, jeton RS256 signé avec une autre clé privée, `alg: none`, confusion d'algorithme (HS256 signé avec la clé publique), rôle modifié avec la signature conservée, jeton expiré signé avec la vraie clé privée → **401** ; chaque rôle non listé → **403** ; le rôle légitime n'est refusé ni en 401 ni en 403.

| Route (via la passerelle) | Rôle autorisé | Autres rôles |
| --- | --- | --- |
| `GET /api/donors/me`, `/eligibility`, `/donations`, `/documents` | DONNEUR | 403 |
| `GET /api/donors/me/documents/{id}` | DONNEUR (propriétaire) | 403 |
| `GET /api/centers`, `GET /api/centers/{id}` | tout compte connecté (annuaire) | — |
| `GET /api/centers/me`, `/me/nearby-donors`, `/me/stats/dons-mensuels` | CENTRE | 403 |
| `GET /api/stocks/me`, `/me/alertes`, `/me/{groupe}` | CENTRE | 403 |
| `POST /api/requests` | CENTRE | 403 |
| `POST /api/requests/{id}/respond` | DONNEUR | 403 |
| `GET /api/requests/{id}/responses` | CENTRE (propriétaire de la demande) | 403 |
| `POST /api/donations/{id}/validate` | CENTRE (propriétaire de la demande) | 403 |
| `GET /api/loyalty/mes-points`, `/mes-echanges` | DONNEUR | 403 |
| `GET /api/loyalty/codes/{code}`, `POST /api/loyalty/codes/{code}/utiliser` | ADMIN | 403 |
| `GET /api/admin/centres`, `GET /api/admin/audit/donneurs` | ADMIN | 403 |

## IDOR (critère 2)

| Scénario | Attendu |
| --- | --- |
| Donneur 2 lit le document du donneur 1 (`/api/donors/me/documents/{id}`) | 403 ou 404, absent de sa liste |
| Donneur 2 envoie `X-User-Id`/`X-User-Role` du donneur 1 avec son propre jeton | La passerelle les efface : il reçoit son propre profil |
| En-têtes d'identité sans jeton | 401 |
| Centre 2 lit les réponses à la demande du centre 1 | 403 ou 404 |
| Centre 2 valide le don du centre 1 | 403 ou 404, le don n'est pas validé |
| Centre 2 modifie un stock | Le stock du centre 1 est inchangé |
| Liste des demandes du centre 2 | Ne contient pas la demande du centre 1 |
| Identifiants inexistants | 404, jamais 500 |
| Routes `/internal/**`, `/requests/**`, `/dons/**`, `/actuator/env` (services) | 404 par la passerelle, quel que soit le jeton |

## Limitation de débit (critère 6)

La pile de test démarre Redis avec la même ACL que `infra/docker-compose.full.yml` (seul l'utilisateur `gateway` existe, mot de passe généré à chaque lancement). Le test 429 tourne toujours : la limitation de débit fait partie de la pile (SCRUM-104 fusionné).

Test : 6 connexions rapides avec le même e-mail inconnu depuis la même IP. Les 5 premières passent, la 6e renvoie **429**. Les connexions des tests précédents partent de la même IP et vident le compteur de `/api/auth/login` (5 par minute) : le test attend d'abord 61 secondes que ce compteur soit plein. Pour la même raison, deux lancements à moins d'une minute d'intervalle sur la même pile peuvent recevoir un 429 dès la préparation ; en CI, la pile est neuve à chaque job.

Résultat du 25/12/2026 sur la pile de test : 63 tests, 63 réussis (dont le 429).

## Quand un test échoue (critère 8)

Créer une sous-tâche Jira du ticket concerné pour la responsable du service : routes `/api/donors` → donor-service, `/api/centers` et `/api/stocks` → center-service, `/api/requests` et `/api/donations` → request-service, `/api/loyalty` → loyalty-service, `/api/auth` et `/api/admin/centres` → auth-service, jetons et routage → api-gateway. Le rapport JSON est conservé comme artefact du workflow.
