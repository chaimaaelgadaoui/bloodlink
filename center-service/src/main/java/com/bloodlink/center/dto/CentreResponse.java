package com.bloodlink.center.dto;

import com.bloodlink.center.entity.Centre;

/** Fiche centre exposee par l'API (l'entite JPA et utilisateurId ne sortent pas du service). */
public record CentreResponse(
        Long id,
        String nom,
        String adresse,
        double latitude,
        double longitude,
        String telephone) {

    public static CentreResponse from(Centre centre) {
        return new CentreResponse(centre.getId(), centre.getNom(), centre.getAdresse(),
                centre.getLatitude(), centre.getLongitude(), centre.getTelephone());
    }
}
