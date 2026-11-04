package com.bloodlink.request.dto;

import com.bloodlink.request.entity.ReponseDonneur;
import com.bloodlink.request.enums.TypeReponse;

import java.time.LocalDateTime;

public record ReponseDonneurResponse(
        Long id,
        Long demandeId,
        Long donneurId,
        TypeReponse reponse,
        LocalDateTime dateReponse,
        Long donId
) {
    public static ReponseDonneurResponse from(ReponseDonneur r, Long donId) {
        return new ReponseDonneurResponse(r.getId(), r.getDemande().getId(), r.getDonneurId(),
                r.getReponse(), r.getDateReponse(), donId);
    }
}