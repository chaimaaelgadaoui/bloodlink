# Registre des risques BloodLink [SCRUM-252]

> Registre consolidé à partir de l'atelier STRIDE (`docs/atelier-stride.md`) et du modèle de menaces (`docs/threat-model.md`). Mis à jour le 16 décembre 2026, puis le 30 décembre 2026 (déploiement continu et test de retour arrière, SCRUM-262).

## 1. Méthode

- Chaque membre a analysé ses éléments du DFD avec STRIDE (S, T, R, I, D, E).
- **Probabilité (P)** et **Impact (I)** sont notés de 1 à 3 ; **niveau = P × I**.
- 🟢 Faible : 1 à 2 · 🟠 Moyen : 3 à 4 · 🔴 Élevé : 6 à 9.
- **Traitement** : *Réduire* (une mesure reste à faire) ou *Accepter* (la mesure en place suffit au niveau actuel).

## 2. Synthèse

**44 menaces** : 10 élevées, 31 moyennes, 3 faibles.

| Catégorie STRIDE | S | T | R | I | D | E |
| --- | --- | --- | --- | --- | --- | --- |
| Nombre | 8 | 9 | 3 | 13 | 6 | 5 |

| Responsable | Menaces | Élevées |
| --- | --- | --- |
| Chaimaa (CE) | 12 | 2 |
| Kaoutar (KK) | 13 | 2 |
| Sara (SE) | 9 | 3 |
| Soukaina (B) | 10 | 3 |

## 3. Risques élevés (niveau 6) à traiter en priorité

| N° | Menace | Plan | Ticket |
| --- | --- | --- | --- |
| CE-7 | Le donor-service est en panne : aucun donneur trouvé pour une demande urgente, sans alerte | Réduire : alerte de supervision sur l'ouverture du circuit (règles en place : « CE-7 donor-service arrêté » et « CE-7 Circuit ouvert », métriques Java après la v1.0.4) | SCRUM-270 |
| CE-8 | Un service compromis utilise le même compte de base et lit aussi `auth_db` | Réduire : un compte par base, droits minimaux | — |
| KK-1 | Appel direct à un service avec un faux en-tête `X-User-Role: CENTRE` | Réduire : NetworkPolicy (même risque que SE-2) | SCRUM-261 |
| KK-8 | Enregistrer un faux donor-service dans Eureka pour détourner le trafic | Réduire : NetworkPolicy, puis authentification Eureka | SCRUM-261 |
| SE-2 | Appel direct à un service avec un faux `X-User-Role: ADMIN` ou `CENTRE` | Réduire : NetworkPolicy (même risque que KK-1) | SCRUM-261 |
| SE-6 | Un flot de requêtes rend toute l'application indisponible (VM unique) | Réduire : limites dans Traefik | SCRUM-261 |
| SE-7 | Règle SSH oubliée ou clé volée : accès administrateur à la VM | Réduire : appliquer et vérifier le Terraform | — |
| B-1 | Une faille XSS permet de voler le jeton stocké dans le navigateur | Réduire : CSP stricte | — |
| B-3 | Sur un Wi-Fi public, mot de passe, JWT et données de santé interceptés | Réduire : HTTPS + HSTS | SCRUM-261 |
| B-9 | Un secret commité devient public, historique compris | Réduire : garder Gitleaks bloquant | — |

**Regroupements :** KK-1 et SE-2 décrivent le même risque (faux en-tête de rôle par appel direct), comme CE-1 et SE-3 (faux message `don-valide`). La **NetworkPolicy (SCRUM-261)** traite à elle seule 9 menaces : CE-1, CE-5, CE-11, KK-1, KK-8, KK-9, SE-2, SE-3, et une partie de SE-6.

## 4. Registre complet

