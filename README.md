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

> **Pile complète (démo, test de bout en bout) :** suivre [infra/README-docker.md](infra/README-docker.md). La procédure de test d'intégration et ses résultats sont dans [docs/tests/scrum-256-test-integration.md](docs/tests/scrum-256-test-integration.md) [SCRUM-256].
>
> Les commandes ci-dessous décrivent le mode **hybride** (développement d'un service sur le PC).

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

### 🔒 Gestion des secrets

Aucun mot de passe ni aucune clé n'est écrit dans le code ou dans Git (SCRUM-103).
Tous les secrets sont dans **`infra/.env`**, ignoré par Git, à créer à partir de `infra/.env.example`.

| Variable | Utilisée par | Remarque |
|---|---|---|
| `POSTGRES_PASSWORD` | PostgreSQL, auth-service, donor-service, request-service | obligatoire |
| `JWT_CLE_PRIVEE` | auth-service uniquement (signe les jetons RS256) | obligatoire, **secrète** : ne jamais la donner aux autres services |
| `JWT_CLE_PUBLIQUE` | api-gateway, request-service (vérifient les jetons) | obligatoire, doit correspondre à `JWT_CLE_PRIVEE` (sinon 401) ; pas secrète |
| `TOTP_CLE_CHIFFREMENT` | auth-service (chiffre les secrets de la double authentification) | obligatoire, ne plus la changer ensuite (voir plus bas) |
| `GRAFANA_ADMIN_PASSWORD` et les autres `*_PASSWORD` de `docker-compose.full.yml` | Grafana, bases et services de la stack complète | obligatoires pour le profil concerné |
| `GMAIL_*`, `ADMIN_*`, `OTP_CODE_FIXE` | envoi d'e-mails, premier admin, tests locaux | facultatives, `OTP_CODE_FIXE` uniquement en local |

Si une variable obligatoire manque, Docker refuse de démarrer et affiche
`<VARIABLE> manquante dans infra/.env` : il suffit de l'ajouter.

**Inventaire complet des secrets**

| Secret | Utilisé par | Stocké dans | Changer (rotation) |
|---|---|---|---|
| `POSTGRES_PASSWORD` | PostgreSQL, auth-service, donor-service, request-service | `infra/.env` | nouvelle valeur + `\password` dans la base (voir plus bas) |
| `JWT_CLE_PRIVEE` + `JWT_CLE_PUBLIQUE` | auth-service (privée) ; api-gateway, request-service (publique) | `infra/.env` | `java auth-service/src/main/java/com/bloodlink/auth/outils/GenererClesJwt.java infra/.env --remplacer`, puis redémarrer les 3 services (tout le monde est déconnecté) |
| `TOTP_CLE_CHIFFREMENT` | auth-service (secrets de la double authentification) | `infra/.env` | à éviter : chaque compte doit refaire sa 2FA |
| `DONNEES_CLE_CHIFFREMENT` | donor-service (données des donneurs, SCRUM-102) | `infra/.env` | **ne jamais changer** une fois des données chiffrées (elles deviendraient illisibles) |
| `NOTIFICATION_DB_PASSWORD`, `LOYALTY_DB_PASSWORD`, `CENTER_DB_PASSWORD` | bases de la stack complète | `infra/.env` | nouvelle valeur + `\password` dans la base concernée |
| `NOTIFICATION_MAIL_PASSWORD` | notification-service (relais e-mail) | `infra/.env` | nouvelle valeur, redémarrer le service |
| `GMAIL_ADRESSE`, `GMAIL_MOT_DE_PASSE_APP` | auth-service (envoi des codes par Gmail, facultatif) | `infra/.env` | supprimer l'ancien mot de passe d'application sur myaccount.google.com/apppasswords, en créer un nouveau |
| `GRAFANA_ADMIN_PASSWORD` | Grafana (monitoring) | `infra/.env` | nouvelle valeur, recréer le conteneur Grafana |
| `ADMIN_EMAIL`, `ADMIN_MOT_DE_PASSE` | création du premier administrateur (facultatif) | `infra/.env` | changer le mot de passe depuis l'application |
| `CI_DB_PASSWORD` | base de test de la CI (`ci.yml`, `sast.yml`) | secrets GitHub Actions | Settings → Secrets and variables → Actions |
| `SONAR_TOKEN` | analyse SAST (`sast.yml`, SCRUM-105) | secrets GitHub Actions | régénérer le jeton sur SonarQube Cloud, puis mettre à jour le secret GitHub |
| `NVD_API_KEY` | OWASP Dependency-Check (`sca.yml`, SCRUM-108, facultatif) | secrets GitHub Actions | régénérer la clé sur nvd.nist.gov, puis mettre à jour le secret GitHub |
| `GITHUB_TOKEN` | publication des images Docker (`ci.yml`) | créé automatiquement par GitHub à chaque run | rien à faire (valable seulement pendant le run) |

**Générer une valeur aléatoire** (PowerShell) :

```powershell
$b = New-Object byte[] 64; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

**Lancer un service avec `mvnw`** : les valeurs ne sont plus dans le code, il faut les donner au service.
Le script suivant charge `infra/.env` puis lance le service :

```powershell
.\infra\lancer-service.ps1 request-service   # ou api-gateway, auth-service...
```

> ⚠️ **`POSTGRES_PASSWORD` doit être le mot de passe de votre base existante.**
> PostgreSQL ne lit cette variable qu'à la **création** du volume : la changer dans `.env` ne change pas le mot de passe de la base.
> Pour une base créée avant SCRUM-103, c'est l'ancien mot de passe par défaut.

**Changer un secret (rotation)** :

1. Générer une nouvelle valeur (commande ci-dessus) et la mettre dans `infra/.env`.
2. Pour `POSTGRES_PASSWORD`, changer aussi le mot de passe dans la base :
   `docker exec -it bloodlink-postgres psql -U bloodlink -c "\password bloodlink"`
3. Redémarrer les services concernés.

Conséquences : changer les clés JWT (`--remplacer`) déconnecte tout le monde (il faut se reconnecter).
Changer `TOTP_CLE_CHIFFREMENT` rend illisibles les secrets 2FA déjà enregistrés : chaque compte doit refaire la configuration de la double authentification.

### Clés des jetons (RS256)

Les jetons de connexion sont signés en **RS256** (clé asymétrique) :

- l'**auth-service** est le seul à avoir la clé **privée** (`JWT_CLE_PRIVEE`) : lui seul peut fabriquer un jeton ;
- la **gateway** et le **request-service** n'ont que la clé **publique** (`JWT_CLE_PUBLIQUE`) : ils vérifient les jetons mais ne peuvent pas en fabriquer (voler la clé publique ne permet pas de créer un faux jeton ADMIN) ;
- chaque jeton porte un `kid` (empreinte RFC 7638 de la clé) et un émetteur (`iss` = `bloodlink-auth`) ; tout autre algorithme (HS256, `none`, RS512...) est refusé, comme un jeton sans expiration ;
- la clé publique est publiée au format JWKS (RFC 7517) : `GET /api/auth/.well-known/jwks.json`, sans connexion (aucun secret).

Générer les clés (JDK 21) : elles sont écrites dans `infra/.env` **sans être affichées**.

```powershell
java auth-service/src/main/java/com/bloodlink/auth/outils/GenererClesJwt.java infra/.env
```

Le script ne remplace jamais des clés existantes (sauf avec `--remplacer`), ne touche jamais à une `TOTP_CLE_CHIFFREMENT` déjà présente (il la crée seulement si elle manque). L'ancienne ligne `JWT_SECRET` n'est plus utilisée : on peut la retirer de `infra/.env`.
En mode hybride, un service lancé hors Docker (gateway, request-service) lit `JWT_CLE_PUBLIQUE` dans son environnement, comme avant `JWT_SECRET`.

**CI (GitHub Actions)** : le mot de passe de la base de test est le secret GitHub `CI_DB_PASSWORD`
(Settings → Secrets and variables → Actions). Il n'apparaît jamais dans `ci.yml`.

**Historique Git** : tout l'historique a été analysé avec Gitleaks (147 commits) : aucun secret trouvé.
La seule alerte (texte de `infra/README-docker.md`) est une fausse alerte, déclarée dans `.gitleaksignore`.
Les anciennes valeurs par défaut (mot de passe de la base et ancienne clé JWT) restent visibles dans l'historique :
elles ne doivent **jamais** être utilisées en production. La clé JWT a été remplacée.
`MOCK_SECRET` dans `frontend/src/api/twoFactorApi.ts` est une fausse valeur, utilisée seulement par les maquettes.
Le contrôle **« Détection de secrets »** (Gitleaks) bloque toute PR qui ajouterait un nouveau secret.
**Coffre-fort de secrets (HashiCorp Vault, Azure Key Vault) : non retenu.** Ces outils sont payants ou demandent un serveur à installer et à maintenir, ce qui n'est pas indispensable pour notre périmètre. Les secrets restent dans `infra/.env` (ignoré par Git) et dans les secrets GitHub Actions. Le passage à un coffre-fort pourra être étudié lors du déploiement sur Azure (Azure Key Vault).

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

### 🔐 Chiffrement des données des donneurs

Les données personnelles et médicales des donneurs sont **chiffrées au repos** en **AES-256-GCM**, avec un vecteur d'initialisation (IV) aléatoire différent pour chaque valeur (SCRUM-102). Lues directement dans la base (par exemple avec `psql`), elles sont illisibles (`v1:…`). L'application, elle, les affiche normalement.

| Donnée | Chiffrée ? | Pourquoi |
|---|---|---|
| nom, téléphone, date de naissance | ✅ oui | données personnelles |
| poids, date du dernier don | ✅ oui | données médicales |
| nom d'origine et **contenu** des documents | ✅ oui | fichiers médicaux (analyses, certificats) |
| groupe sanguin, latitude, longitude | ❌ non | utilisés par les recherches du **matching** (un champ chiffré ne peut pas être cherché) |
| e-mail | ❌ non | sert à vérifier les doublons (`existsByEmail`), et il est déjà nécessaire en clair dans l'auth-service pour la connexion. Amélioration possible : un index aveugle (HMAC) |
| statut d'éligibilité | ❌ non | simple état (`ELIGIBLE` / `NON_ELIGIBLE`), utilisé pour filtrer les donneurs |

**La clé** vient uniquement de la variable `DONNEES_CLE_CHIFFREMENT` dans `infra/.env` (32 octets en Base64, jamais dans le code ni dans Git). **Sans elle, le donor-service refuse de démarrer.** Pour la générer (PowerShell) :

```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

Copier le résultat après `DONNEES_CLE_CHIFFREMENT=` dans `infra/.env`.

⚠️ **Ne jamais perdre ni changer cette clé** une fois que des données sont chiffrées : elles deviendraient illisibles. Chaque environnement (dev, démo, prod) a sa propre clé.

**Données déjà présentes :** au démarrage, le donor-service les migre automatiquement, avant d'accepter des requêtes. Les colonnes sont converties en texte, puis les anciennes valeurs et les anciens documents encore en clair sont chiffrés. La migration est sans danger si on la relance (ce qui est déjà chiffré est ignoré). Elle peut être désactivée avec `bloodlink.chiffrement.migration=false`. Autre solution en développement : repartir d'une base vide, par exemple en supprimant la base `donor_db` et le dossier `donor-service/uploads/documents`.

### 🧾 Audit trail : qui a consulté quelles données donneur

Chaque lecture de données d'un donneur par le donor-service est tracée dans la table `journal_audit_donneur` [SCRUM-109] : **qui** (id et rôle de l'utilisateur, ou `SERVICE` pour un appel de service à service), **quoi** (`PROFIL_CONSULTE`, `ELIGIBILITE_CONSULTEE`, `HISTORIQUE_CONSULTE`, `DOCUMENTS_LISTES`, `DOCUMENT_TELECHARGE`, `DONNEURS_PROCHES_CONSULTES`, `DONNEURS_RECHERCHES`), **quel donneur** (id du profil) et **quand**. Le journal ne contient jamais de donnée du donneur (nom, e-mail, téléphone, groupe sanguin, position), seulement des identifiants.

