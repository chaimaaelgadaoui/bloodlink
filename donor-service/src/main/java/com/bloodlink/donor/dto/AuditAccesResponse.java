package com.bloodlink.donor.dto;

import com.bloodlink.donor.entity.AuditAccesDonneur;

import java.time.LocalDateTime;

/** Une ligne du journal d'audit : qui a fait quoi sur quel donneur, et quand [SCRUM-109]. */
public record AuditAccesResponse(
        Long id,
        Long acteurId,
        String acteurRole,
        String action,
        String typeDonnee,
        Long donneurId,
        String adresseIp,
        String resultat,
        LocalDateTime dateAcces) {

    public static AuditAccesResponse from(AuditAccesDonneur a) {
        return new AuditAccesResponse(a.getId(), a.getActeurId(), a.getActeurRole(),
                a.getAction(), a.getTypeDonnee(), a.getDonneurId(), a.getAdresseIp(), a.getResultat(),
                a.getDateAcces());
    }

    /** Vue montree au donneur : sans l'adresse IP de la personne qui a consulte. */
    public AuditAccesResponse sansAdresseIp() {
        return new AuditAccesResponse(id, acteurId, acteurRole, action, typeDonnee, donneurId, null, resultat,
                dateAcces);
    }
}
