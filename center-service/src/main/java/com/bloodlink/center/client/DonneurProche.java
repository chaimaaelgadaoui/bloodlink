package com.bloodlink.center.client;

/** Donneur proche, tel que renvoye par le donor-service (/internal/donors/nearby) [SCRUM-248]. */
public record DonneurProche(
        Long id,
        String nom,
        String telephone,
        String groupeSanguin,
        double latitude,
        double longitude,
        String statutEligibilite,
        double distanceKm) {
}
