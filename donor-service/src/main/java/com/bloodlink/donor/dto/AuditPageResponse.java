package com.bloodlink.donor.dto;

import java.util.List;

/** Une page du journal d'audit, la plus recente d'abord [SCRUM-109]. */
public record AuditPageResponse(
        List<AuditAccesResponse> contenu,
        int page,
        int taille,
        long total) {
}
