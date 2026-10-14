# Diagramme de séquence : cycle d'une demande urgente

```mermaid
sequenceDiagram
    autonumber
    actor C as Centre
    participant GW as api-gateway
    participant REQ as request-service
    participant K as Kafka
    participant MAT as matching-service
    participant DON as donor-service
    participant NOT as notification-service
    actor D as Donneur
    participant CEN as center-service
    participant LOY as loyalty-service

    C->>GW: Créer une demande urgente (groupe, quantité, urgence, expiration)
    GW->>REQ: Transmettre (JWT validé)
    REQ->>REQ: Enregistrer la demande
    REQ-->>K: Publier DemandeCreee

    K-->>MAT: DemandeCreee
    MAT->>DON: Récupérer les donneurs (Feign, circuit breaker)
    DON-->>MAT: Liste des donneurs
    MAT->>MAT: Garder compatibles, éligibles, proches (Haversine), trier par distance
    MAT-->>K: Publier DonneursTrouves

    K-->>NOT: DonneursTrouves
    NOT->>D: Alerte ciblée (email, SMS simulé)
    NOT->>NOT: Enregistrer la notification

    D->>GW: Confirmer ma disponibilité
    GW->>REQ: Réponse CONFIRME
    REQ->>REQ: Créer le Don au statut PLANIFIE

    Note over D,C: Le donneur se présente physiquement au centre

    C->>GW: Valider le don
    GW->>REQ: Valider
    REQ->>REQ: Don passe à VALIDE (qui, quand)
    REQ-->>K: Publier DonValide

    par Mises à jour automatiques
        K-->>DON: DonValide : dateDernierDon et éligibilité recalculées
    and
        K-->>CEN: DonValide : stock +1 poche
    and
        K-->>LOY: DonValide : points crédités, niveau vérifié
    and
        K-->>NOT: DonValide : confirmation et points gagnés
    end

    NOT->>D: Notification de confirmation
```