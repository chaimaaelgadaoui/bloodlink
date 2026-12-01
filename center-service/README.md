# center-service

Socle du service BloodLink destiné à la gestion des centres, du stock de sang et des seuils d'alerte.
Le service contient les entités `Centre` et `StockSang` et leurs repositories Spring Data JPA.
Les API de gestion de la fiche centre (SCRUM-66) et du stock avec seuils d'alerte (SCRUM-67) sont décrites plus bas.

## Prérequis

- Maven 3.9+ accessible dans le terminal.
- JDK 21 recommandé par les conventions BloodLink. Temporairement, le JDK 25.0.1 peut être utilisé avec Spring Boot 3.5.16 ; la compilation cible Java 21 via `--release 21`. Les tests et l'application utilisent le JDK qui lance Maven. Une validation sous JDK 21 reste nécessaire.
- PostgreSQL accessible ; l'environnement local utilise le conteneur `bloodlink-center-postgres` et le volume persistant `bloodlink-center-pgdata`.

## Configuration locale

Depuis Git Bash, définir les variables dans le terminal utilisé pour lancer Maven :

```bash
export DB_URL='jdbc:postgresql://127.0.0.1:5432/bloodlink_center'
export DB_USERNAME='bloodlink_center'
read -r -s -p 'Mot de passe PostgreSQL : ' DB_PASSWORD
printf '\n'
export DB_PASSWORD
```

Saisir le mot de passe déjà choisi pour PostgreSQL. Il n'est ni affiché ni inscrit dans la commande.
Ne pas enregistrer de mot de passe dans le dépôt. Ces variables sont temporaires et propres au terminal.

Le nom applicatif est `center-service` et le port HTTP est **8084**.
Hibernate utilise `ddl-auto=update` pour le développement local : il crée les tables manquantes à partir des entités au démarrage.
La base PostgreSQL doit déjà exister.
Pour un déploiement partagé, une stratégie de migrations devra remplacer cette configuration de développement.

## Compilation et lancement

Depuis la racine du dépôt :

```bash
cd center-service
mvn verify
mvn spring-boot:run
```

La première exécution de Maven peut télécharger les dépendances et plugins dans son cache local.
`mvn verify` compile et exécute les tests de persistance décrits ci-dessous.
Le démarrage nécessite les trois variables de connexion et une base disponible.
Arrêter l'application avec `Ctrl+C`, puis retirer le mot de passe du terminal si nécessaire :

```bash
unset DB_PASSWORD
```

## Tests de persistance isolés

Depuis `center-service`, exécuter `mvn test` avec Docker en fonctionnement.
Les variables `DB_URL`, `DB_USERNAME` et `DB_PASSWORD` ne sont pas nécessaires pour ces tests.
La première exécution peut télécharger les dépendances Maven, l'image PostgreSQL et une image auxiliaire de nettoyage Testcontainers.

Tests de l'API (SCRUM-66) :

- `CentreServiceTest` : tests unitaires Mockito (création, modification, 401, 403, 404).
- `StockDonServiceTest` (unitaires), `DonValideConsumerTest` et `DonValideKafkaIntegrationTest` (Kafka embarqué + PostgreSQL temporaire) : stock +1, création du groupe avec seuil 0, doublons (même événement, même don avec un autre `eventId`, plusieurs threads), centre inconnu, 20 dons simultanés.
- `StockServiceTest` (unitaires) et `StockApiIntegrationTest` (MockMvc, PostgreSQL temporaire) : statut d'alerte, un groupe sous son seuil apparaît dans `/alertes`, isolation entre centres, 400/401/403/404.
- `CentreApiIntegrationTest` : `@SpringBootTest` + MockMvc sur un PostgreSQL temporaire (201/200, isolation entre centres, 400 sur latitude/longitude/champs vides, 401, 403, 404). Eureka est désactivé pour ces tests.

`RepositoryPersistenceTest` vérifie la génération des identifiants, l'enregistrement et la relecture des attributs de `Centre` et `StockSang`, ainsi que leur relation.
Chaque scénario force l'écriture SQL puis vide le contexte JPA avant la relecture.
La date de test respecte la précision microseconde de PostgreSQL.

Les tests utilisent `@DataJpaTest` sans serveur HTTP et un conteneur PostgreSQL temporaire non réutilisé :

