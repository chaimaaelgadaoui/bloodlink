package com.bloodlink.donor.dto;

/**
 * Donneur proche d'un point (donnees minimales pour la carte du centre : ni email, ni date de naissance, ni poids).
 * Utilise par le center-service [SCRUM-248].
 */
public record DonneurProcheResponse(
        Long id,
        String nom,
        String telephone,
        String groupeSanguin,
        double latitude,
        double longitude,
        String statutEligibilite,
        double distanceKm) {
}