Chaque entrée porte aussi le **type de donnée** et le **résultat** (`AUTORISE` ou `REFUSE`) : les modifications (`PROFIL_MODIFIE`, `DOCUMENT_DEPOSE`) et les accès refusés par le donor-service (`ACCES_REFUSE`, 401 et 403) sont tracés. L'adresse IP reste vide tant que `bloodlink.audit.entete-ip` ne désigne pas un en-tête fiable posé par la gateway (`X-Forwarded-For` peut être falsifié).

Le donneur voit qui a consulté ou modifié ses données avec `GET /api/donors/me/audit` (sans les adresses IP).

**Conservation des adresses IP** [SCRUM-109, loi 09-08] : l'adresse IP est une donnée personnelle. Le donor-service l'efface (la ligne d'audit reste) après `bloodlink.audit.conservation-ip-jours` jours, **365 par défaut**, chaque nuit à 3 h 30 (heure du Maroc, `bloodlink.audit.purge-cron`) et au démarrage.

**Ancienne table :** avant le 16/12/2026, le journal s'appelait `audit_acces_donneur`. Elle n'existe que dans les bases de développement locales créées avant cette date (aucune base n'est déployée) et ne contient que des données fictives, qui ne sont pas reprises dans `journal_audit_donneur`. Pour la retirer : `DROP TABLE IF EXISTS audit_acces_donneur;`.

L'administrateur le consulte (lecture seule, la plus récente d'abord, 20 lignes par page, 100 au maximum) :

```
GET /api/admin/audit/donneurs?donneurId=17&acteurId=5&depuis=2026-12-01T00:00:00&jusqua=2026-12-31T23:59:59&page=0&taille=20
```

Tous les filtres sont facultatifs. Route refusée (403) à tout rôle autre qu'ADMIN, par la gateway et par le donor-service.

Pour tracer un nouvel accès, poser `@AuditAcces(action = "...", cible = ...)` sur la méthode de service concernée : l'aspect `AuditAccesAspect` écrit la ligne après un retour normal. Si l'écriture de l'audit échoue, l'accès échoue aussi (pas d'accès sans trace).

### 🛡️ Analyse des dépendances (SCA)

Le workflow `.github/workflows/sca.yml` [SCRUM-108] cherche les failles connues dans les dépendances et les images Docker, pour les dépendances à chaque Pull Request vers `main`, à chaque push sur `main` et chaque lundi :

- **Trivy (dépendances)** : lit les `pom.xml` et `package-lock.json` ;
- **Sécurité des images** : construit puis scanne l'image Docker de chaque service, sur `main`, chaque lundi, et sur les PR qui modifient un Dockerfile ou des dépendances (check non obligatoire) ;
- **OWASP Dependency-Check** : second avis sur les dépendances Maven, chaque lundi ou à la demande, pas sur les PR (nécessite le secret GitHub `NVD_API_KEY`, gratuit sur nvd.nist.gov ; sans lui, ce job est ignoré).

Le check **Analyse des dépendances** devient **rouge** si une faille **CRITICAL** est trouvée, avec ou sans correctif (seuil modifiable par la variable de dépôt `SCA_SEUIL_BLOQUANT`). Les images Docker bloquent seulement sur une CRITICAL qui a un correctif. Les failles HIGH sont listées dans les rapports (artefacts du workflow).

**Dependabot** (`.github/dependabot.yml`) propose chaque lundi des mises à jour Maven, npm et GitHub Actions, par Pull Request relue comme les autres.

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
