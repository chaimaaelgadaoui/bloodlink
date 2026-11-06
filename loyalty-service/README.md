# loyalty-service

Socle du service BloodLink dédié à la fidélité des donneurs : points, récompenses, partenaires et échanges.
Pour l'instant : projet Spring Boot, enregistrement dans Eureka et les 4 entités JPA avec leurs repositories.
Aucun endpoint, ni consommation Kafka (`don-valide`), ni calcul de points ou de niveaux (autres tickets).

- **Port :** 8086
- **Base :** PostgreSQL `loyalty_db`
- **Package :** `com.bloodlink.loyalty` (`entity/`, `repository/`)
- **Stack :** Java 21, Spring Boot 4.1.2, Spring Data JPA, client Eureka

## Modèle de données

Conforme à `docs/diagrammes/02-diagramme-classes.md`. Les liens vers le donor-service se font par identifiant, **sans clé étrangère** (une base par microservice) ; les liens internes à ce service sont de vraies clés étrangères.

| Entité | Table | Attributs | Relations |
|---|---|---|---|
| `PointsDonneur` | `points_donneur` | `id`, `donneurId` (unique), `pointsActuels`, `niveau`, `nombreDonsTotal` | `donneurId` → donneur (sans FK) |
| `Partenaire` | `partenaire` | `id`, `nom`, `type`, `adresse` | 1 partenaire → * récompenses |
| `Recompense` | `recompense` | `id`, `nom`, `description`, `coutPoints`, `type`, `stockDisponible` | `@ManyToOne` obligatoire vers `Partenaire` (`partenaire_id`) |
| `EchangeRecompense` | `echange_recompense` | `id`, `donneurId`, `dateEchange`, `statut`, `codeUtilisation` | `@ManyToOne` obligatoire vers `Recompense` (`recompense_id`) ; `donneurId` sans FK |

`niveau`, `type` et `statut` sont des chaînes libres : aucune règle métier n'est encore imposée.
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

## Lancer

Prérequis : PostgreSQL avec la base `loyalty_db` (créée par `infra/init-db.sql`) et `eureka-server` démarré (8761).

```bash
cd loyalty-service
./mvnw spring-boot:run
```

Le service doit apparaître dans http://localhost:8761 et `http://localhost:8086/actuator/health` doit répondre `UP`.

## Tests

`./mvnw test` : base H2 en mémoire et Eureka désactivé (`src/test/resources/application.yaml`), sans PostgreSQL ni Docker.

- `LoyaltyServiceApplicationTests` : le contexte Spring démarre.
- `SchemaCreationTest` : les 4 tables sont créées ; seules les clés étrangères internes existent (aucune vers un donneur).
- `RepositoryPersistenceTest` : enregistrement et relecture des 4 entités, unicité de `donneurId`, relations Partenaire → Recompense et Recompense → EchangeRecompense, refus d'une récompense sans partenaire et d'un échange sans récompense.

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

Eureka (`eureka-server`, hors Compose) doit tourner sur l'hôte (8761) ; le conteneur s'y enregistre via `host.docker.internal`.
Le mot de passe de `loyalty-postgres` n'est lu qu'à la première création du volume.

**Attention :** ne lancez pas `docker compose --profile loyalty down` : cette commande arrête et supprime aussi `bloodlink-postgres`, Kafka et Kafka UI. Ne jamais ajouter `-v` (supprime les volumes).
