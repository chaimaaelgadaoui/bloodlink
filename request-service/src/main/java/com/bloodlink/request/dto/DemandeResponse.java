package com.bloodlink.request.dto;

import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import com.bloodlink.request.enums.StatutDemande;

import java.time.LocalDateTime;

public record DemandeResponse(
        Long id,
        Long centreId,
        GroupeSanguin groupeSanguin,
        Integer quantiteRequise,
        NiveauUrgence niveauUrgence,
        StatutDemande statut,
        LocalDateTime dateCreation,
        LocalDateTime dateExpiration
) {
    public static DemandeResponse from(DemandeDon d) {
        return new DemandeResponse(d.getId(), d.getCentreId(), d.getGroupeSanguin(),
                d.getQuantiteRequise(), d.getNiveauUrgence(), d.getStatut(),
                d.getDateCreation(), d.getDateExpiration());
    }
}