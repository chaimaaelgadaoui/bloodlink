package com.bloodlink.notification.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Evenement du topic donneurs-trouves (voir docs/kafka-events.md), publie par le matching-service.
 * Copie locale : les services ne partagent pas de module. Un champ ajoute plus tard est ignore.
 * donneurId = id du COMPTE (X-User-Id) : le matching recoit cet id de GET /api/donors du donor-service.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DonneursTrouvesEvent(
        String eventId,
        Long demandeId,
        String groupeSanguin,
        List<DonneurTrouve> donneurs,
        LocalDateTime dateMatching) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DonneurTrouve(Long donneurId, Double distanceKm) {
    }
}
