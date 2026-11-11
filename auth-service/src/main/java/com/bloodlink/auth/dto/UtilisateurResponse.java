package com.bloodlink.auth.dto;

import com.bloodlink.auth.entity.Role;

/** Reponse de /register : jamais de mot de passe dedans. */
public record UtilisateurResponse(
        Long id,
        String nom,
        String email,
        Role role
) {
}