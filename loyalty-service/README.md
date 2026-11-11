# loyalty-service

Socle du service BloodLink dédié à la fidélité des donneurs : points, récompenses, partenaires et échanges.
Il consomme l'événement Kafka `don-valide` pour **créditer des points** à chaque don validé et gérer les **niveaux Bronze / Argent / Or** (SCRUM-81), et porte les 4 entités JPA de fidélité avec leurs repositories.
Après chaque crédit, il **publie l'événement `points-credites`** (SCRUM-83) pour que le notification-service confirme le don par email. Aucun endpoint HTTP pour l'instant (API de lecture et échanges de récompenses : SCRUM-82).

- **Port :** 8086
- **Base :** PostgreSQL `loyalty_db`
- **Package :** `com.bloodlink.loyalty` (`entity/`, `repository/`)
- **Stack :** Java 21, Spring Boot 4.1.2, Spring Data JPA, client Eureka

## Modèle de données

Conforme à `docs/diagrammes/02-diagramme-classes.md`. Les liens vers le donor-service se font par identifiant, **sans clé étrangère** (une base par microservice) ; les liens internes à ce service sont de vraies clés étrangères.

| Entité | Table | Attributs | Relations |
|---|---|---|---|
| `PointsDonneur` | `points_donneur` | `id`, `donneurId` (unique), `pointsActuels` (solde dépensable), `pointsCumules` (total gagné, jamais diminué), `niveau` (`BRONZE` / `ARGENT` / `OR`), `nombreDonsTotal` | `donneurId` → donneur (sans FK) |
| `Partenaire` | `partenaire` | `id`, `nom`, `type`, `adresse` | 1 partenaire → * récompenses |
| `Recompense` | `recompense` | `id`, `nom`, `description`, `coutPoints`, `type`, `stockDisponible` | `@ManyToOne` obligatoire vers `Partenaire` (`partenaire_id`) |
| `EchangeRecompense` | `echange_recompense` | `id`, `donneurId`, `dateEchange`, `statut`, `codeUtilisation` | `@ManyToOne` obligatoire vers `Recompense` (`recompense_id`) ; `donneurId` sans FK |

`type` et `statut` (récompenses, échanges) sont des chaînes libres. Une 5e table, `don_credite`, garde la trace des dons déjà crédités (voir ci-dessous).
Les repositories étendent `JpaRepository` ; quatre méthodes dérivées simples sont ajoutées :
`PointsDonneurRepository.findByDonneurId`, `RecompenseRepository.findByPartenaireId`, `EchangeRecompenseRepository.findByDonneurId`.

## Configuration

Les identifiants PostgreSQL viennent de variables d'environnement (aucun secret dans le dépôt) :

```bash
export DB_URL='jdbc:postgresql://localhost:5432/loyalty_db'   # optionnel (valeur par défaut)
export DB_USERNAME='bloodlink'                                 # optionnel (valeur par défaut)
export DB_PASSWORD='...'                                       # obligatoire
```

Hibernate utilise `ddl-auto: update` (développement) : les 4 tables sont créées au démarrage.
`eureka.client.service-url.defaultZone` vaut `http://localhost:8761/eureka/`.

## Points et niveaux après un don validé (SCRUM-81)

Le service consomme le topic **`don-valide`** (producteur : request-service, format dans `docs/kafka-events.md`, `group-id: loyalty-service`) :

```json
{"eventId":"uuid","donId":108,"demandeId":42,"donneurId":17,"centreId":3,"groupeSanguin":"O_NEGATIF","quantite":1,"dateDon":"2026-10-14T15:40:00"}
```

- **Points** : `loyalty.points-par-don` (100 par défaut) par don validé, quelle que soit la `quantite`.
- **Niveaux**, calculés sur les **points cumulés** (`pointsCumules`), seuils inclusifs et configurables :

  | Niveau | Points cumulés (défaut) | Dons (à 100 points) |
  |---|---|---|
  | `BRONZE` | moins de 500 | 0 à 4 |
  | `ARGENT` | 500 à 1499 (`loyalty.niveaux.argent-seuil`) | 5 à 14 |
  | `OR` | 1500 et plus (`loyalty.niveaux.or-seuil`) | 15 et plus |

  Variables d'environnement : `LOYALTY_POINTS_PAR_DON`, `LOYALTY_SEUIL_ARGENT`, `LOYALTY_SEUIL_OR`. Une configuration incohérente (`argent-seuil` ≥ `or-seuil`, valeurs < 1) empêche le démarrage.
