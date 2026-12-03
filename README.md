# 🩸 BloodLink

[![CI](https://github.com/chaimaaelgadaoui/bloodlink/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/chaimaaelgadaoui/bloodlink/actions/workflows/ci.yml)

Plateforme de mise en relation entre centres de transfusion et donneurs de sang, basée sur une architecture **microservices** (Spring Boot / Spring Cloud) et une communication événementielle (**Kafka**).

Quand un centre manque d'un groupe sanguin, il crée une **demande urgente** : le système trouve les donneurs compatibles, éligibles et proches, les notifie, suit leurs réponses, valide le don, met à jour le stock et crédite des points de fidélité.

---

## 🏗️ Architecture

| Dossier | Rôle | Port (dev) |
|---|---|---|
| `config-server` | Configuration centralisée (Spring Cloud Config) | 8888 |
| `eureka-server` | Annuaire des services (Service Discovery) | 8761 |
| `api-gateway` | Point d'entrée unique, routage, JWT, rate limiting | 8080 |
| `donor-service` | Donneurs, profil, éligibilité, documents | 8081 |
| `request-service` | Demandes urgentes, réponses des donneurs, dons | 8082 |
| `matching-service` | Compatibilité sanguine, distance, sélection des donneurs | 8083 |
| `center-service` | Centres, stock de sang, seuils d'alerte | 8084 |
| `notification-service` | Emails / SMS simulés | 8085 |
| `loyalty-service` | Points, niveaux, récompenses | 8086 |
| `frontend` | Interface web (Angular ou React — à décider) | 4200 / 5173 |
| `infra` | docker-compose, Prometheus, Grafana, scripts | — |
| `docs` | Diagrammes, maquettes, rapports | — |

**Événements Kafka :** `demande-creee` → `donneurs-trouves` → `don-valide`

---

## ✅ Prérequis

- **Java 21** (`java -version`)
- **Maven 3.9+** (ou le wrapper `./mvnw` de chaque service)
- **Docker** + Docker Compose
- **Node.js 20+** (frontend)
- **Git**

---

## 🚀 Lancer le projet

```bash
# 1. Cloner
git clone <URL_DU_DEPOT>
cd bloodlink

# 2. Infrastructure (PostgreSQL, Kafka…) — disponible à partir du sprint 1
docker compose -f infra/docker-compose.yml up -d

# 3. Démarrer les services dans cet ordre
#    config-server → eureka-server → api-gateway → autres services
cd config-server && ./mvnw spring-boot:run

# 4. Frontend
cd frontend && npm install && npm start
```

### 🚦 Limitation du nombre de requêtes (rate limiting)

La gateway limite le nombre de requêtes pour bloquer la force brute et les abus (SCRUM-104).
Au-delà de la limite, elle répond **`429 Too Many Requests`** avec l'en-tête **`Retry-After`**
(nombre de secondes à attendre), **sans appeler le service**.

| Routes | Limite par défaut | Compteur | Variable |
|---|---|---|---|
| Routes sensibles : `login`, `verify-otp`, `verify-email`, `activer-compte`, `register`, `resend-otp`, `resend-verification`, `2fa/setup-connexion`, `2fa/activer`, `2fa/desactiver` | **5 / minute** | par adresse IP **et** par route | `RATE_LIMIT_CONNEXION_PAR_MINUTE` |
| Toutes les autres routes | **100 / minute** | par utilisateur connecté (par IP sans jeton) | `RATE_LIMIT_UTILISATEUR_PAR_MINUTE` |

- L'adresse IP utilisée est celle de la connexion. L'en-tête `X-Forwarded-For` est ignoré, car le client peut l'écrire lui-même.
- Le frontend peut lire `Retry-After` (exposé par CORS) pour afficher « réessayez dans X secondes ».

**Redis (service `redis` de `infra/docker-compose.full.yml`)** garde les compteurs. Il est sécurisé :

- **aucun port publié** : il n'est joignable que par la gateway, sur le réseau Docker ;
- utilisateur `default` **désactivé** ; la gateway utilise l'utilisateur ACL **`gateway`**, limité aux commandes du rate limiting (`EVAL`, `EVALSHA`, `GET`, `SETEX`, `TIME`) et aux clés `request_rate_limiter.*` ;
- mot de passe **`REDIS_GATEWAY_PASSWORD`** dans `infra/.env` (Docker refuse de démarrer s'il manque) ;
- **sans persistance** : pas de volume, ni sauvegarde RDB ni AOF (les compteurs sont temporaires).

Côté gateway : `REDIS_HOST` (défaut `localhost`), `REDIS_PORT` (défaut `6379`), `REDIS_GATEWAY_USER` (défaut `gateway`), `REDIS_GATEWAY_PASSWORD`, avec un délai court (0,5 s) pour ne jamais bloquer une requête.

**Si Redis est indisponible**, la gateway **laisse passer les requêtes** (pas de limitation pendant la panne) : pas d'erreur 500, pas d'attente longue. Ce choix privilégie la **disponibilité** de BloodLink ; la double authentification protège toujours la connexion pendant la panne. Ce comportement est vérifié par le test `RateLimitingSansRedisTest`. En lançant la gateway avec `mvnw` (hors Docker), Redis n'est pas joignable : la limitation est donc désactivée en local.

**Tests** (api-gateway, Docker nécessaire) : `RateLimitingTest` (6 connexions rapides depuis la même IP → la 6e reçoit 429 avec `Retry-After: 12`, avec un Redis qui a les mêmes règles ACL que le Compose) et `RateLimitingSansRedisTest`.

### 📊 Monitoring (Prometheus + Grafana)

```bash
# 1. Copier infra/.env.example vers infra/.env et renseigner GRAFANA_ADMIN_PASSWORD
# 2. Démarrer le monitoring
docker compose -f infra/docker-compose.yml --profile monitoring up -d
```

- Prometheus : http://localhost:9090 (onglet *Status → Targets* : un service éteint apparaît DOWN)
- Grafana : http://localhost:3000, dashboard **BloodLink - Services** (UP/DOWN, requêtes/s, temps de réponse, erreurs 5xx, mémoire, Circuit Breaker CLOSED/OPEN du matching-service — visible après le premier appel au donor-service)
- Les métriques viennent de `/actuator/prometheus` sur chaque service ; les cibles sont dans `infra/prometheus/prometheus.yml`.

- Tableau Eureka : http://localhost:8761
- API via la gateway : http://localhost:8080/api/...

> ℹ️ Cette section sera complétée au fur et à mesure (sprint 4 : une seule commande `docker compose up`).

---

### 🔑 Créer le premier administrateur

Le compte **ADMIN** ne peut pas être créé par `/register`. Il est créé **automatiquement au démarrage de l'auth-service** à partir de deux variables de `infra/.env` (fichier ignoré par Git, jamais commité) :

```env
ADMIN_EMAIL=admin@votre-domaine.ma
ADMIN_MOT_DE_PASSE=un-mot-de-passe-fort-de-12-caracteres-minimum
```

1. Renseigner ces deux variables dans `infra/.env` (modèle : `infra/.env.example`).
2. (Re)démarrer l'auth-service : `docker compose -f infra/docker-compose.yml up -d auth-service`
3. Vérifier dans les logs : `Compte administrateur cree au demarrage : ...`
4. Se connecter avec cet e-mail et ce mot de passe. À la première connexion, configurer la double authentification (application TOTP : Google Authenticator, Microsoft Authenticator…) et conserver les codes de secours en lieu sûr.

Règles :
- le mot de passe doit faire **au moins 12 caractères**, sinon le compte n'est pas créé (avertissement dans les logs) ;
- si un compte existe déjà avec cet e-mail, il **n'est pas modifié** : changer `ADMIN_MOT_DE_PASSE` après coup ne change pas le mot de passe ;
- le mot de passe n'est jamais écrit dans les logs ni dans le code.

Une fois connecté, l'administrateur gère les comptes des centres via `/api/admin/centres` (lister, créer, désactiver, réactiver, renvoyer le lien d'activation). Ces routes sont refusées (403) à tout autre rôle, par la gateway et par l'auth-service. Le centre créé reçoit un e-mail d'activation (lien valable 48 h) et choisit lui-même son mot de passe : l'administrateur ne le connaît jamais.

### 🧾 Audit trail : qui a consulté quelles données donneur

Chaque lecture de données d'un donneur par le donor-service est tracée dans la table `audit_acces_donneur` [SCRUM-109] : **qui** (id et rôle de l'utilisateur, ou `SERVICE` pour un appel de service à service), **quoi** (`PROFIL_CONSULTE`, `ELIGIBILITE_CONSULTEE`, `HISTORIQUE_CONSULTE`, `DOCUMENTS_LISTES`, `DOCUMENT_TELECHARGE`, `DONNEURS_PROCHES_CONSULTES`, `DONNEURS_RECHERCHES`), **quel donneur** (id du profil) et **quand**. Le journal ne contient jamais de donnée du donneur (nom, e-mail, téléphone, groupe sanguin, position), seulement des identifiants.

L'administrateur le consulte (lecture seule, la plus récente d'abord, 20 lignes par page, 100 au maximum) :

