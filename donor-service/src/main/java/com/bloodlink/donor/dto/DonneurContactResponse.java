package com.bloodlink.donor.dto;

import com.bloodlink.donor.entity.Donneur;

/**
 * Coordonnees d'un donneur pour les autres services (endpoint INTERNE /internal/donors/.../contact).
 * Minimisation des donnees (RGPD) : seulement ce qui sert a le prevenir et a enregistrer son don,
 * ni date de naissance, ni poids, ni position.
 * - donneurId     : id du PROFIL (Donneur.id) ;
 * - utilisateurId : id du COMPTE (auth-service, X-User-Id), la regle commune de BloodLink ;
 * - groupeSanguin : groupe du DONNEUR (pas celui de la demande).
 */
public record DonneurContactResponse(
        Long donneurId,
        Long utilisateurId,
        String nom,
        String email,
        String telephone,
        String groupeSanguin) {

    public static DonneurContactResponse depuis(Donneur donneur) {
        return new DonneurContactResponse(donneur.getId(), donneur.getUtilisateurId(), donneur.getNom(),
                donneur.getEmail(), donneur.getTelephone(), donneur.getGroupeSanguin());
    }
}