| N° | Élément ou flux | STRIDE | Scénario de menace | Mesure existante | P | I | Niveau | Traitement | Ticket |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| CE-1 | Kafka (F7, F8) | T | Un pod compromis publie un faux message `don-valide` : stock et points modifiés à tort | Aucune authentification Kafka ; unicité sur `don_id` | 2 | 2 | 4 🟠 Moyen | Réduire : NetworkPolicy limitant l'accès à Kafka | SCRUM-261 |
| CE-2 | request-service | I | Un centre lit les réponses des donneurs à la demande d'un autre centre | Contrôle du propriétaire : 403 si ce n'est pas sa demande | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| CE-3 | request-service | D | Un compte centre malveillant crée des centaines de fausses demandes urgentes : avalanche d'alertes aux donneurs | Limitation de débit 100/min par utilisateur (PR #95, fusionnée le 16/12) | 2 | 2 | 4 🟠 Moyen | Réduire : limite spécifique aux demandes urgentes à étudier | — |
| CE-4 | request-service | R | Un centre nie avoir validé un don | Le don garde « validé par » et la date de validation | 1 | 2 | 2 🟢 Faible | Accepter | — |
| CE-5 | Kafka (F7, F8) | I | Un pod compromis lit le topic `donneurs-trouves` (identifiants et position des donneurs) | Aucune authentification Kafka | 2 | 2 | 4 🟠 Moyen | Réduire : NetworkPolicy | SCRUM-261 |
| CE-6 | Kafka (F8) | D | Un message mal formé fait planter un consommateur en boucle | Consommateurs idempotents ; gestion des messages invalides à vérifier | 2 | 2 | 4 🟠 Moyen | Réduire : vérifier la gestion des erreurs | — |
| CE-7 | matching → donor (F9) | D | Le donor-service est en panne : aucun donneur trouvé pour une demande urgente, sans alerte | Circuit breaker avec repli (liste vide) ; aucune alerte | 2 | 3 | 6 🔴 Élevé | Réduire : alerte de supervision sur l'ouverture du circuit | — |
| CE-8 | PostgreSQL partagé | I | Un service compromis utilise le même compte de base et lit aussi `auth_db` | Un seul utilisateur pour les bases (à vérifier) | 2 | 3 | 6 🔴 Élevé | Réduire : un compte par base, droits minimaux | — |
| CE-9 | Déploiement GitOps (Flux, F15, F16) | T | Une image modifiée ou non signée est déployée | Signature Cosign des images (PR #141, #149) ; `cosign verify` **bloquant** avec la clé de `main` dans le workflow Promotion et dans le check obligatoire `GitOps verify` (signature, SBOM, provenance construite depuis le tag) ; images par digest ; contenu exact des dossiers GitOps contrôlé (PR #212, #214) | 1 | 3 | 3 🟠 Moyen | Accepter (mesure prouvée) : Flux actif sur staging, chaque promotion vérifiée par cosign (runs Promotion n°2, 4, 5) ; PR de test #230 (30/12) : l'image auth-service de la v1.0.1, **signée**, à la place de celle de la v1.0.3 → `GitOps verify` rouge en 7 s (« ne contient pas exactement les 11 digests de la release v1.0.3 »), fusion bloquée. Une signature valide ne suffit pas : il faut le digest exact de la release | SCRUM-262 |
| CE-10 | API Kubernetes (F18) | E | L'outil de déploiement a trop de droits : sa compromission = contrôle du cluster | Plus aucun jeton hors de la VM : Flux lit le dépôt, rien n'entre. Compte `flux-deployer` limité à un namespace (rôle `edit`, sans RBAC) ; Flux verrouillé (`--default-service-account`, `--no-cross-namespace-refs`) ; ses droits ne sont appliqués que par un administrateur (PR #214) | 1 | 3 | 3 🟠 Moyen | Accepter (mesure prouvée) : `kubectl auth can-i --as=system:serviceaccount:staging:flux-deployer` sur la VM (31/12) : `create clusterrolebinding` → **no**, `create deployment -n staging` → yes, `create deployment -n demo` → **no**. Flux ne peut ni se donner des droits d'administrateur ni toucher un autre namespace | SCRUM-262 |
| CE-11 | request-service (anciennes routes `/requests`, `/dons`) | S | Un appel direct au service (réseau interne) envoie le `centreId`, le `donneurId` ou le `validePar` d'un autre compte : fausse demande, fausse réponse ou faux don validé | Les routes du frontend (`/api/...`) vérifient la signature du JWT et le propriétaire ; les anciennes routes, sans chemin dans la gateway, font confiance au corps de la requête (signalé par Sara le 16/12) | 1 | 3 | 3 🟠 Moyen | Réduire : supprimer les anciennes routes ; NetworkPolicy | SCRUM-261 |
| CE-12 | API publique (Traefik → WAF → gateway, F1) | T | Injection SQL ou de script (XSS) envoyée dans une requête à l'API | Requêtes paramétrées (JPA) ; WAF ModSecurity + OWASP CRS en blocage devant `/api` (N-24) ; journaux du WAF dans Loki | 1 | 3 | 3 🟠 Moyen | Accepter (mesure prouvée) : injection SQL et XSS → 403 sur staging (31/12) ; alerte « CE-12 / B-1 » dans Grafana (SCRUM-270) | SCRUM-285, SCRUM-270 |
| KK-1 | Gateway → services (F5) | S | Appel direct à un service avec un faux en-tête `X-User-Role: CENTRE` | La gateway efface les faux en-têtes ; en local, ports des services encore publiés en mode hybride (`docker-compose.yml`), et PostgreSQL 5432 et Kafka 9092 publiés sur toutes les interfaces même en mode complet (à retirer) ; NetworkPolicy prévue | 2 | 3 | 6 🔴 Élevé | Réduire : NetworkPolicy (même risque que SE-2) | SCRUM-261 |
| KK-2 | API Gateway | S | Faux jeton JWT pour se faire passer pour un administrateur | Signature **RS256** : clé privée (`JWT_CLE_PRIVEE`) uniquement dans l'auth-service ; la gateway et le request-service n'ont que la clé publique (`JWT_CLE_PUBLIQUE`) et refusent tout autre algorithme (HS256, `none`, RS512), un mauvais `kid` ou émetteur et un jeton sans expiration ; clés hors du code, générées sans être affichées ; clé publique publiée en JWKS | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| KK-3 | API Gateway | D | Inonder la gateway de requêtes | Limitation 100/min par utilisateur, 429 + Retry-After (PR #95) | 2 | 2 | 4 🟠 Moyen | Accepter (mesure en place) | — |
| KK-4 | auth-service | S | Force brute sur le mot de passe ou le code 2FA | 2FA TOTP obligatoire ; 5/min par IP sur login, OTP et 2FA (PR #95) | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| KK-5 | auth-service | E | Un donneur appelle `/api/admin/**` | 403 à la gateway si le rôle n'est pas ADMIN ; contrôle aussi dans l'auth-service ; testé | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| KK-6 | auth-service | I | Vol de la base auth pour récupérer les secrets 2FA | Secrets TOTP chiffrés ; mots de passe hachés | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| KK-7 | donor-service | I | Lecture directe de la base pour voir les données médicales | Chiffrement AES-256-GCM des champs sensibles et des documents | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| KK-8 | eureka-server | S | Enregistrer un faux donor-service dans Eureka pour détourner le trafic | Aucune authentification sur Eureka ; réseau interne seulement | 2 | 3 | 6 🔴 Élevé | Réduire : NetworkPolicy, puis authentification Eureka | SCRUM-261 |
| KK-9 | config-server | I | Lire la configuration des services pour découvrir l'architecture | Plus aucun secret dans la config ; pas d'authentification | 2 | 2 | 4 🟠 Moyen | Réduire : NetworkPolicy | SCRUM-261 |
| KK-10 | Redis | T | Effacer les compteurs Redis pour contourner la limitation de débit | Aucun port publié ; utilisateur default désactivé ; ACL `gateway` ; aucune donnée sur disque | 1 | 2 | 2 🟢 Faible | Accepter (mesure en place) | — |
| KK-11 | Dossier GitOps `deploy/gitops/` (F14 → F15) | T | Une personne qui peut fusionner sur `main` déploie : version non validée, valeurs ou droits ajoutés à la main dans les fichiers lus par Flux | Protection de `main` (B-8) ; CODEOWNERS sur `deploy/gitops/` ; check obligatoire `GitOps verify` (digests de la release, cosign, contenu **exact** généré par `ecrire-gitops.sh`, demo seulement après staging) ; clé et scripts du check lus sur `main` | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) ; plus tard : vérifier la signature des commits de `main` dans Flux | SCRUM-262 |
| KK-12 | Contrôleurs Flux (`flux-system`) | E | Une faille de Flux ou de ses images donne les droits de ses contrôleurs sur tout le cluster | Version épinglée, CLI et manifestes vérifiés par SHA-256 ; profil `restricted` ; 3 contrôleurs seulement ; les objets de l'application passent par `flux-deployer` (un namespace) ; aucun port exposé | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) ; mettre à jour Flux à chaque version corrective (`installer-flux.sh`) | SCRUM-262 |
| KK-13 | Promotion GitOps (F15) | D | Pendant une promotion, Flux applique les nouveaux digests avant d'avoir relu le chart au nouveau tag : version intermédiaire « images N + chart N−1 » (observée le 30/12 : révision v14). Si une version change à la fois le code et le chart, courte panne | Test après déploiement automatique ; retour automatique de Flux si la mise à jour échoue ; mise à jour sans pod en plus (#220) | 2 | 2 | 4 🟠 Moyen | Réduire : séparer la source du chart et la release dans 2 Kustomizations Flux (`dependsOn`), le chart d'abord | SCRUM-262 |
| SE-1 | Sauvegardes (F13) | I | Une sauvegarde volée dans le stockage Blob expose les données des donneurs | Chiffrement avant envoi et accès privé prévus | 1 | 3 | 3 🟠 Moyen | Réduire : chiffrement des sauvegardes | — |
| SE-2 | center, loyalty, notification | S | Appel direct à un service avec un faux `X-User-Role: ADMIN` ou `CENTRE` | La gateway supprime puis repose les en-têtes ; ports encore publiés en local en mode hybride (à retirer) ; NetworkPolicy prévue | 2 | 3 | 6 🔴 Élevé | Réduire : NetworkPolicy (même risque que KK-1) | SCRUM-261 |
| SE-3 | Kafka, topic `don-valide` | T | Un faux message `don-valide` gonfle le stock et crédite des points | Unicité sur `don_id` ; contrôle du groupe et de la quantité ; aucune authentification Kafka | 2 | 2 | 4 🟠 Moyen | Réduire : NetworkPolicy (même risque que CE-1) | SCRUM-261 |
| SE-4 | Validation des codes de récompense | R | Un administrateur nie avoir validé un code de récompense | Rôle ADMIN ; code à usage unique ; date enregistrée ; identité de l'admin non enregistrée | 2 | 2 | 4 🟠 Moyen | Réduire : enregistrer l'identité de l'administrateur | — |
| SE-5 | E-mails vers Gmail (F11) | I | Fuite du mot de passe d'application ou SMTP sans chiffrement : adresses et groupes sanguins exposés | Identifiants en variables d'environnement ; STARTTLS activé mais pas exigé ; adresses masquées | 2 | 2 | 4 🟠 Moyen | Réduire : STARTTLS obligatoire (EX-23) | — |
| SE-6 | Traefik et gateway (80/443) | D | Un flot de requêtes rend toute l'application indisponible (VM unique) | NSG 80/443 ; limitation de débit avec Redis (passe si Redis tombe) ; protection Traefik à vérifier | 2 | 3 | 6 🔴 Élevé | Réduire : limites dans Traefik | SCRUM-261 |
| SE-7 | NSG Azure et SSH | E | Règle SSH oubliée ou clé volée : accès administrateur à la VM | NSG 80/443 ; SSH limité à une IP et fermé par défaut ; clé obligatoire, root interdit (Terraform) | 2 | 3 | 6 🔴 Élevé | Réduire : appliquer et vérifier le Terraform | — |
| SE-8 | `/actuator/prometheus` | I | Les métriques révèlent les services et l'activité | Exposition limitée ; seule `/actuator/health` est publique à la gateway | 2 | 1 | 2 🟢 Faible | Accepter | — |
| SE-9 | PostgreSQL center, loyalty, notification | E | Le compte applicatif peut modifier le schéma (`ddl-auto: update`) | Une base par service ; requêtes paramétrées ; droits du compte à vérifier | 1 | 3 | 3 🟠 Moyen | Réduire : `ddl-auto: validate` en production | — |
| B-1 | Frontend | I | Une faille XSS permet de voler le jeton stocké dans le navigateur | Aucune protection XSS formalisée ; CSP prévue | 2 | 3 | 6 🔴 Élevé | Réduire : CSP stricte | — |
| B-2 | Donneur et Centre | S | Mot de passe volé par hameçonnage ou réutilisation | 2FA TOTP obligatoire ; limitation des tentatives (PR #95, fusionnée le 16/12) | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| B-3 | Navigateur → application (F1, F2) | I | Sur un Wi-Fi public, mot de passe, JWT et données de santé interceptés | HTTPS (Traefik et Let's Encrypt) prévu ; pas d'en-tête HSTS | 2 | 3 | 6 🔴 Élevé | Réduire : HTTPS + HSTS | SCRUM-261 |
| B-4 | Administrateur → application (F3) | S | Jeton d'administrateur volé rejoué après la déconnexion | Durée de vie limitée (à vérifier) ; aucune révocation côté serveur | 1 | 3 | 3 🟠 Moyen | Réduire : durée courte, révocation à étudier | — |
| B-5 | Centre | R | Un centre nie avoir consulté un profil ou modifié une demande | Audit des accès aux profils (donor-service) ; actions sur les demandes à vérifier | 2 | 2 | 4 🟠 Moyen | Réduire : compléter l'audit | — |
| B-6 | Frontend (sessionStorage) | I | Données de santé de l'inscription en clair dans sessionStorage | Effacées à la fermeture ou à la première connexion ; CSP `script-src 'self'` | 1 | 3 | 3 🟠 Moyen | Accepter | — |
| B-7 | Frontend (build) | T | Un paquet npm compromis injecte du code dans le JavaScript livré | `npm ci` + verrouillage + `--ignore-scripts` ; Dependabot ; Trivy ; `connect-src` limité | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | — |
| B-8 | Dépôt GitHub (F14) | T | Code malveillant dans `main` par push direct ou PR sans relecture | Protection de `main` **activée et testée le 16/12** : PR, 1 approbation, CODEOWNERS, checks obligatoires, sans contournement | 1 | 3 | 3 🟠 Moyen | Accepter (mesure en place) | SCRUM-282 |
| B-9 | Dépôt GitHub public (F14) | I | Un secret commité devient public, historique compris | Gitleaks sur chaque PR et push ; historique entier analysé (232 commits) : aucun secret | 2 | 3 | 6 🔴 Élevé | Réduire : garder Gitleaks bloquant | — |
| B-10 | GitHub Actions et GHCR | T | Image modifiée ou action tierce compromise publiée puis déployée | Publication depuis `main` ; signature Cosign + SBOM (PR #141, fusionnée le 16/12) ; actions à épingler | 1 | 3 | 3 🟠 Moyen | Réduire : épingler les actions par SHA | — |

## 5. Mises à jour depuis l'atelier

| N° | Changement | Effet |
| --- | --- | --- |
| B-8 | Protection de `main` activée et testée (« Merging is blocked, waiting on code owner review ») | P passe de 2 à 1 : niveau 6 → 3 |
| B-2, CE-3, KK-3, KK-4 | Limitation de débit fusionnée (PR #95) | Mesure en place, plus « prévue » |
| B-10, CE-9 | Signature Cosign et SBOM fusionnées (PR #141, #149) | Mesure en place ; reste la vérification bloquante au déploiement |
| CE-11 | Nouvelle menace signalée par Sara en relisant la #136 : anciennes routes du request-service sans contrôle d'identité | Ajoutée (niveau 3) |
| CE-12 | Nouvelle menace formalisée avec le WAF (N-24) : injections dans les requêtes à l'API ; bloquées et alertées (SCRUM-270) | Ajoutée (niveau 3, mesure prouvée) |
| KK-1, SE-2 | Correction de Kaoutar : des ports de services restent publiés en local (vérifié dans les fichiers Compose : services en mode hybride, PostgreSQL 5432 et Kafka 9092 même en mode complet) | Mesure corrigée ; niveau inchangé |
| B-9 | Historique complet analysé par Gitleaks avant le passage en public (232 commits) | Mesure confirmée |
| CE-9, CE-10 | Déploiement continu par Flux (GitOps) au lieu d'un runner ou de `az vm run-command` : aucune commande envoyée à la VM, aucun identifiant Azure dans GitHub (PR #212, #214) | Mesures en place dans le code ; à confirmer sur la VM après l'installation de Flux |
| KK-11, KK-12 | Nouvelles menaces du déploiement GitOps (Kaoutar, SCRUM-262) | Ajoutées (niveau 3) |
| CE-9, CE-10 | Flux installé sur staging ; 4 promotions par PR approuvée, signatures vérifiées à chaque fois ; retour arrière testé v1.0.3 → v1.0.2 → v1.0.3 (PR #222, #227, #228, tests après déploiement verts) | Mesures confirmées sur la VM |
| KK-13 | Nouvelle menace observée pendant le test de retour arrière du 30/12 (version intermédiaire v14) | Ajoutée (niveau 4) |
| — | Incident du 30/12 : 1ʳᵉ promotion par Flux, processeur réservé à 98 %, pods `Pending`, connexion impossible sur staging ; détecté par le test après déploiement | Corrigé en v1.0.3 : mise à jour sans pod en plus (#220), réservations réduites (#221), demo à 0 par défaut |
| CE-9, CE-10 | Preuves : PR de test #230 (image signée mais hors release refusée par `GitOps verify`) ; `kubectl auth can-i` sur la VM (no / yes / no) | Réduire → Accepter (niveau 3 inchangé) |

## 6. Suivi

- Le registre est revu à chaque sprint et après le déploiement sur Azure.
- Une mesure marquée « à vérifier » doit être confirmée par un test ou une preuve avant de passer le risque en *Accepter*.
- Les tickets marqués « — » avec un traitement *Réduire* sont à créer dans le backlog.

## 7. Points ouverts de conformité

| Point | Origine | Action |
| --- | --- | --- |
| Le journal d'audit (#145) enregistre l'adresse IP, qui est une donnée personnelle (loi 09-08) | Relecture de Kaoutar, 16/12 | **Fait** : adresse IP effacée après 365 jours (configurable), ligne d'audit conservée (README, section audit) |
| Le renommage de la table d'audit (`audit_acces_donneur` → `journal_audit_donneur`) laisse les anciennes lignes dans l'ancienne table | Relectures de Chaimaa et de Kaoutar, 16/12 | **Fait** : l'ancienne table ne contient que des données fictives de développement, non reprises ; suppression documentée (README, section audit) |
| Le code de connexion fixe (`OTP_CODE_FIXE`, prévu pour les tests) permettrait de se connecter à la place de n'importe qui s'il était défini en production | Relecture de la #139, 25/12 | **Fait** : l'auth-service refuse de démarrer si `OTP_CODE_FIXE` est défini sans `OTP_CODE_FIXE_AUTORISE=true`, et signale l'usage à chaque démarrage |
