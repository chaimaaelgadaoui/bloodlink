package com.bloodlink.donor.dto;

import com.bloodlink.donor.entity.DonHistorique;

import java.time.LocalDateTime;

/** Un don de l'historique, au format de l'interface Don du front (models.ts) [SCRUM-73]. */
public record DonResponse(
        Long id,
        Long donneurId,
        Long centreId,
        Long demandeId,
        Integer quantite,
        LocalDateTime datePrelevement,
        String statut
) {
    public static DonResponse from(DonHistorique h) {
        return new DonResponse(
                h.getDonId(),
                h.getDonneurId(),
                h.getCentreId(),
                h.getDemandeId(),
                h.getQuantite(),
                h.getDateDon(),
                "VALIDE");
    }
}