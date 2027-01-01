# Événements Kafka - BloodLink

Broker : `localhost:9092` (PC) / `kafka:29092` (Docker) - Interface : http://localhost:8090
Format : JSON - Clé du message : `demandeId` - 3 partitions, réplication 1 (dev)

| Topic | Producteur | Consommateurs | Quand |
|---|---|---|---|
| `demande-creee` | request-service | matching-service | Un centre crée une demande urgente |
| `donneurs-trouves` | matching-service | notification-service, request-service | Donneurs compatibles et proches trouvés |
| `don-valide` | request-service | center-service, loyalty-service | Le centre valide un don |
| `points-credites` | loyalty-service | notification-service | Les points d'un don valide viennent d'être crédités |
| `centre-statut` | auth-service | center-service | L'administrateur désactive ou réactive le compte d'un centre |

## demande-creee
```json
{"eventId":"uuid","demandeId":42,"centreId":3,"groupeSanguin":"O_NEGATIF","quantiteRequise":5,"niveauUrgence":"CRITIQUE","latitude":33.5731,"longitude":-7.5898,"dateCreation":"2026-10-14T10:15:00"}
```
- groupeSanguin : A_POSITIF, A_NEGATIF, B_POSITIF, B_NEGATIF, AB_POSITIF, AB_NEGATIF, O_POSITIF, O_NEGATIF
- niveauUrgence : NORMAL, ELEVE, CRITIQUE

## donneurs-trouves
```json
{"eventId":"uuid","demandeId":42,"groupeSanguin":"O_NEGATIF","donneurs":[{"donneurId":17,"distanceKm":2.4},{"donneurId":25,"distanceKm":5.1}],"dateMatching":"2026-10-14T10:15:03"}
```
- `donneurId` : id du **compte** du donneur (X-User-Id), le même que dans `don-valide` et dans les réponses des donneurs. Le matching le reçoit de `GET /api/donors` (champ `id` = compte).
- notification-service : coordonnées du donneur par `GET /internal/donors/by-user/{donneurId}/contact`.
- Un champ ajouté plus tard est ignoré par les consommateurs (`@JsonIgnoreProperties(ignoreUnknown = true)`).

## don-valide
```json
{"eventId":"uuid","donId":108,"demandeId":42,"donneurId":17,"centreId":3,"groupeSanguin":"O_NEGATIF","quantite":1,"dateDon":"2026-10-14T15:40:00"}
```
- center-service : augmente le stock ; loyalty-service : crédite des points au donneur.
- `centreId` et `donneurId` sont les identifiants des **comptes** (X-User-Id). center-service retrouve la fiche centre par `utilisateurId` ; loyalty-service convertit le compte en profil donneur via le donor-service.
- Si le donor-service ou la base de loyalty-service ne répond pas, loyalty-service retente le message (1 s, 2 s, 4 s … jusqu'à 60 s, pendant 30 min au plus). Ensuite le message est copié tel quel dans `don-valide.DLT` pour être rejoué : aucun don n'est perdu. Le crédit est idempotent par `donId`.

## points-credites
```json
{"eventId":"uuid","donId":108,"demandeId":42,"donneurId":17,"pointsGagnes":100,"pointsActuels":500,"pointsCumules":500,"niveau":"ARGENT","niveauPrecedent":"BRONZE","niveauChange":true,"dateCredit":"2026-10-14T15:40:05"}
```
- Publié par loyalty-service **après** le crédit des points d'un `don-valide` ; clé du message : `donneurId`.
- `donneurId` : id du profil donneur. `pointsActuels` : solde dépensable ; `pointsCumules` : total gagné (détermine le niveau).
- `niveau` / `niveauPrecedent` : BRONZE, ARGENT, OR ; `niveauChange` vaut `true` si le niveau vient de changer.
- notification-service : envoie au donneur un email de confirmation avec les points gagnés. Un seul email par `donId` (publication « au moins une fois »).
- notification-service : coordonnées du donneur par `GET /internal/donors/{donneurId}/contact` (id du **profil**).
- Aucune donnée personnelle dans l'événement (ni nom, ni email, ni téléphone).

## centre-statut
```json
{"eventId":"uuid","utilisateurId":3,"actif":false,"dateChangement":"2026-12-16T10:00:00Z"}
```
- Publié par auth-service quand l'administrateur désactive (`actif: false`) ou réactive (`actif: true`) le compte d'un centre ; clé du message : `utilisateurId`.
- `utilisateurId` : id du **compte** du centre (X-User-Id). `dateChangement` : instant UTC du changement.
- center-service met à jour la fiche (`Centre.actif`) : un centre désactivé n'apparaît plus dans `/api/public/reserves`. Un événement plus ancien que le dernier appliqué est ignoré.
- Un événement reçu **avant la création de la fiche centre** est ignoré (avertissement dans le journal) : il n'est pas gardé pour plus tard. La fiche reste alors active jusqu'au changement de statut suivant. En pratique, l'auth-service crée la fiche (`/internal/centres`) en même temps que le compte et annule le compte si la création échoue : la fiche existe donc avant toute désactivation.

## Règles
- `eventId` (UUID) pour ne pas traiter deux fois un message.
- Dates ISO-8601.
- `group-id` du consommateur = nom du service.

## Identifiants d'un donneur

Un donneur a deux numéros : celui de son **compte** (auth-service, en-tête `X-User-Id`) et celui de son **profil** (`Donneur.id` du donor-service). La règle de BloodLink est l'id du **compte**.

| Événement / route | Identifiant |
|---|---|
| `donneurs-trouves` (`donneurId`) | compte |
| `don-valide` (`donneurId`) | compte |
| `points-credites` (`donneurId`) | profil (le loyalty-service convertit le compte) |
| `GET /internal/donors/by-user/{utilisateurId}/contact` | compte |
| `GET /internal/donors/{donneurId}/contact` | profil |
| `GET /internal/donors/nearby` | `id` = profil, `utilisateurId` = compte |

Les routes `/contact` renvoient seulement `donneurId`, `utilisateurId`, `nom`, `email`, `telephone` et `groupeSanguin` (minimisation des données). Elles ne sont jamais routées par la gateway, refusent un appel qui porte les en-têtes d'un utilisateur (403), et chaque lecture est tracée dans le journal d'audit du donor-service.
