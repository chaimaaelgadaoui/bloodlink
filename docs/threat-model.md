# Modèle de menaces de BloodLink [SCRUM-252]

> Statut : **version de travail**. Étapes 1, 4 et 5 réalisées (schéma des flux, exigences de sécurité,
> note sur la loi 09-08). L'analyse STRIDE et le registre des risques suivront dans une PR séparée.

## 1. Objectif

Identifier les menaces qui pèsent sur BloodLink avant de choisir les mesures de sécurité,
afin que chaque contrôle du projet réponde à un risque identifié (phase « Plan » du cycle DevSecOps).

Le modèle porte sur BloodLink **tel qu'il sera déployé à la fin du projet** : cluster K3s sur
une VM Azure, accessible en HTTPS, déployé par la CI/CD.

## 2. Schéma des flux de données

Légende :

- ovale : entité externe (personne ou système hors de notre contrôle) ;
- rectangle : processus (code qui traite des données) ;
- cylindre ou hexagone : stockage ;
- flèche numérotée : flux de données ;
- cadre : frontière de confiance (le niveau de confiance change quand on la franchit).

```mermaid
flowchart LR
  donneur([Donneur])
  centre([Centre de transfusion])
  admin([Administrateur])
  dev([Équipe de développement])
  gmail([Gmail SMTP])
  github([GitHub : dépôt, Actions, GHCR])

  subgraph TB1["Frontière 1 : Internet → Azure (NSG : ports 80 et 443 seulement)"]
    subgraph TB2["Frontière 2 : entrée du cluster K3s"]
      traefik[Traefik HTTPS]
      front[Frontend Idammen]
      gw[API Gateway : vérifie le JWT]
      k8sapi[API Kubernetes]
      runner[Runner de déploiement]
      monitor[Prometheus, Loki, Falco]
      subgraph INFRA["Services d'infrastructure"]
        eureka[eureka-server]
        config[config-server]
      end
      subgraph TB3["Frontière 3 : services métier (confiance dans les en-têtes X-User-*)"]
        auth[auth-service : comptes, JWT, TOTP]
        donor[donor-service]
        req[request-service]
        match[matching-service]
        center[center-service]
        loyal[loyalty-service]
        notif[notification-service]
      end
      subgraph TB4["Frontière 4 : stockages"]
        pg[(PostgreSQL partagé : auth, donor, request, matching)]
        pgc[(PostgreSQL center)]
        pgl[(PostgreSQL loyalty)]
        pgn[(PostgreSQL notification)]
        kafka{{Kafka : événements métier}}
        redis[(Redis : rate limiting)]
      end
    end
    blob[(Stockage Blob : sauvegardes chiffrées)]
  end

  donneur -- "F1 identifiants, OTP, données de santé" --> traefik
  centre -- "F2 identifiants, demandes, dons" --> traefik
  admin -- "F3 gestion des comptes centres" --> traefik
  traefik --> front
  traefik -- "F4 requêtes API + JWT" --> gw
  gw -- "F5 requêtes + X-User-Id/Role" --> TB3
  gw -- "F6 compteurs par IP" --> redis
  TB3 -- "F7 événements publiés" --> kafka
  kafka -- "F8 événements consommés" --> TB3
  match -- "F9 recherche de donneurs" --> donor
  req -- "F10 position du centre" --> center
  auth & req & match --> pg
  donor -- "F12 profils, documents, journal d'audit" --> pg
  center & loyal & notif -- "F20 données du donneur" --> donor
  auth -- "F21 fiche du centre (/internal/centres)" --> center
  center --> pgc
  loyal --> pgl
  notif --> pgn
  auth & notif -- "F11 codes OTP, alertes (groupe sanguin)" --> gmail
  TB4 -- "F13 sauvegardes" --> blob
  dev -- "F14 code, PR" --> github
  runner -- "F15 récupère les déploiements (sortant)" --> github
  github -- "F16 images signées" --> runner
  TB3 -. "F17 métriques, logs" .-> monitor
  runner -- "F18 déploiement Helm" --> k8sapi
  TB3 -. "F19 enregistrement, configuration" .-> INFRA
```

## 3. Frontières de confiance

| Frontière | Ce qui la traverse | Pourquoi la confiance change |
| --- | --- | --- |
| 1. Internet → Azure | Tout le trafic des utilisateurs | Internet n'est pas maîtrisé : n'importe qui peut envoyer n'importe quoi |
| 2. Entrée du cluster | Requêtes HTTPS vers Traefik | Au-delà, le trafic est déchiffré et circule dans le réseau interne |
| 3. Gateway → services métier | Requêtes avec l'identité dans `X-User-Id` / `X-User-Role` | Les services font confiance à ces en-têtes sans revérifier le JWT (sauf request-service) |
| 4. Services → stockages | Requêtes SQL, messages Kafka, compteurs Redis | Les stockages contiennent les données sensibles ; un accès direct contourne la logique métier |

