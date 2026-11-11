package com.bloodlink.loyalty.event;

import java.time.LocalDateTime;

/**
 * Evenement du topic don-valide (docs/kafka-events.md), publie par le request-service.
 * Copie locale : les services ne partagent pas de module.
 * donneurId = id du PROFIL donneur (Donneur.id du donor-service), pas l'id du compte d'authentification.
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
