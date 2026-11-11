package com.bloodlink.notification.event;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Evenement du topic donneurs-trouves (voir docs/kafka-events.md), publie par le matching-service.
 * Copie locale : les services ne partagent pas de module.
 */
public record DonneursTrouvesEvent(
        String eventId,
        Long demandeId,
        String groupeSanguin,
        List<DonneurTrouve> donneurs,
        LocalDateTime dateMatching) {

    public record DonneurTrouve(Long donneurId, Double distanceKm) {
    }
}