- **Le niveau ne baisse jamais** : il dépend de `pointsCumules`, qui n'est jamais diminué. Un échange de récompense (SCRUM-82) diminuera seulement `pointsActuels` (le solde dépensable).
- **Premier don** : la ligne `PointsDonneur` est créée (BRONZE). Le service ne vérifie pas que le donneur existe (il n'accède pas à la base du donor-service) et fait confiance à l'événement.
- **`donneurId` = id du PROFIL donneur** (`Donneur.id` du donor-service), le même que dans les événements Kafka. Ce n'est **pas** l'id du compte d'authentification (`X-User-Id`).
- **Anti-doublon sur `donId`** (le producteur génère un nouvel `eventId` à chaque publication) : la table `don_credite` (`donId` unique, `eventId` conservé pour la trace) est écrite dans la **même transaction** que le crédit. Un événement reçu deux fois, ou un même don republié avec un autre `eventId`, ne crédite qu'une fois.
- **Accès concurrents** : la ligne est créée par `INSERT ... ON CONFLICT (donneur_id) DO NOTHING`, puis relue avec un verrou (`SELECT ... FOR UPDATE`) : deux dons du même donneur se traitent l'un après l'autre, sans perte de points. Ces requêtes sont propres à PostgreSQL.
- **Événement invalide** (`donId` ou `donneurId` manquant, JSON illisible) : avertissement dans les logs, puis abandon sans relance.

### Pour SCRUM-82 : correspondance compte → profil donneur

Les points sont rangés par `donneurId` (id du **profil**). Or, derrière la gateway, l'utilisateur connecté n'est identifié que par `X-User-Id`, l'id du **compte** d'authentification. Le loyalty-service ne peut pas passer de l'un à l'autre sans interroger le donor-service (la base du donor-service lui est interdite). Aucune API de lecture n'est donc exposée dans ce ticket : SCRUM-82 devra choisir comment obtenir l'id du profil (appel au donor-service, ou autre mécanisme).

## Publication de `points-credites` (SCRUM-83)

Après le crédit des points d'un don, le service publie sur le topic **`points-credites`** (clé = `donneurId`, consommateur : notification-service, format dans `docs/kafka-events.md`). L'événement ne contient **aucune donnée personnelle**, seulement des identifiants :

```json
{"eventId":"uuid","donId":108,"demandeId":42,"donneurId":17,"pointsGagnes":100,"pointsActuels":500,"pointsCumules":500,
 "niveau":"ARGENT","niveauPrecedent":"BRONZE","niveauChange":true,"dateCredit":"2026-11-08T10:00:00"}
```

- **Pourquoi un événement ?** Les points et les niveaux sont calculés ici (propriétaire de la règle) : le notification-service ne peut ni les recalculer ni les connaître sans dupliquer la règle. Cet événement est publié **après** le crédit, donc ses valeurs sont exactes.
- **Publication fiable (boîte d'envoi / outbox)** : l'événement est écrit dans la table `evenement_sortant` **dans la même transaction que le crédit** (avec `don_credite`). Un publieur planifié (`PublicationOutbox`, toutes les 2 s) l'envoie à Kafka et ne le marque `publieLe` qu'**après l'accusé de réception**. Si Kafka est indisponible, la ligne reste en attente (compteur `tentatives`) et est réessayée au passage suivant : le crédit n'est jamais publié « à moitié », et une confirmation n'est que **retardée**, jamais perdue.
- **Au moins une fois** : si l'accusé est perdu, l'événement peut être publié deux fois ; le consommateur dédoublonne par `donId`. Un `don-valide` rejoué ne crée pas de nouvel événement (la ligne d'outbox naît avec `don_credite`).
- **Configuration** : `loyalty.outbox.actif` (`LOYALTY_OUTBOX_ACTIF`, `true` par défaut) et `loyalty.outbox.intervalle-ms` (`LOYALTY_OUTBOX_INTERVALLE_MS`, 2000). Le producteur a des délais courts (`max.block.ms` 5 s, `delivery.timeout.ms` 10 s) pour ne pas bloquer le publieur si Kafka est arrêté.
- Plusieurs instances du service pourraient publier la même ligne : acceptable grâce au dédoublonnage côté consommateur.

## Lancer

Prérequis : PostgreSQL avec la base `loyalty_db` (créée par `infra/init-db.sql`), Kafka (`localhost:9092`, topic `don-valide` créé par `infra/`) et `eureka-server` démarré (8761).

```bash
cd loyalty-service
./mvnw spring-boot:run
```

Le service doit apparaître dans http://localhost:8761 et `http://localhost:8086/actuator/health` doit répondre `UP`.

## Tests

`./mvnw test` : base H2 en mémoire, Eureka et listener Kafka désactivés (`src/test/resources/application.yaml`). **Docker est nécessaire** pour `DonValideKafkaIntegrationTest` et `PointsCreditesKafkaIntegrationTest` (PostgreSQL via Testcontainers) ; les autres tests n'en ont pas besoin.

- `LoyaltyServiceApplicationTests` : le contexte Spring démarre.
- `SchemaCreationTest` : les tables sont créées (4 entités + `don_credite` + `evenement_sortant`) ; seules les clés étrangères internes existent (aucune vers un donneur).
- `RepositoryPersistenceTest` : enregistrement et relecture des 4 entités, unicité de `donneurId`, relations Partenaire → Recompense et Recompense → EchangeRecompense, refus d'une récompense sans partenaire et d'un échange sans récompense.

- `NiveauCalculateurTest` : passage de niveau exactement aux seuils (499 / 500 / 1499 / 1500), seuils configurables, configuration incohérente refusée.
- `PointsServiceTest` (unitaires) et `DonValideConsumerTest` : crédit, 5e et 15e don, solde dépensé sans baisse de niveau, doublon, événement invalide, JSON illisible.
- `PublicationOutboxTest` (unitaires) et `PointsCreditesKafkaIntegrationTest` (Kafka embarqué + PostgreSQL réel) : l'événement `points-credites` est publié avec les bons champs et la clé `donneurId`, `niveauChange` au 5e don (BRONZE → ARGENT), un `don-valide` rejoué ne produit qu'un événement, un échec Kafka laisse la ligne en attente puis elle est republiée.
- `DonValideKafkaIntegrationTest` (Kafka embarqué + PostgreSQL réel) : points +100 après un don, BRONZE → ARGENT au 5e don et ARGENT → OR au 15e, doublons (rejeu, autre `eventId`, plusieurs threads), 20 dons simultanés du même donneur, plusieurs donneurs en parallèle.

La création réelle des tables sur PostgreSQL et l'enregistrement Eureka se vérifient en lançant le service (voir ci-dessus) :

```bash
docker exec bloodlink-postgres psql -U bloodlink -d loyalty_db -c '\dt'
```

## Docker

Profil Compose `loyalty` : deux conteneurs, `loyalty-service` (Spring Boot, image multi-stage JDK 21 → JRE 21, port 8086) et `loyalty-postgres` (PostgreSQL 16 dédié, base `loyalty_db`, utilisateur `loyalty_user`, volume nommé `loyalty-postgres-data`, réseau `bloodlink-loyalty-net`, healthcheck `pg_isready`). Le profil n'affecte pas le reste de la stack ni le profil `notification`.

```bash
cd infra
cp .env.example .env                # puis renseigner LOYALTY_DB_PASSWORD (fichier ignoré par Git)
# ou, pour une saisie masquée du mot de passe, dans PowerShell : .set-loyalty-password.ps1
docker compose --profile loyalty up -d --build
docker compose --profile loyalty ps
docker compose --profile loyalty logs -f loyalty-service
# arrêt des seuls conteneurs loyalty (le volume est conservé) :
docker compose --profile loyalty stop loyalty-service loyalty-postgres
```

Eureka (`eureka-server`, hors Compose) doit tourner sur l'hôte (8761) ; le conteneur s'y enregistre via `host.docker.internal`. Le conteneur rejoint aussi le réseau Compose par défaut pour joindre Kafka (`kafka:29092`) et attend que Kafka soit sain ; les points par don et les seuils se règlent par `LOYALTY_POINTS_PAR_DON`, `LOYALTY_SEUIL_ARGENT`, `LOYALTY_SEUIL_OR` (voir `infra/.env.example`).
Le mot de passe de `loyalty-postgres` n'est lu qu'à la première création du volume.

**Attention :** ne lancez pas `docker compose --profile loyalty down` : cette commande arrête et supprime aussi `bloodlink-postgres`, Kafka et Kafka UI. Ne jamais ajouter `-v` (supprime les volumes).
