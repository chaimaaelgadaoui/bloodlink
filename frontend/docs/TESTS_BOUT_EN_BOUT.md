# Tests de bout en bout — SCRUM-101

Membre 4 (frontend). Dernière exécution : 23/11/2026.

## Deux séries de tests

| Fichier                     | Mode                | Ce qui est testé                                                                                          |
| --------------------------- | ------------------- | --------------------------------------------------------------------------------------------------------- |
| `e2e/parcours.spec.ts`      | Mock (sans backend) | 7 tests : parcours complet, gardes de rôle, inscription, 3 langues, seuil d'alerte, échange de récompense |
| `e2e/parcours-reel.spec.ts` | **Vrai backend**    | Le parcours complet à travers la gateway et les microservices                                             |

### Lancer les tests en mode mock

```bash
cd frontend
npm run e2e
```

### Lancer le test sur le vrai backend

1. Démarrer PostgreSQL et Kafka : `docker compose -f infra/docker-compose.yml up -d postgres kafka kafka-init`
2. Démarrer dans l'ordre : config-server, eureka-server, api-gateway, auth-service, donor-service, center-service, request-service, matching-service, loyalty-service
   (center-service et loyalty-service attendent `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`)
3. Lancer le front en mode réel : `VITE_USE_MOCK=false npm run dev`
4. Dans un autre terminal : `E2E_REEL=1 npx playwright test e2e/parcours-reel.spec.ts`

## Parcours testé sur le vrai backend ✅

| Étape                                             | Services traversés                                | Résultat             |
| ------------------------------------------------- | ------------------------------------------------- | -------------------- |
| La donneuse s'inscrit (compte, connexion, profil) | gateway → auth-service → donor-service            | ✅                   |
| Elle est éligible                                 | donor-service                                     | ✅                   |
| Le centre publie une demande O+ critique          | gateway → request-service (Kafka `demande-creee`) | ✅                   |
| La donneuse voit l'alerte et confirme             | request-service                                   | ✅                   |
| Le centre valide le don                           | request-service (Kafka `don-valide`)              | ✅                   |
| Le stock O+ augmente de 1                         | center-service (consomme `don-valide`)            | ✅                   |
| La donneuse n'est plus éligible pendant 56 jours  | donor-service (consomme `don-valide`)             | ✅                   |
| Elle gagne 100 points                             | loyalty-service (consomme `don-valide`)           | ✅                   |
| Elle échange 100 points contre un code            | loyalty-service                                   | ✅ (testé à la main) |
| Statistiques : dons par mois et stock             | request-service + center-service                  | ✅ (testé à la main) |

Communication **synchrone** (REST via la gateway) et **asynchrone** (Kafka `don-valide` consommé par 3 services) vérifiées sur le même parcours.

## Bugs trouvés et corrigés

| #   | Service         | Problème                                                                                                                                    | Correction                                                                     |
| --- | --------------- | ------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| 1   | api-gateway     | Le request-service expose `/requests` et `/dons` sans `/api` : toutes les requêtes du front arrivaient en 404                               | `RewritePath=/api/(?<segment>.*), /${segment}` sur la route du request-service |
| 2   | request-service | Pas de dépendance `spring-cloud-starter-netflix-eureka-client` : le service ne s'inscrivait pas dans Eureka, la gateway répondait 503       | Dépendance et BOM Spring Cloud ajoutés au `pom.xml`                            |
| 3   | frontend        | Contrat différent du backend (préfixe `/api/auth`, inscription en 3 étapes, `A_POSITIF`, `niveauUrgence`, `/api/stocks/me`, `/mes-points`…) | Couche de traduction `src/api/backend.ts`                                      |
| 4   | frontend        | Les dons du mois en cours n'apparaissaient pas dans les statistiques                                                                        | Mois en cours inclus                                                           |

## Points encore ouverts (à traiter par l'équipe)

| #   | Service          | Problème                                                                                                  | Impact                                                         | Proposition                                                                   |
| --- | ---------------- | --------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| A   | matching-service | Appelle `GET /api/donors?groupes=…`, qui n'existe pas dans le donor-service                               | Aucun donneur n'est « notifié » : `notifies = 0` dans le suivi | Ajouter une route interne dans le donor-service (Membre 1 + Membre 2)         |
| B   | auth-service     | N'importe qui peut s'inscrire avec le rôle `CENTRE`                                                       | Faille de sécurité : un faux centre peut valider des dons      | N'autoriser que `DONNEUR` à l'inscription ; comptes centres créés par l'ADMIN |
| C   | center-service   | Pas de route publique des réserves                                                                        | La page « Réserves de sang » est vide en mode réel             | `GET /api/public/reserves` sans données personnelles                          |
| D   | donor-service    | Pas de route « donneurs proches d'un centre »                                                             | La carte des donneurs est vide en mode réel                    | Route interne appelée par le center-service (OpenFeign)                       |
| E   | loyalty-service  | Le catalogue est vide tant qu'un ADMIN ne crée pas de récompense, et aucun compte ADMIN ne peut être créé | Rien à échanger en mode réel                                   | Script SQL de départ (partenaires et récompenses)                             |
| F   | infra            | Pas encore de docker-compose qui lance tout le projet (SCRUM-91)                                          | Le test réel se lance service par service                      | Ajouter les 10 services au docker-compose                                     |
