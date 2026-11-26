package com.bloodlink.donor.dto;

import com.bloodlink.donor.entity.Donneur;

import java.time.LocalDate;

/**
 * Profil reduit envoye au matching-service [SCRUM-244].
 * Seulement ce qui sert a la compatibilite et a la distance : ni nom, ni email, ni telephone.
 */
public record DonneurRechercheResponse(
        Long id,
        String groupeSanguin,
        Double latitude,
        Double longitude,
        LocalDate dateDernierDon,
        String statutEligibilite,
        LocalDate dateNaissance,
        Double poids
) {

    /** id = identifiant du COMPTE (auth-service), le meme que X-User-Id dans tous les services. */
    public static DonneurRechercheResponse depuis(Donneur donneur) {
        return new DonneurRechercheResponse(
                donneur.getUtilisateurId(),
                donneur.getGroupeSanguin(),
                donneur.getLatitude(),
                donneur.getLongitude(),
                donneur.getDateDernierDon(),
                donneur.getStatutEligibilite(),
                donneur.getDateNaissance(),
                donneur.getPoids());
    }
}