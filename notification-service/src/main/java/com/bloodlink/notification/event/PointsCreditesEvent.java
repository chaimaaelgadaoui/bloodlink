package com.bloodlink.notification.event;

import java.time.LocalDateTime;

/**
 * Evenement du topic points-credites (docs/kafka-events.md), publie par le loyalty-service apres le credit des
 * points d'un don valide [SCRUM-83]. Copie locale : les services ne partagent pas de module.
 * donneurId = id du PROFIL donneur (Donneur.id du donor-service). Niveaux : BRONZE, ARGENT ou OR.
 */
public record PointsCreditesEvent(
        String eventId,
        Long donId,
        Long demandeId,
        Long donneurId,
        int pointsGagnes,
        int pointsActuels,
        int pointsCumules,
        String niveau,
        String niveauPrecedent,
        boolean niveauChange,
        LocalDateTime dateCredit) {
}
