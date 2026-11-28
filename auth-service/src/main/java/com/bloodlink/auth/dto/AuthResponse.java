package com.bloodlink.auth.dto;

import com.bloodlink.auth.entity.Role;

public record AuthResponse(
        String token,
        String type,
        Long userId,
        String email,
        Role role,
        long expiresIn,
        // Seulement a la 1re connexion (activation de l'appli) : 10 codes de secours, affiches une fois
        java.util.List<String> codesSecours
) {
}