# notification-service

Service BloodLink qui prévient les donneurs trouvés pour une demande urgente : il consomme l'événement Kafka `donneurs-trouves`, envoie un **email** (Spring Mail, Mailtrap en développement) et un **SMS simulé** (simple log) à chaque donneur, et **enregistre chaque notification**.
Il envoie aussi, à chaque don validé, un **email de confirmation avec les points gagnés** (SCRUM-83). Aucun endpoint HTTP métier.

- **Port :** 8085
- **Base :** PostgreSQL `notification_db`

## Fonctionnement (SCRUM-68)

1. `DonneursTrouvesConsumer` lit le topic `donneurs-trouves` (`group-id: notification-service`, JSON décrit dans `docs/kafka-events.md`). Un message illisible est journalisé et ignoré.
2. Pour chaque donneur de l'événement, `NotificationService` demande ses coordonnées au **donor-service** (appel REST via Eureka, voir le contrat ci-dessous) : l'événement ne contient que `donneurId` et `distanceKm`, et ce service n'accède jamais à la base d'un autre service.
3. Un email, puis un SMS simulé (log `SMS simulé vers ***3456 ...`, numéro masqué), sont « envoyés » ; **chaque tentative est enregistrée** dans `notification`.
4. **Un échec n'arrête rien** : le statut est `ECHEC` avec un code court, le donneur suivant est traité et le consommateur continue. Il n'y a pas de relance automatique des `ECHEC`.
5. **Pas de doublon** : la contrainte d'unicité `(event_id, donneur_id, canal)` et un contrôle préalable font qu'un événement reçu deux fois n'envoie rien de plus.

### Confirmation d'un don validé (SCRUM-83)

`PointsCreditesConsumer` lit le topic **`points-credites`** (`group-id: notification-service`, publié par le loyalty-service **après** le crédit des points, format dans `docs/kafka-events.md`). Le service ne consomme pas `don-valide` : les points et le niveau sont calculés par le loyalty-service, et l'événement `points-credites` contient exactement les valeurs à afficher (pas de règle dupliquée, pas de course avec le crédit).

L'email (un seul canal, pas de SMS) contient : la confirmation du don, les **points gagnés**, le **solde** actuel et le **niveau** ; si `niveauChange` est vrai, un message spécial (« Félicitations ! Vous passez au niveau Argent ! »). Les coordonnées viennent du donor-service, comme pour SCRUM-68 (`GET /internal/donors/{id}/contact`, `donneurId` = id du profil).

- **Une seule confirmation par don** : clé métier `donId` (colonne `notification.don_id`, unicité `(don_id, canal)`), en plus d'un contrôle préalable. Le même événement reçu deux fois, ou republié avec un autre `eventId` (la publication est « au moins une fois »), n'envoie qu'un email.
- **Échec** (contact introuvable ou indisponible, adresse absente, SMTP refusé) : ligne `ECHEC` avec un code court (`DONNEUR_INTROUVABLE`, `CONTACT_INDISPONIBLE`, `EMAIL_ABSENT`, `ENVOI_IMPOSSIBLE`), sans relance automatique et sans interrompre le consommateur. L'email n'est jamais stocké.
- Colonnes ajoutées à `notification` : `type` (`DEMANDE_URGENTE` pour SCRUM-68, `CONFIRMATION_DON` pour SCRUM-83) et `don_id`, nullables (les lignes de SCRUM-68 ne sont pas affectées).
- Limite Mailtrap gratuit : voir `MAIL_MIN_INTERVAL_MS` ci-dessus (un email toutes les ~10 s, quota mensuel limité).

### Entité `Notification` (table `notification`)

`id`, `eventId`, `type`, `donId`, `donneurId`, `demandeId`, `canal` (`EMAIL` ou `SMS`), `dateEnvoi`, `statut` (`ENVOYEE` ou `ECHEC`), `motifEchec`.
Ni l'email ni le téléphone ne sont stockés. Motifs d'échec : `DONNEUR_INTROUVABLE` (404 du donor-service), `CONTACT_INDISPONIBLE` (donor-service injoignable ou en erreur), `EMAIL_ABSENT`, `TELEPHONE_ABSENT`, `ENVOI_IMPOSSIBLE` (SMTP refusé ou sans réponse).

### Contrat attendu du donor-service (à fournir par son responsable)

Le notification-service appelle `http://donor-service` (résolu par Eureka, `RestClient` `@LoadBalanced`).

**`{id}` est l'id du *profil* donneur (`Donneur.id` du donor-service)**, le même `donneurId` que dans les événements Kafka (`donneurs-trouves`). Ce n'est **pas** l'id du compte d'authentification (`X-User-Id` / `utilisateurId`). Le notification-service transmet le `donneurId` de l'événement tel quel, sans conversion, et l'enregistre tel quel dans `notification.donneur_id`.