- Base dédiée `center_repository_test`, port hôte attribué automatiquement, aucun volume persistant monté.
- Connexion fournie par `@ServiceConnection`, prioritaire sur les paramètres de connexion de l'application.
- Vérification avant chaque test que l'URL JDBC et la base correspondent au conteneur temporaire.
- Schéma `create-drop` uniquement dans ce conteneur ; retour arrière transactionnel après chaque test.
- Nettoyage du conteneur temporaire par Testcontainers, sans commande de suppression globale.

Les tests n'utilisent ni le conteneur `bloodlink-center-postgres`, ni la base `bloodlink_center`, ni le volume `bloodlink-center-pgdata`.
Si Docker est indisponible, les tests échouent sans basculer vers la base existante.

## API de gestion de la fiche centre (SCRUM-66)

Routes exposées via l'api-gateway (`/api/centers/**`, déjà routées vers `center-service`). L'identité vient **uniquement** des en-têtes posés par la gateway après vérification du JWT : `X-User-Id` (id du compte auth-service) et `X-User-Role` (`DONNEUR`, `CENTRE` ou `ADMIN`). Elle n'est jamais lue dans le body ni dans l'URL.

| Méthode | Route | Accès | Réponses |
|---|---|---|---|
| `PUT` | `/api/centers/me` | rôle `CENTRE` | `201` fiche créée, `200` fiche modifiée, `400`, `401`, `403` |
| `GET` | `/api/centers/me` | rôle `CENTRE` | `200`, `401`, `403`, `404` (pas encore de fiche) |
| `GET` | `/api/centers/{id}` | tout utilisateur authentifié | `200`, `400` (id non numérique), `401`, `404` |
| `GET` | `/api/centers` | tout utilisateur authentifié | `200` (liste), `401` |

Corps de `PUT /api/centers/me` :

```json
{ "nom": "Centre Nord", "adresse": "1 rue A", "latitude": 33.57, "longitude": -7.59, "telephone": "+212 600-000000" }
```

- Validation : `nom` et `adresse` obligatoires et non vides ; `latitude` obligatoire entre -90 et 90 ; `longitude` obligatoire entre -180 et 180 ; `telephone` optionnel (6 à 20 caractères : chiffres, `+`, espaces, `-`, parenthèses).
- Réponse : `id, nom, adresse, latitude, longitude, telephone`. L'entité JPA et le propriétaire de la fiche ne sont jamais exposés.
- Erreurs au format `{"status": 404, "message": "..."}` ; en `400` de validation, un tableau `erreurs` liste les champs fautifs.
- Un compte `CENTRE` a **une seule fiche** : la colonne `centre.utilisateur_id` (id du compte, sans clé étrangère car le compte appartient à auth-service) est unique. Un centre ne peut donc modifier que sa propre fiche.

**Pas de `DELETE`, volontairement.** La suppression n'est pas demandée par le critère d'acceptation (« créer et modifier sa fiche »). Un centre est aussi référencé par ses stocks de sang (`stock_sang.centre_id`, clé étrangère obligatoire) et, côté autres services, par des identifiants `centreId` (demandes, dons) : supprimer une fiche casserait ces liens. Une désactivation ou une suppression propre pourra faire l'objet d'un ticket dédié.

**Sécurité.** Le service fait confiance aux en-têtes `X-User-*`, car la gateway les efface et les repose à chaque requête. Le port 8084 ne doit donc pas être exposé en dehors de la gateway : un appel direct permettrait de forger ces en-têtes. Tant que la vérification JWT de la gateway (SCRUM-61) n'est pas fusionnée, personne ne pose ces en-têtes et les appels via la gateway reçoivent `401`.

## API de stock et seuils d'alerte (SCRUM-67)

Routes sous `/api/stocks/me/**` (route gateway `/api/stocks/**` déjà existante). Même identité que la fiche centre : `X-User-Id` / `X-User-Role` posés par la gateway. Le centre est retrouvé via `Centre.utilisateurId` : **un centre ne gère que SON stock**, aucun id de centre n'est accepté dans l'URL ni le body. Accès réservé au rôle `CENTRE`.

| Méthode | Route | Réponses |
|---|---|---|
| `PUT` | `/api/stocks/me/{groupe}` | `201` stock créé, `200` remplacé, `400`, `401`, `403`, `404` |
| `GET` | `/api/stocks/me` | `200` (stocks saisis + `nombreGroupesEnAlerte`), `401`, `403`, `404` |
| `GET` | `/api/stocks/me/alertes` | `200` (seulement les groupes en alerte), `401`, `403`, `404` |
| `GET` | `/api/stocks/me/{groupe}` | `200`, `400`, `401`, `403`, `404` (groupe non saisi) |

