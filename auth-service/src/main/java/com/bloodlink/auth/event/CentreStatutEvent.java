package com.bloodlink.auth.event;

/**
 * Message du topic centre-statut (docs/kafka-events.md), lu par le center-service.
 * utilisateurId = id du COMPTE du centre (X-User-Id) ; dateChangement = instant UTC au format ISO-8601.
 */
public record CentreStatutEvent(String eventId, Long utilisateurId, boolean actif, String dateChangement) {
}
