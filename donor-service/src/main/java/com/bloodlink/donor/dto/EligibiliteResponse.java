package com.bloodlink.donor.dto;

import com.bloodlink.donor.service.EligibiliteCalculateur;

import java.time.LocalDate;
import java.util.List;

/**
 * Reponse de GET /api/donors/me/eligibility [SCRUM-72].
 * eligible + dateEligibilite = ce qu'attend le front (interface Eligibility, models.ts).
 */
public record EligibiliteResponse(
        boolean eligible,
        String statut,
        LocalDate dateEligibilite,
        List<String> raisons
) {
    public static EligibiliteResponse from(EligibiliteCalculateur.Resultat r) {
        return new EligibiliteResponse(r.eligible(), r.statut(), r.dateEligibilite(), r.raisons());
    }
}