- `{groupe}` : `A_POSITIF, A_NEGATIF, B_POSITIF, B_NEGATIF, AB_POSITIF, AB_NEGATIF, O_POSITIF, O_NEGATIF` (noms de `docs/kafka-events.md`, en majuscules ; toute autre valeur donne `400`, et le message liste les 8 valeurs acceptées).
- `PUT` : un seul appel règle la quantité **et** le seuil du groupe ; il remplace les deux valeurs. Corps : `{ "quantitePoches": 12, "seuilAlerte": 5 }`. Les deux champs sont obligatoires, entiers entre 0 et 100000. `dateMAJ` est fixée par le service.
- Un seul stock par `(centre, groupe)` : contrainte d'unicité `uk_stock_centre_groupe` (`409` en cas de création simultanée).
- Réponse : `groupeSanguin, quantitePoches, seuilAlerte, enAlerte, dateMAJ`.
- **Statut « en alerte »** : `enAlerte = quantitePoches < seuilAlerte`. Il est calculé à la lecture, jamais stocké : un stock exactement égal au seuil n'est pas en alerte.
- `GET /api/stocks/me` ne renvoie que les groupes déjà saisis, triés dans l'ordre de l'enum.
- Il faut d'abord avoir créé la fiche du centre (`PUT /api/centers/me`), sinon `404`.
- Pas de `DELETE` ni de lecture du stock d'un autre centre dans ce ticket. La mise à jour automatique du stock par l'événement `don-valide` est décrite plus bas (SCRUM-80).

Exemple :

```bash
curl -i -X PUT http://localhost:8084/api/stocks/me/O_NEGATIF -H 'Content-Type: application/json'   -H 'X-User-Id: 1' -H 'X-User-Role: CENTRE' -d '{"quantitePoches":3,"seuilAlerte":10}'   # 201, enAlerte=true
curl -i http://localhost:8084/api/stocks/me/alertes -H 'X-User-Id: 1' -H 'X-User-Role: CENTRE'
```

## Mise à jour du stock après un don validé (SCRUM-80)

Le service consomme le topic Kafka **`don-valide`** (producteur : request-service, format dans `docs/kafka-events.md`, `group-id: center-service`) et ajoute la poche au stock du bon groupe : **le stock augmente de `quantite` (1) après chaque don validé**.

```json
{"eventId":"uuid","donId":108,"demandeId":42,"donneurId":17,"centreId":3,"groupeSanguin":"O_NEGATIF","quantite":1,"dateDon":"2026-10-14T15:40:00"}
```

