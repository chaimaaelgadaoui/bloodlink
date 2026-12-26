package com.bloodlink.center.event;

import java.time.Instant;

/**
 * Evenement du topic centre-statut (docs/kafka-events.md), publie par auth-service quand l'administrateur
 * desactive ou reactive le compte d'un centre. utilisateurId = id du COMPTE du centre (X-User-Id).
 */
public record CentreStatutEvent(
        String eventId,
        Long utilisateurId,
        Boolean actif,
        Instant dateChangement) {
}
