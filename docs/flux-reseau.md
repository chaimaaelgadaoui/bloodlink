# Matrice des flux réseau [SCRUM-261]

> Base des NetworkPolicies de Kubernetes (K3s). Relevée dans le code de `main` le 26 décembre 2026 : appels HTTP (`RestClient`, Feign, routes de la gateway), topics Kafka (`@KafkaListener`, `kafkaTemplate.send`) et fichiers de configuration. **Les noms de pods, d'étiquettes et de namespace seront ajustés quand le chart Helm (SCRUM-107) existera** ; les noms de services ci-dessous sont ceux d'Eureka.

## 1. Principe

1. Un **refus par défaut** (entrée et sortie) dans le namespace de l'application.
2. Une règle d'autorisation par ligne des tableaux 3 à 7, et rien d'autre.
3. Seul **Traefik** reçoit du trafic d'Internet (ports 80 et 443 du NSG Azure). Aucun service n'est joignable de l'extérieur.

Menaces traitées : CE-1, CE-5, CE-11, KK-1, KK-8, KK-9, SE-2, SE-3 et le contournement de la gateway (voir [registre-risques.md](registre-risques.md)).

## 2. Services et ports

| Service | Port | Base de données |
| --- | --- | --- |
| api-gateway | 8080 | aucune (Redis) |
| config-server | 8888 | aucune |
| eureka-server | 8761 | aucune |
| donor-service | 8081 | `donor_db` |
| request-service | 8082 | `request_db` |
| matching-service | 8083 | `matching_db` |
| center-service | 8084 | `center_db` |
| notification-service | 8085 | `notification_db` |
| loyalty-service | 8086 | `loyalty_db` |
| auth-service | 8087 | `auth_db` |

Un seul PostgreSQL (5432) héberge toutes les bases (voir CE-8).

## 3. Entrée : Internet vers la gateway

| De | Vers | Port | Règle |
| --- | --- | --- | --- |
| Traefik | api-gateway | 8080 | Autoriser |
| Traefik | frontend | 8080 | Autoriser |
| Tout le reste | api-gateway et services | tous | Refuser |

## 4. La gateway vers les services (routes de `application.yaml`)

| Route | Service | Port |
| --- | --- | --- |
| `/api/auth/**`, `/api/admin/**` | auth-service | 8087 |
| `/api/admin/audit/**`, `/api/donors/**` | donor-service | 8081 |
| `/api/requests/**`, `/api/donations/**`, `/api/demo/**` | request-service | 8082 |
| `/api/matching/**` | matching-service | 8083 |
| `/api/centers/**`, `/api/stocks/**`, `/api/public/reserves` | center-service | 8084 |
| `/api/notifications/**` | notification-service | 8085 |
| `/api/loyalty/**` | loyalty-service | 8086 |

Règle : api-gateway **vers** chacun de ces services, sur son port. Aucune route `/internal/**` n'existe dans la gateway.

## 5. Appels HTTP de service à service

| De | Vers | Route | Pourquoi |
| --- | --- | --- | --- |
| auth-service | center-service | `/internal/centres` | Fiches des comptes centre |
| center-service | donor-service | `/internal/donors/nearby` | Donneurs proches d'un centre |
| loyalty-service | donor-service | `/internal/donors/by-user/{id}` | Identité du donneur |
| notification-service | donor-service | `/internal/donors/by-user/{id}/contact`, `/internal/donors/{id}/contact` | E-mail et téléphone (donnée personnelle) |
| matching-service | donor-service | `/api/donors` | Candidats pour une demande |
| request-service | center-service | `/api/centers/me` | Fiche du centre |

**Point sensible :** les routes `/contact` du donor-service renvoient un e-mail et un téléphone. Seuls **notification-service** doit pouvoir les joindre (et request-service si Chaimaa les utilise). Règle à écrire route par route si l'outil le permet, sinon par service.

## 6. Kafka (PostgreSQL en 5432, Kafka en 9092)

| Topic | Producteur | Consommateurs |
| --- | --- | --- |
| `demande-creee` | request-service | matching-service |
| `donneurs-trouves` | matching-service | notification-service, request-service |
| `don-valide` | request-service | center-service, donor-service, loyalty-service |
| `points-credites` | loyalty-service | notification-service |
| `centre-statut` | auth-service | center-service |

Règle : **seuls** les services de ce tableau joignent Kafka (CE-1, CE-5, SE-3). Kafka n'a aucune authentification (voir CE-1) : la NetworkPolicy est donc la seule barrière.

## 7. Infrastructure

| De | Vers | Port | Remarque |
| --- | --- | --- | --- |
| Tous les services Java | config-server | 8888 | Configuration au démarrage (KK-9) |
| Tous les services Java | eureka-server | 8761 | Enregistrement et découverte (KK-8) |
| api-gateway | Redis | 6379 | Limitation de débit, ACL `gateway` |
| Chaque service | PostgreSQL | 5432 | Sa base seulement (compte unique, voir CE-8) |
| notification-service | SMTP externe (Gmail) | 587 | Sortie vers Internet, une seule destination |
| Prometheus | tous les services | leur port | `/actuator/prometheus` (SE-8) |
| Tous | DNS du cluster | 53 | Obligatoire avec un refus par défaut |

## 8. À confirmer avec le chart Helm (SCRUM-107)

- Nom du namespace, étiquettes des pods (`app.kubernetes.io/name`), nom des services Kubernetes.
- Si PostgreSQL, Kafka et Redis sont dans le même namespace ou à part.
- Prometheus et Grafana : même namespace ou namespace de supervision.
- Les adresses IP de sortie vers Gmail (restreindre à `smtp.gmail.com`, si le plugin réseau le permet).
- Test attendu : un pod `curl` sans autorisation doit échouer sur chaque route de la gateway, Kafka, Eureka, le donor-service `/contact` et PostgreSQL ; le test passe quand tous ces appels sont refusés.