```
GET /api/admin/audit/donneurs?donneurId=17&acteurId=5&depuis=2026-12-01T00:00:00&jusqua=2026-12-31T23:59:59&page=0&taille=20
```

Tous les filtres sont facultatifs. Route refusée (403) à tout rôle autre qu'ADMIN, par la gateway et par le donor-service.

Pour tracer un nouvel accès, poser `@AuditAcces(action = "...", cible = ...)` sur la méthode de service concernée : l'aspect `AuditAccesAspect` écrit la ligne après un retour normal. Si l'écriture de l'audit échoue, l'accès échoue aussi (pas d'accès sans trace).

### 🛡️ Analyse des dépendances (SCA)

Le workflow `.github/workflows/sca.yml` [SCRUM-108] cherche les failles connues dans les dépendances et les images Docker, à chaque Pull Request vers `main` et chaque lundi :

- **Trivy (dépendances)** : lit les `pom.xml` et `package-lock.json` ;
- **Trivy (images)** : construit puis scanne l'image Docker de chaque service ;
- **OWASP Dependency-Check** : second avis sur les dépendances Maven (nécessite le secret GitHub `NVD_API_KEY`, gratuit sur nvd.nist.gov ; sans lui, ce job est ignoré).

Le pipeline devient **rouge** si une faille **CRITICAL avec correctif disponible** est trouvée. Les failles HIGH sont seulement listées dans les rapports (artefacts du workflow).

Lancer Trivy en local (Docker suffit, rien à installer) :

```bash
docker run --rm -v "$PWD:/src" -v trivy-cache:/root/.cache aquasec/trivy:0.77.0 fs   --scanners vuln --severity CRITICAL,HIGH --skip-dirs "**/node_modules" --skip-dirs "**/target" /src
```

Si Maven Central répond « 429 Too Many Requests », ajouter `-v "$HOME/.m2:/root/.m2:ro" --offline-scan` pour lire le cache Maven local.

Corriger une faille : mettre à jour la dépendance (souvent la version de Spring Boot dans le `pom.xml`), puis relancer `./mvnw verify`. Faux positif ou faille sans correctif : l'ajouter à `.trivyignore` (ou `.dependency-check-suppressions.xml`) **avec un commentaire qui justifie** l'exception.

## 🤝 Contribuer

Avant de coder, lis **[CONTRIBUTING.md](CONTRIBUTING.md)** : branches `feature/*`, Pull Request obligatoire, format des commits.

En bref :
```bash
git checkout main && git pull
git checkout -b feature/SCRUM-XX-description-courte
# ... travail ...
git commit -m "feat(donor): ajouter l'entité Donneur [SCRUM-XX]"
git push -u origin feature/SCRUM-XX-description-courte
# puis ouvrir une Pull Request vers main
```



## 📋 Gestion de projet

Backlog et sprints sur **Jira** (projet SCRUM). Mettre la clé du ticket (ex. `SCRUM-47`) dans le nom de branche, les commits et le titre de PR : Jira les relie automatiquement au ticket.

## Sécurité du code : analyse SAST

Chaque pull request vers `main` est analysée par **SonarQube Cloud** (check **SAST SonarQube**) : une nouvelle vulnérabilité ou un Security Hotspot non revu bloque la fusion. Fonctionnement, lecture des alertes et règles à respecter : [docs/sast-sonarqube.md](docs/sast-sonarqube.md).
