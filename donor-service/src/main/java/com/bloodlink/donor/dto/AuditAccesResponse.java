package com.bloodlink.donor.dto;

import com.bloodlink.donor.entity.AuditAccesDonneur;

import java.time.LocalDateTime;

/** Une ligne du journal d'audit : qui a fait quoi sur quel donneur, et quand [SCRUM-109]. */
public record AuditAccesResponse(
        Long id,
        Long acteurId,
        String acteurRole,
        String action,
        Long donneurId,
        LocalDateTime dateAcces) {

    public static AuditAccesResponse from(AuditAccesDonneur a) {
        return new AuditAccesResponse(a.getId(), a.getActeurId(), a.getActeurRole(),
                a.getAction(), a.getDonneurId(), a.getDateAcces());
    }
}
