package com.bloodlink.loyalty.event;

import java.time.LocalDateTime;

/**
 * Evenement du topic don-valide (docs/kafka-events.md), publie par le request-service.
 * Copie locale : les services ne partagent pas de module.
 * Dans le message recu, donneurId = id du COMPTE d'authentification ; DonValideConsumer le convertit en id du PROFIL
 * donneur (Donneur.id du donor-service) avant de crediter les points.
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
