# Diagramme de classes

Chaque microservice a sa propre base PostgreSQL : les liens entre services (flèches pointillées) se font par identifiant (donneurId, centreId, demandeId...), sans clé étrangère.

```mermaid
classDiagram
    direction LR

    class Donneur {
        Long id
        String nom
        String email
        String telephone
        String groupeSanguin
        Date dateNaissance
        double poids
        double latitude
        double longitude
        Date dateDernierDon
        String statutEligibilite
    }
    class DocumentDonneur {
        Long id
        Long donneurId
        String type
        String nomFichier
        String urlFichierChiffre
        Date dateUpload
    }
    class Centre {
        Long id
        String nom
        String adresse
        double latitude
        double longitude
        String telephone
    }
    class StockSang {
        Long id
        Long centreId
        String groupeSanguin
        int quantitePoches
        int seuilAlerte
        Date dateMAJ
    }
    class DemandeDon {
        Long id
        Long centreId
        String groupeSanguinDemande
        int quantiteNecessaire
        String urgence
        String statut
        Date dateCreation
        Date dateExpiration
    }
    class Don {
        Long id
        Long donneurId
        Long centreId
        Long demandeId
        int quantite
        Date datePrelevement
        StatutDon statut
    }
    class StatutDon {
        <<enumeration>>
        PLANIFIE
        VALIDE
        ANNULE
    }
    class PointsDonneur {
        Long id
        Long donneurId
        int pointsActuels
        String niveau
        int nombreDonsTotal
    }
    class Recompense {
        Long id
        String nom
        String description
        int coutPoints
        String type
        Long partenaireId
        int stockDisponible
    }
    class Partenaire {
        Long id
        String nom
        String type
        String adresse
    }
    class EchangeRecompense {
        Long id
        Long donneurId
        Long recompenseId
        Date dateEchange
        String statut
        String codeUtilisation
    }
    class Notification {
        Long id
        Long donneurId
        Long demandeId
        String canal
        Date dateEnvoi
        String statut
    }

    Donneur "1" --> "*" DocumentDonneur : possède
    Centre "1" --> "*" StockSang : gère
    Centre "1" --> "*" DemandeDon : crée
    DemandeDon "1" --> "*" Don : donne lieu à
    Don --> StatutDon
    Partenaire "1" --> "*" Recompense : propose
    Recompense "1" --> "*" EchangeRecompense : échangée
    Donneur "1" ..> "*" Don : effectue
    Donneur "1" ..> "1" PointsDonneur : cumule
    Donneur "1" ..> "*" EchangeRecompense : réalise
    Donneur "1" ..> "*" Notification : reçoit
    DemandeDon "1" ..> "*" Notification : déclenche
```