```
GET /internal/donors/{id}/contact
200 → {"donneurId": 17, "nom": "Sara", "email": "sara@example.com", "telephone": "+212600123456"}
404 → donneur inconnu
```

- Endpoint **interne** : il ne doit **pas** être routé par l'api-gateway (aucune route `/internal/**`), car il expose des données personnelles.
- Tant qu'il n'existe pas, chaque notification est enregistrée en `ECHEC` (`DONNEUR_INTROUVABLE` ou `CONTACT_INDISPONIBLE`) et aucun email n'est envoyé.

## Configuration

Les identifiants PostgreSQL viennent de variables d'environnement (aucun secret dans le dépôt) :

```bash
export DB_URL='jdbc:postgresql://localhost:5432/notification_db'   # optionnel (valeur par défaut)
export DB_USERNAME='bloodlink'                                      # optionnel (valeur par défaut)
export DB_PASSWORD='...'                                            # obligatoire
```

### Kafka et email (variables d'environnement, jamais dans le code)

| Variable | Rôle | Défaut |
|---|---|---|
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | broker Kafka | `localhost:9092` (`kafka:29092` dans Docker) |
| `MAIL_HOST` / `MAIL_PORT` | serveur SMTP | `sandbox.smtp.mailtrap.io` / `2525` |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | identifiants Mailtrap | vides : l'envoi échoue proprement (`ECHEC`) |
| `MAIL_FROM` | expéditeur | `no-reply@bloodlink.local` |
| `MAIL_MIN_INTERVAL_MS` | délai minimum entre deux emails. Mailtrap gratuit renvoie `550 Too many emails per second` si deux emails partent à moins de ~10 s d'intervalle (mesuré) | `0` (11000 dans Docker). Un événement avec N donneurs prend donc ~11 s × N en Docker/Mailtrap ; à mettre à 0 avec un vrai fournisseur SMTP |
| `DONOR_SERVICE_URL` | surcharge de `http://donor-service` (test local uniquement) | résolu par Eureka |

Dans Docker, les identifiants Mailtrap se saisissent avec `.\infra\set-mailtrap-credentials.ps1` (saisie masquée, écrit dans `infra/.env`, ignoré par Git). L'indicateur de santé « mail » est désactivé pour que `/actuator/health` ne dépende pas de Mailtrap.

## Lancer

Prérequis : PostgreSQL avec la base `notification_db`, Kafka (topic `donneurs-trouves`, voir `infra/`) et `eureka-server` démarré (8761).

```bash
cd notification-service
./mvnw spring-boot:run
```

Le service doit apparaître dans http://localhost:8761.

## Tests

`./mvnw test` : base H2 en mémoire, Eureka désactivé et Kafka embarqué (`src/test/resources/application.yaml`), sans PostgreSQL ni Docker, aucun email réel.

- `NotificationServiceTest` : unitaires (envoi, échec SMTP, donneur introuvable, contact absent, doublon, événement incomplet).
- `DonneursTrouvesConsumerTest` et `RestDonneurContactClientTest` : lecture du JSON de `docs/kafka-events.md`, appel et erreurs du donor-service (faux serveur HTTP).
- `ConfirmationDonServiceTest`, `PointsCreditesConsumerTest` et `PointsCreditesKafkaIntegrationTest` (SCRUM-83) : contenu de l'email (points gagnés, total, niveau, message de changement de niveau), une seule confirmation par `donId` (rejeu, autre `eventId`), contact absent, SMTP en panne, message illisible.
- `DonneursTrouvesKafkaIntegrationTest` : Kafka embarqué → consommateur → base H2, `JavaMailSender` et donor-service simulés ; vérifie les emails, les lignes enregistrées, l'échec SMTP et le doublon.
## Docker (profil Compose `notification`)

Deux conteneurs : `notification-service` (Spring Boot, image multi-stage JDK 21 → JRE 21) et `notification-postgres` (PostgreSQL 16 dédié, volume `notification-postgres-data`). Le profil n'affecte pas le reste de la stack.

```bash
cd infra
cp .env.example .env            # puis renseigner NOTIFICATION_DB_PASSWORD (fichier ignoré par Git)
.\set-mailtrap-credentials.ps1   # identifiants Mailtrap (saisie masquée) ; sinon les emails sont tracés en ECHEC
docker compose --profile notification up -d --build
docker compose --profile notification ps
docker compose --profile notification logs -f notification-service
docker compose --profile notification down        # conserve le volume (ajouter -v pour le supprimer)
```

Eureka (`eureka-server`, hors Compose) doit tourner sur l'hôte (8761) ; le conteneur s'y enregistre via `host.docker.internal`. Le conteneur rejoint aussi le réseau Compose par défaut pour joindre Kafka (`kafka:29092`) ; il attend que Kafka soit sain.
