# Événements Kafka - BloodLink

Broker : `localhost:9092` (PC) / `kafka:29092` (Docker) - Interface : http://localhost:8090
Format : JSON - Clé du message : `demandeId` - 3 partitions, réplication 1 (dev)

| Topic | Producteur | Consommateurs | Quand |
|---|---|---|---|
| `demande-creee` | request-service | matching-service | Un centre crée une demande urgente |
| `donneurs-trouves` | matching-service | notification-service, request-service | Donneurs compatibles et proches trouvés |
| `don-valide` | request-service | center-service, loyalty-service | Le centre valide un don |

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

## don-valide
```json
{"eventId":"uuid","donId":108,"demandeId":42,"donneurId":17,"centreId":3,"groupeSanguin":"O_NEGATIF","quantite":1,"dateDon":"2026-10-14T15:40:00"}
```
- center-service : augmente le stock ; loyalty-service : crédite des points au donneur.

## Règles
- `eventId` (UUID) pour ne pas traiter deux fois un message.
- Dates ISO-8601.
- `group-id` du consommateur = nom du service.