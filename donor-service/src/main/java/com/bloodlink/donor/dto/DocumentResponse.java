package com.bloodlink.donor.dto;

import com.bloodlink.donor.entity.DocumentDonneur;

import java.time.LocalDateTime;

/** Ce que le front recoit pour un document (jamais le chemin ni le nom de stockage) [SCRUM-74]. */
public record DocumentResponse(
        Long id,
        String nomOriginal,
        String typeMime,
        Long taille,
        LocalDateTime dateDepot) {

    public static DocumentResponse from(DocumentDonneur d) {
        return new DocumentResponse(d.getId(), d.getNomOriginal(), d.getTypeMime(),
                d.getTaille(), d.getDateDepot());
    }
}