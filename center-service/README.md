# center-service

Socle du service BloodLink destiné à la gestion des centres, du stock de sang et des seuils d'alerte.
Le service contient les entités `Centre` et `StockSang` et leurs repositories Spring Data JPA.
Aucune API métier n'est encore exposée.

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

## Intégrations et endpoints

Aucun endpoint métier n'est exposé ; une réponse HTTP 404 à la racine est normale.
Eureka, Config Server, API Gateway et Kafka ne sont pas encore intégrés.

## Entités et repositories

- `Centre` : identifiant `Long` généré, nom, adresse, latitude et longitude (`double`), téléphone.
- `StockSang` : identifiant `Long` généré, centre, groupe sanguin (`String`), quantité de poches et seuil d'alerte (`int`), date de mise à jour (`Instant`).
- La relation unidirectionnelle `StockSang.centre` utilise `@ManyToOne` en chargement différé et une clé étrangère obligatoire `centre_id` vers `centre.id`. Plusieurs stocks peuvent référencer un centre. Aucune suppression en cascade n'est configurée.
- `dateMAJ` doit être renseignée explicitement ; aucun callback ne la met à jour automatiquement.
- `CentreRepository` et `StockSangRepository` étendent `JpaRepository` et fournissent les opérations de persistance standard, sans endpoint HTTP.

Aucune contrainte métier supplémentaire n'est ajoutée : ni unicité centre/groupe, ni liste de groupes imposée, ni validation des quantités.

## Vérification des tables PostgreSQL

Après compilation et démarrage de cette version du service avec les variables de connexion, vérifier les tables et leurs contraintes en lecture seule :

```bash
docker exec bloodlink-center-postgres psql -X -U bloodlink_center -d bloodlink_center -c '\dt public.*'
docker exec bloodlink-center-postgres psql -X -U bloodlink_center -d bloodlink_center -c '\d public.centre'
docker exec bloodlink-center-postgres psql -X -U bloodlink_center -d bloodlink_center -c '\d public.stock_sang'
```

Les tables attendues sont `centre` et `stock_sang`, chacune avec une clé primaire `id` générée.
La table `stock_sang` doit contenir `centre_id` non nullable et une clé étrangère vers `centre(id)`.
La création effective du schéma et la persistance doivent être vérifiées sur PostgreSQL ; une compilation réussie ne les valide pas.
