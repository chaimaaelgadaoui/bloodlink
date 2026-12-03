\# Modèle de menaces de BloodLink \[SCRUM-252]



> Statut : \*\*version de travail\*\*. Étape 1 sur 6 réalisée (schéma des flux de données).

> Les étapes suivantes (analyse STRIDE, registre des risques) seront ajoutées après l'atelier d'équipe.



\## 1. Objectif



Identifier les menaces qui pèsent sur BloodLink avant de choisir les mesures de sécurité,

afin que chaque contrôle du projet réponde à un risque identifié (phase « Plan » du cycle DevSecOps).



Le modèle porte sur BloodLink \*\*tel qu'il sera déployé à la fin du projet\*\* : cluster K3s sur

une VM Azure, accessible en HTTPS, déployé par la CI/CD.



\## 2. Schéma des flux de données



Légende :



\- ovale : entité externe (personne ou système hors de notre contrôle) ;

\- rectangle : processus (code qui traite des données) ;

\- cylindre ou hexagone : stockage ;

\- flèche numérotée : flux de données ;

\- cadre : frontière de confiance (le niveau de confiance change quand on la franchit).



```mermaid

flowchart LR

&#x20; donneur(\[Donneur])

&#x20; centre(\[Centre de transfusion])

&#x20; admin(\[Administrateur])

&#x20; dev(\[Équipe de développement])

&#x20; gmail(\[Gmail SMTP])

&#x20; github(\[GitHub : dépôt, Actions, GHCR])



&#x20; subgraph TB1\["Frontière 1 : Internet → Azure (NSG : ports 80 et 443 seulement)"]

&#x20;   subgraph TB2\["Frontière 2 : entrée du cluster K3s"]

&#x20;     traefik\[Traefik HTTPS]

&#x20;     front\[Frontend Idammen]

&#x20;     gw\[API Gateway : vérifie le JWT]

&#x20;     k8sapi\[API Kubernetes]

&#x20;     runner\[Runner de déploiement]

&#x20;     monitor\[Prometheus, Loki, Falco]

&#x20;     subgraph INFRA\["Services d'infrastructure"]

&#x20;       eureka\[eureka-server]

&#x20;       config\[config-server]

&#x20;     end

&#x20;     subgraph TB3\["Frontière 3 : services métier (confiance dans les en-têtes X-User-\*)"]

&#x20;       auth\[auth-service : comptes, JWT, TOTP]

&#x20;       donor\[donor-service]

&#x20;       req\[request-service]

&#x20;       match\[matching-service]

&#x20;       center\[center-service]

&#x20;       loyal\[loyalty-service]

&#x20;       notif\[notification-service]

&#x20;     end

&#x20;     subgraph TB4\["Frontière 4 : stockages"]

&#x20;       pg\[(PostgreSQL partagé : auth, donor, request, matching)]

&#x20;       pgc\[(PostgreSQL center)]

&#x20;       pgl\[(PostgreSQL loyalty)]

&#x20;       pgn\[(PostgreSQL notification)]

&#x20;       kafka{{Kafka : événements métier}}

&#x20;       redis\[(Redis : rate limiting)]

&#x20;     end

&#x20;   end

&#x20;   blob\[(Stockage Blob : sauvegardes chiffrées)]

&#x20; end



&#x20; donneur -- "F1 identifiants, OTP, données de santé" --> traefik

&#x20; centre -- "F2 identifiants, demandes, dons" --> traefik

&#x20; admin -- "F3 gestion des comptes centres" --> traefik

&#x20; traefik --> front

&#x20; traefik -- "F4 requêtes API + JWT" --> gw

&#x20; gw -- "F5 requêtes + X-User-Id/Role" --> TB3

&#x20; gw -- "F6 compteurs par IP" --> redis

&#x20; TB3 -- "F7 événements publiés" --> kafka

&#x20; kafka -- "F8 événements consommés" --> TB3

&#x20; match -- "F9 recherche de donneurs" --> donor

&#x20; req -- "F10 position du centre" --> center

&#x20; auth \& req \& match --> pg

&#x20; donor -- "F12 profils, documents, journal d'audit" --> pg

&#x20; center --> pgc

&#x20; loyal --> pgl

&#x20; notif --> pgn

&#x20; auth \& notif -- "F11 codes OTP, alertes" --> gmail

&#x20; TB4 -- "F13 sauvegardes" --> blob

&#x20; dev -- "F14 code, PR" --> github

&#x20; runner -- "F15 récupère les déploiements (sortant)" --> github

&#x20; github -- "F16 images signées" --> runner

&#x20; TB3 -. "F17 métriques, logs" .-> monitor

&#x20; runner -- "F18 déploiement Helm" --> k8sapi

&#x20; TB3 -. "F19 enregistrement, configuration" .-> INFRA

```



