# Atelier STRIDE de BloodLink [SCRUM-252]

> Support de l'atelier d'équipe (1 heure). Il s'appuie sur le schéma des flux de données
> de `docs/threat-model.md` : les numéros F1 à F19 renvoient aux flux de ce schéma.
> Les grilles remplies pendant l'atelier serviront à construire le registre des risques.

## 1. La méthode STRIDE

STRIDE est une méthode de Microsoft pour trouver les menaces de façon systématique :
pour chaque élément du schéma, on se pose 6 questions, une par lettre.

| Lettre | Menace | Propriété de sécurité attaquée | Question à se poser | Exemple pour BloodLink |
| --- | --- | --- | --- | --- |
| **S** | Spoofing (usurpation d'identité) | Authentification | Quelqu'un peut-il se faire passer pour un autre utilisateur ou un autre service ? | Un attaquant forge un JWT et se connecte comme un centre |
| **T** | Tampering (falsification) | Intégrité | Quelqu'un peut-il modifier des données, en transit ou stockées ? | Un message `don-valide` modifié dans Kafka crédite des points à tort |
| **R** | Repudiation (répudiation) | Traçabilité | Quelqu'un peut-il nier avoir fait une action, faute de trace ? | Un centre consulte des profils de donneurs sans laisser de trace |
| **I** | Information disclosure (fuite d'information) | Confidentialité | Des données peuvent-elles être lues par quelqu'un qui n'y a pas droit ? | Le groupe sanguin et les documents médicaux d'un donneur lus par un autre donneur |
| **D** | Denial of service (déni de service) | Disponibilité | Quelqu'un peut-il rendre le service indisponible ? | Une rafale de requêtes de connexion sature l'auth-service |
| **E** | Elevation of privilege (élévation de privilèges) | Autorisation | Quelqu'un peut-il obtenir plus de droits que prévu ? | Un donneur modifie son rôle pour accéder aux pages des centres |

## 2. Quelles lettres pour quel élément

On n'applique pas les 6 lettres partout : chaque type d'élément est exposé à certaines
menaces seulement (méthode « STRIDE par élément »).

| Type d'élément | S | T | R | I | D | E |
| --- | :---: | :---: | :---: | :---: | :---: | :---: |
| Entité externe (donneur, centre, Gmail, GitHub) | ✓ | | ✓ | | | |
| Processus (services, gateway, runner) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Stockage (PostgreSQL, Kafka, Redis, Blob) | | ✓ | ✓ | ✓ | ✓ | |
| Flux de données (F1 à F19) | | ✓ | | ✓ | ✓ | |

## 3. Notation des risques

Pour chaque menace trouvée, on note deux valeurs de 1 à 3.

| Note | Probabilité (P) | Impact (I) |
| --- | --- | --- |
| 1 | Difficile : demande un accès interne ou des compétences rares | Faible : gêne limitée, aucune donnée sensible |
| 2 | Possible : un attaquant motivé peut y arriver | Moyen : données personnelles ou service dégradé |
| 3 | Facile : outils publics, aucun accès nécessaire | Grave : données de santé exposées, service arrêté, prise de contrôle |

**Niveau du risque = P × I** : 1 à 2 faible, 3 à 4 moyen, 6 à 9 élevé.

## 4. Déroulé de l'atelier (60 minutes)

| Temps | Étape | Animatrice |
| --- | --- | --- |
| 0 – 5 min | Objectif de l'atelier, rappel du schéma et des 4 frontières | Chaimaa |
| 5 – 10 min | Explication de STRIDE avec les exemples du tableau 1 | Chaimaa |
| 10 – 35 min | Travail individuel : chacune remplit sa grille (section 5), au moins 5 menaces | Toutes |
| 35 – 50 min | Mise en commun : chacune présente ses 2 menaces les plus graves, l'équipe ajuste les notes | Chaimaa |
| 50 – 57 min | Menaces transverses : les flux qui touchent plusieurs services (F5, F7, F8, F9) | Toutes |
| 57 – 60 min | Suite : qui consolide quoi, date de relecture du registre | Chaimaa |

Règles de l'atelier : on cherche des menaces, pas des coupables ; toute idée est notée,
le tri se fait à la mise en commun ; une menace déjà couverte par une mesure est quand même
notée, avec sa mesure.

## 5. Grilles par membre

Une ligne d'exemple est remplie dans chaque grille pour montrer le niveau de détail attendu.
« Mesure existante » : ce qui protège déjà (ou « aucune »). Les notes P et I se donnent de 1 à 3.

### 5.1 Chaimaa : request-service, matching-service, Kafka, PostgreSQL partagé, chaîne de déploiement

Éléments : request-service, matching-service, Kafka, PostgreSQL partagé, runner de déploiement,
API Kubernetes ; flux F7, F8, F9, F10, F15, F16, F18.

| N° | Élément ou flux | Lettre | Scénario de menace | Mesure existante | P | I |
| --- | --- | --- | --- | --- | --- | --- |
| CE-1 | Kafka (F7, F8) | T | Un pod compromis publie un faux message `don-valide` : stock et points modifiés à tort | NetworkPolicy prévue ; aucune authentification Kafka | 2 | 2 |
| CE-2 | | | | | | |
| CE-3 | | | | | | |
| CE-4 | | | | | | |
| CE-5 | | | | | | |

### 5.2 Kaoutar : gateway, authentification, donneurs, infrastructure Spring

Éléments : API Gateway, auth-service, donor-service, eureka-server, config-server, Redis ;
flux F4, F5, F6, F12, F19.

| N° | Élément ou flux | Lettre | Scénario de menace | Mesure existante | P | I |
| --- | --- | --- | --- | --- | --- | --- |
| KK-1 | Gateway → services (F5) | S | Une requête envoyée directement à un service avec un faux en-tête `X-User-Role: CENTRE` contourne la gateway | Suppression des en-têtes par la gateway (à vérifier) ; NetworkPolicy prévue | 2 | 3 |
| KK-2 | | | | | | |
| KK-3 | | | | | | |
| KK-4 | | | | | | |
| KK-5 | | | | | | |

### 5.3 Sara : centres, fidélité, notifications, sauvegardes, réseau Azure

Éléments : center-service, loyalty-service, notification-service, leurs 3 bases PostgreSQL,
Gmail, stockage Blob, Traefik et NSG ; flux F11, F13.

| N° | Élément ou flux | Lettre | Scénario de menace | Mesure existante | P | I |
| --- | --- | --- | --- | --- | --- | --- |
| SE-1 | Sauvegardes (F13) | I | Une sauvegarde volée dans le stockage Blob expose toutes les données des donneurs | Chiffrement avant envoi et accès privé prévus | 1 | 3 |
| SE-2 | center, loyalty, notification : appel direct sans passer par la gateway | S | Un attaquant qui atteint le réseau interne appelle un service en posant lui-même `X-User-Role: ADMIN` ou `CENTRE` et se fait passer pour un autre compte. | La gateway supprime puis repose ces en-têtes ; ports non publiés dans le Compose complet ; pas de Spring Security dans les services ; NetworkPolicy prévue (SCRUM-261) | 2 | 3 |
| SE-3 | Kafka, topic `don-valide` (center, loyalty) | T | Un faux message `don-valide`, publié sur Kafka sans authentification, gonfle le stock de sang d'un centre et crédite des points à un donneur. | Unicité sur `don_id` ; contrôle du groupe sanguin et de la quantité ; aucune authentification Kafka | 2 | 2 |
| SE-4 | Validation des codes de récompense (loyalty) | R | Un administrateur nie avoir validé un code de récompense, et rien ne permet de prouver qui l'a fait. | Validation réservée au rôle ADMIN ; code à usage unique ; date d'utilisation enregistrée ; identité de l'administrateur non enregistrée | 2 | 2 |
| SE-5 | E-mails vers Gmail (F11, notification) | I | Un mot de passe d'application qui fuit, ou une connexion SMTP sans chiffrement, expose des adresses et des e-mails d'urgence contenant le groupe sanguin. | Identifiants en variables d'environnement ; STARTTLS activé mais pas exigé ; adresses masquées dans les journaux | 2 | 2 |
| SE-6 | Traefik et gateway (ports 80/443) | D | Un flot de requêtes sur la VM unique rend toute l'application indisponible. | NSG limité à 80/443 ; limitation de débit dans la gateway avec Redis (SCRUM-104), qui laisse passer si Redis est indisponible ; protection réseau contre un flot massif et configuration Traefik : à vérifier | 2 | 3 |
| SE-7 | NSG Azure et SSH vers la VM | E | Une règle SSH temporaire oubliée, ou une clé SSH volée, donne un accès administrateur à la VM, donc à K3s et à toutes les bases. | NSG : seuls 80/443 ouverts ; SSH limité à une IP et désactivé par défaut ; clé obligatoire et root interdit (Terraform, pas encore déployé) | 2 | 3 |
| SE-8 | `/actuator/prometheus` (center, loyalty, notification) | I | Les métriques exposées révèlent les services, les volumes d'activité et les erreurs à qui atteint le port. | Exposition limitée à `health,info,prometheus` ; la gateway ne laisse publique que sa route `/actuator/health` ; aucune authentification sur les métriques | 2 | 1 |
| SE-9 | PostgreSQL center, loyalty, notification | E | Le compte applicatif peut modifier le schéma (`ddl-auto: update`) : une faille dans un service permet de modifier ou supprimer des tables. | Une base par service ; mot de passe en variable d'environnement ; requêtes natives à paramètres liés ; droits du compte et chiffrement au repos : à vérifier | 1 | 3 |

### 5.4 Soukaina : frontend, utilisateurs, chaîne CI/CD

Éléments : frontend Idammen, entités Donneur, Centre, Administrateur, GitHub (dépôt, Actions, GHCR) ;
flux F1, F2, F3, F14.

| N° | Élément ou flux | Lettre | Scénario de menace | Mesure existante | P | I |
| --- | --- | --- | --- | --- | --- | --- |
| B-1 | Frontend | I | Une faille XSS permet de voler le jeton stocké dans le navigateur | Aucune protection XSS formalisée ; CSP prévue | 2 | 3 |
| B-2 | | | | | | |
| B-3 | | | | | | |
| B-4 | | | | | | |
| B-5 | | | | | | |

### 5.5 Menaces transverses (remplies ensemble, de 50 à 57 min)

| N° | Élément ou flux | Lettre | Scénario de menace | Mesure existante | P | I |
| --- | --- | --- | --- | --- | --- | --- |
| T-1 | | | | | | |
| T-2 | | | | | | |
| T-3 | | | | | | |

## 6. Après l'atelier

1. Chaimaa reporte toutes les lignes dans le registre des risques de `docs/threat-model.md`,
   avec le niveau (P × I), la mesure retenue et le ticket associé.
2. Chaque risque élevé sans mesure devient un ticket, ou une exception justifiée selon la
   politique de gestion des vulnérabilités (SCRUM-253).
3. Chacune relit, dans la PR, les risques de ses services.
