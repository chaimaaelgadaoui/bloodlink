# Diagramme d'architecture microservices

```mermaid
flowchart TB
    FE["Frontend React (Idammen)<br/>:5173"]
    GW["api-gateway :8080<br/>JWT, CORS, rate limiting"]

    subgraph infra["Infrastructure"]
        CFG["config-server :8888"]
        EUR["eureka-server :8761"]
    end

    subgraph services["Microservices Spring Boot"]
        DON["donor-service :8081"]
        REQ["request-service :8082"]
        MAT["matching-service :8083"]
        CEN["center-service :8084"]
        NOT["notification-service :8085"]
        LOY["loyalty-service :8086"]
    end

    KAFKA{{"Kafka<br/>demande-creee / donneurs-trouves / don-valide"}}
    DB[("PostgreSQL<br/>une base par service")]

    FE --> GW
    GW --> DON
    GW --> REQ
    GW --> CEN
    GW --> LOY

    REQ -->|DemandeCreee| KAFKA
    KAFKA --> MAT
    MAT -->|appel Feign| DON
    MAT -->|DonneursTrouves| KAFKA
    KAFKA --> NOT
    REQ -->|DonValide| KAFKA
    KAFKA --> DON
    KAFKA --> CEN
    KAFKA --> LOY

    services -.->|enregistrement| EUR
    services -.->|configuration| CFG
    services --> DB
```