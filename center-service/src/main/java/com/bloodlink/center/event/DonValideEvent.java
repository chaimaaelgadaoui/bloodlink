package com.bloodlink.center.event;

import java.time.LocalDateTime;

/**
 * Evenement du topic don-valide (docs/kafka-events.md), publie par le request-service.
 * Copie locale : les services ne partagent pas de module.
 * centreId = Centre.id du center-service.
 */
public record DonValideEvent(
        String eventId,
        Long donId,
        Long demandeId,
        Long donneurId,
        Long centreId,
        String groupeSanguin,
        Integer quantite,
        LocalDateTime dateDon) {
}
