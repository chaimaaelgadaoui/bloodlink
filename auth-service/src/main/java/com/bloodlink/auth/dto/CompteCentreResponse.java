package com.bloodlink.auth.dto;

import com.bloodlink.auth.client.CentreClient.FicheCentre;
import com.bloodlink.auth.entity.Utilisateur;

/**
 * Compte d'un centre vu par l'administrateur [SCRUM-251] : compte (auth-service) + fiche (center-service).
 * Jamais de mot de passe ni de secret 2FA. ville / adresse sont vides si la fiche n'est pas disponible.
 * emailVerifie = false tant que le centre n'a pas active son compte (choix du mot de passe).
 */
public record CompteCentreResponse(Long id, String nom, String email, String ville, String adresse,
                                   boolean actif, boolean emailVerifie) {

    public static CompteCentreResponse depuis(Utilisateur u, FicheCentre fiche) {
        return new CompteCentreResponse(u.getId(), u.getNom(), u.getEmail(),
                fiche == null ? null : fiche.ville(),
                fiche == null ? null : fiche.adresse(),
                u.isActif(), u.isEmailVerifie());
    }
}
