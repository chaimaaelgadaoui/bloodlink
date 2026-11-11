package com.bloodlink.request.dto;

import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.StatutDemande;
import com.bloodlink.request.enums.StatutDon;

import java.time.LocalDateTime;

public record DonResponse(
        Long id,
        Long demandeId,
        Long donneurId,
        Integer quantite,
        StatutDon statut,
        LocalDateTime dateDon,
        String validePar,
        LocalDateTime dateValidation,
        StatutDemande statutDemande
) {
    public static DonResponse from(Don d) {
        return new DonResponse(d.getId(), d.getDemande().getId(), d.getDonneurId(), d.getQuantite(),
                d.getStatut(), d.getDateDon(), d.getValidePar(), d.getDateValidation(),
                d.getDemande().getStatut());
    }
}