Le flux F13 (sauvegardes) et les flux F14 à F16 (chaîne CI/CD) franchissent aussi la frontière 1,
dans l'autre sens : ce sont des flux sortants vers des services externes.

## 4. Flux qui franchissent une frontière

| Flux | Frontière | Données | Protection prévue | Ticket |
| --- | --- | --- | --- | --- |
| F1, F2, F3 | 1 et 2 | Mots de passe, OTP, JWT, données de santé | HTTPS, 2FA TOTP, rate limiting, NSG | SCRUM-261, SCRUM-104 |
| F4 | 2 | JWT | Vérification de la signature, CORS | SCRUM-61 (fait) |
| F5 | 3 | Identité dans les en-têtes `X-User-*` | Suppression des en-têtes envoyés par le client (à vérifier), NetworkPolicy | SCRUM-261 |
| F6 | 4 | Adresses IP, compteurs | Redis non exposé, ACL, mot de passe | SCRUM-104 |
| F7, F8 | 4 | Événements métier | NetworkPolicy ; **pas de chiffrement ni d'authentification Kafka** | À traiter en atelier |
| F9, F10 | 3 | Données de donneurs, position du centre | NetworkPolicy ; **pas d'authentification entre services** | À traiter en atelier |
| F12 | 4 | Données de santé et journal d'audit des accès | Chiffrement AES des champs sensibles ; journal en ajout seul garanti par l'API seulement (aucune route de modification ou de suppression), pas par la base | SCRUM-102, SCRUM-109 |
| F11 | 1 | Codes OTP, adresses e-mail ; **groupe sanguin dans les alertes d'urgence (donnée de santé)** | STARTTLS activé **mais pas exigé** (à rendre obligatoire) ; mot de passe d'application en secret | SCRUM-103 |
| F20 | 3 | Données des donneurs lues par center, loyalty et notification | NetworkPolicy ; **pas d'authentification entre services** | À traiter (registre) |
| F21 | 3 | Création de la fiche d'un centre par l'auth-service (`/internal/centres`) | NetworkPolicy ; route interne non exposée par la gateway (à vérifier) | SCRUM-251 |
| F13 | 1 | Copies complètes des bases | Chiffrement avant envoi, accès privé | SCRUM-266 |
| F14, F15, F16 | 1 | Code source, images | Security gates de la CI, signature Cosign, runner sortant | SCRUM-254, SCRUM-260, SCRUM-262 |
| F18 | 2 | Manifestes de déploiement | Droits du runner limités aux namespaces de l'application | SCRUM-262 |
| F19 | 3 | Configuration des services, annuaire | NetworkPolicy ; décision sur Eureka et config-server | SCRUM-107 |

## 5. Topics Kafka (détail des flux F7 et F8)

| Topic | Publié par | Consommé par | Contenu |
| --- | --- | --- | --- |
| `demande-creee` | request-service | matching-service | Nouvelle demande urgente (groupe, quantité, position) |
| `donneurs-trouves` | matching-service | request-service, notification-service | Donneurs compatibles trouvés pour une demande |
| `don-valide` | request-service | center-service, donor-service, loyalty-service | Don validé par le centre |
| `points-credites` | loyalty-service | notification-service | Points de fidélité crédités au donneur |

Le journal d'audit (SCRUM-109) ne passe pas par Kafka : le donor-service enregistre lui-même
les accès aux données d'un donneur (aspect `AuditAccesAspect`) dans sa base, et les expose par
`AuditController` (flux F12).

État actuel dans `main` : seules les **consultations du profil et de l'éligibilité** sont tracées.
Les documents, la recherche de donneurs et les accès refusés sont **prévus** (SCRUM-109).
Le caractère « ajout seul » est garanti par l'API (aucune route de modification ou de suppression),
pas par la base de données.

## 6. Prochaines étapes

- [x] 1. Schéma des flux de données (version de travail, à relire par chaque membre)
- [ ] 2. Atelier STRIDE : menaces par élément du schéma
- [ ] 3. Registre des risques
- [x] 4. Exigences de sécurité (`docs/exigences-securite.md`)
- [x] 5. Note sur les données de santé et la loi 09-08 (dans `docs/exigences-securite.md`)
- [ ] 6. Relecture par les 4 membres
