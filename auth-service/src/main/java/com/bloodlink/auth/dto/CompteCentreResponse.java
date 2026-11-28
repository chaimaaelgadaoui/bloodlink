package com.bloodlink.auth.dto;

import com.bloodlink.auth.entity.Utilisateur;

/** Compte d'un centre vu par l'administrateur [SCRUM-251]. Jamais de mot de passe ni de secret 2FA. */
public record CompteCentreResponse(Long id, String nom, String email, boolean actif, boolean emailVerifie) {

    public static CompteCentreResponse depuis(Utilisateur u) {
        return new CompteCentreResponse(u.getId(), u.getNom(), u.getEmail(), u.isActif(), u.isEmailVerifie());
    }
}