\## 3. Frontières de confiance



| Frontière | Ce qui la traverse | Pourquoi la confiance change |

| --- | --- | --- |

| 1. Internet → Azure | Tout le trafic des utilisateurs | Internet n'est pas maîtrisé : n'importe qui peut envoyer n'importe quoi |

| 2. Entrée du cluster | Requêtes HTTPS vers Traefik | Au-delà, le trafic est déchiffré et circule dans le réseau interne |

| 3. Gateway → services métier | Requêtes avec l'identité dans `X-User-Id` / `X-User-Role` | Les services font confiance à ces en-têtes sans revérifier le JWT (sauf request-service) |

| 4. Services → stockages | Requêtes SQL, messages Kafka, compteurs Redis | Les stockages contiennent les données sensibles ; un accès direct contourne la logique métier |



Le flux F13 (sauvegardes) et les flux F14 à F16 (chaîne CI/CD) franchissent aussi la frontière 1,

dans l'autre sens : ce sont des flux sortants vers des services externes.



\## 4. Flux qui franchissent une frontière



| Flux | Frontière | Données | Protection prévue | Ticket |

| --- | --- | --- | --- | --- |

| F1, F2, F3 | 1 et 2 | Mots de passe, OTP, JWT, données de santé | HTTPS, 2FA TOTP, rate limiting, NSG | SCRUM-261, SCRUM-104 |

| F4 | 2 | JWT | Vérification de la signature, CORS | SCRUM-61 (fait) |

| F5 | 3 | Identité dans les en-têtes `X-User-\*` | Suppression des en-têtes envoyés par le client (à vérifier), NetworkPolicy | SCRUM-261 |

| F6 | 4 | Adresses IP, compteurs | Redis non exposé, ACL, mot de passe | SCRUM-104 |

| F7, F8 | 4 | Événements métier | NetworkPolicy ; \*\*pas de chiffrement ni d'authentification Kafka\*\* | À traiter en atelier |

| F9, F10 | 3 | Données de donneurs, position du centre | NetworkPolicy ; \*\*pas d'authentification entre services\*\* | À traiter en atelier |

| F12 | 4 | Données de santé et journal d'audit des accès | Chiffrement AES des champs sensibles ; journal en ajout seul | SCRUM-102, SCRUM-109 |

| F11 | 1 | Codes OTP, adresses e-mail | TLS vers Gmail, mot de passe d'application en secret | SCRUM-103 |

| F13 | 1 | Copies complètes des bases | Chiffrement avant envoi, accès privé | SCRUM-266 |

| F14, F15, F16 | 1 | Code source, images | Security gates de la CI, signature Cosign, runner sortant | SCRUM-254, SCRUM-260, SCRUM-262 |

| F18 | 2 | Manifestes de déploiement | Droits du runner limités aux namespaces de l'application | SCRUM-262 |

| F19 | 3 | Configuration des services, annuaire | NetworkPolicy ; décision sur Eureka et config-server | SCRUM-107 |



\## 5. Topics Kafka (détail des flux F7 et F8)



| Topic | Publié par | Consommé par | Contenu |

| --- | --- | --- | --- |

| `demande-creee` | request-service | matching-service | Nouvelle demande urgente (groupe, quantité, position) |

| `donneurs-trouves` | matching-service | request-service, notification-service | Donneurs compatibles trouvés pour une demande |

| `don-valide` | request-service | center-service, donor-service, loyalty-service | Don validé par le centre |

| `points-credites` | loyalty-service | notification-service | Points de fidélité crédités au donneur |



Le journal d'audit (SCRUM-109) ne passe pas par Kafka : le donor-service enregistre lui-même

chaque accès aux données d'un donneur (aspect `AuditAccesAspect`) dans sa base, et l'expose par

`AuditController` (flux F12).



\## 6. Prochaines étapes



\- \[x] 1. Schéma des flux de données (version de travail, à relire par chaque membre)

\- \[ ] 2. Atelier STRIDE : menaces par élément du schéma

\- \[ ] 3. Registre des risques

\- \[ ] 4. Exigences de sécurité (`docs/exigences-securite.md`)

\- \[ ] 5. Note sur les données de santé et la loi 09-08

\- \[ ] 6. Relecture par les 4 membres

