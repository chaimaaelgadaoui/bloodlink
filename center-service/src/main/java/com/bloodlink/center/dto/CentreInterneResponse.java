package com.bloodlink.center.dto;

import com.bloodlink.center.entity.Centre;

/** Fiche d'un centre renvoyee a l'auth-service pour l'administrateur [SCRUM-251]. */
public record CentreInterneResponse(Long utilisateurId, String nom, String adresse, String ville,
                                    double latitude, double longitude, String telephone) {

    public static CentreInterneResponse depuis(Centre c) {
        return new CentreInterneResponse(c.getUtilisateurId(), c.getNom(), c.getAdresse(), c.getVille(),
                c.getLatitude(), c.getLongitude(), c.getTelephone());
    }
}