- ⚠️ **`centreId` = `Centre.id` du center-service** (l'`id` renvoyé par `GET /api/centers/me`), pas l'id du compte (`X-User-Id` / `utilisateurId`). Le request-service reprend le `centreId` envoyé à la création de la demande : le client doit donc fournir cet id. Un autre id ne correspondra à aucun centre (voir « centre inconnu »).
- **Stock du groupe absent** : la ligne est créée avec `quantitePoches = quantite` et `seuilAlerte = 0` (le groupe n'est donc pas « en alerte » tant que le centre n'a pas réglé son seuil avec `PUT /api/stocks/me/{groupe}`). **Stock existant** : la quantité est augmentée, le seuil n'est pas modifié.
- **Centre inconnu** : avertissement dans le journal avec `donId` et `centreId` (aucune donnée personnelle), puis abandon, sans relance et sans file d'erreurs. Même traitement pour un groupe sanguin invalide, une quantité absente, ≤ 0 ou > 100000, ou un JSON illisible.
- **Anti-doublon sur `donId`** (la clé métier : le producteur génère un nouvel `eventId` à chaque publication) : la table `don_comptabilise` (`donId` unique, `eventId` conservé pour la trace) est écrite **dans la même transaction** que l'ajout au stock. Un événement reçu deux fois, ou un même don republié avec un autre `eventId`, n'ajoute qu'une seule poche.
- **Accès concurrents** : l'ajout est une seule instruction SQL atomique (`INSERT ... ON CONFLICT (centre_id, groupe_sanguin) DO UPDATE SET quantite_poches = quantite_poches + ...`). Deux dons simultanés ne s'écrasent donc pas, y compris quand la ligne n'existe pas encore. Cette requête est propre à PostgreSQL.
- **Limite connue** : le `PUT /api/stocks/me/{groupe}` du centre **remplace** la quantité (SCRUM-67). S'il est exécuté au même instant qu'un don, ou juste après une lecture ancienne, il peut écraser la poche d'un don très proche. Aucun verrou supplémentaire n'est ajouté dans ce ticket.

Configuration (`application.yml`) : `spring.kafka.bootstrap-servers: localhost:9092`, `consumer.group-id: center-service`, `auto-offset-reset: earliest`. Le topic `don-valide` est créé par le service `kafka-init` de `infra/docker-compose.yml`. Le center-service n'est pas encore conteneurisé (pas de configuration Docker dans ce ticket).

## Intégrations

Le service s'enregistre dans Eureka (`http://localhost:8761/eureka/`) pour être joignable via `lb://center-service`. Kafka (`don-valide`) est consommé depuis SCRUM-80 ; Config Server n'est pas encore intégré.

## Entités et repositories

- `Centre` : identifiant `Long` généré, `utilisateurId` (id du compte propriétaire, unique, sans clé étrangère, nullable pour les fiches antérieures à SCRUM-66), nom, adresse, latitude et longitude (`double`), téléphone.
- `StockSang` : identifiant `Long` généré, centre, groupe sanguin (enum `GroupeSanguin`, stocké en texte, unique par centre), quantité de poches et seuil d'alerte (`int`), date de mise à jour (`Instant`).
- La relation unidirectionnelle `StockSang.centre` utilise `@ManyToOne` en chargement différé et une clé étrangère obligatoire `centre_id` vers `centre.id`. Plusieurs stocks peuvent référencer un centre. Aucune suppression en cascade n'est configurée.
- `dateMAJ` est renseignée par `StockService` à chaque `PUT` ; aucun callback JPA ne la met à jour.
- `CentreRepository` et `StockSangRepository` étendent `JpaRepository` et fournissent les opérations de persistance standard, sans endpoint HTTP.

Depuis SCRUM-67, les groupes sont limités aux 8 de l'enum, l'unicité `(centre, groupe)` est imposée et les quantités sont validées (0 à 100000) par l'API.

## Vérification des tables PostgreSQL

Après compilation et démarrage de cette version du service avec les variables de connexion, vérifier les tables et leurs contraintes en lecture seule :

```bash
docker exec bloodlink-center-postgres psql -X -U bloodlink_center -d bloodlink_center -c '\dt public.*'
docker exec bloodlink-center-postgres psql -X -U bloodlink_center -d bloodlink_center -c '\d public.centre'
docker exec bloodlink-center-postgres psql -X -U bloodlink_center -d bloodlink_center -c '\d public.stock_sang'
```

Les tables attendues sont `centre` et `stock_sang`, chacune avec une clé primaire `id` générée. `stock_sang` porte l'unicité `(centre_id, groupe_sanguin)`.
La table `stock_sang` doit contenir `centre_id` non nullable et une clé étrangère vers `centre(id)`.
La création effective du schéma et la persistance doivent être vérifiées sur PostgreSQL ; une compilation réussie ne les valide pas.

## Documentation Swagger (SCRUM-97)

Service démarré :

- Interface : http://localhost:8084/swagger-ui.html
- Description OpenAPI (JSON) : http://localhost:8084/v3/api-docs

Ces adresses sont servies directement par le service (la gateway ne les expose pas). Pour tester un endpoint depuis Swagger, saisir les en-têtes `X-User-Id` et `X-User-Role`, que la gateway ajoute normalement après vérification du JWT.

## Donneurs proches du centre (SCRUM-248)

`GET /api/centers/me/nearby-donors` (rôle CENTRE) : donneurs autour du centre, triés par distance.

| Paramètre | Défaut | Effet |
|---|---|---|
| `rayonKm` | `15` | Rayon de recherche, jusqu'à 100 km |
| `groupeSanguin` | aucun | Groupe du **receveur** (ex. `A_POSITIF`) : seuls les donneurs compatibles sont renvoyés |
| `eligiblesSeulement` | `false` | `true` : seuls les donneurs au statut `ELIGIBLE` sont renvoyés |

Sans filtre, tous les donneurs proches sont renvoyés avec leur statut (la page carte les distingue).
