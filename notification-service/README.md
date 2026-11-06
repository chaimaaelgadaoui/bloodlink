# notification-service

Socle du service BloodLink dédié aux notifications (emails / SMS simulés).
Pour l'instant : projet Spring Boot, enregistrement dans Eureka, entité `Notification` et son repository JPA.
Aucun endpoint, ni Kafka, ni envoi réel (autres tickets).

- **Port :** 8085
- **Base :** PostgreSQL `notification_db`

## Entité `Notification`

`id`, `donneurId`, `demandeId`, `canal`, `dateEnvoi`, `statut` (table `notification`).

## Configuration

Les identifiants PostgreSQL viennent de variables d'environnement (aucun secret dans le dépôt) :

```bash
export DB_URL='jdbc:postgresql://localhost:5432/notification_db'   # optionnel (valeur par défaut)
export DB_USERNAME='bloodlink'                                      # optionnel (valeur par défaut)
export DB_PASSWORD='...'                                            # obligatoire
```

## Lancer

Prérequis : PostgreSQL avec la base `notification_db`, et `eureka-server` démarré (8761).

```bash
cd notification-service
./mvnw spring-boot:run
```

Le service doit apparaître dans http://localhost:8761.

## Tests

`./mvnw test` : base H2 en mémoire et Eureka désactivé (`src/test/resources/application.yaml`), sans PostgreSQL ni Docker.
## Docker (profil Compose `notification`)

Deux conteneurs : `notification-service` (Spring Boot, image multi-stage JDK 21 → JRE 21) et `notification-postgres` (PostgreSQL 16 dédié, volume `notification-postgres-data`). Le profil n'affecte pas le reste de la stack.

```bash
cd infra
cp .env.example .env            # puis renseigner NOTIFICATION_DB_PASSWORD (fichier ignoré par Git)
docker compose --profile notification up -d --build
docker compose --profile notification ps
docker compose --profile notification logs -f notification-service
docker compose --profile notification down        # conserve le volume (ajouter -v pour le supprimer)
```

Eureka (`eureka-server`, hors Compose) doit tourner sur l'hôte (8761) ; le conteneur s'y enregistre via `host.docker.internal`.
