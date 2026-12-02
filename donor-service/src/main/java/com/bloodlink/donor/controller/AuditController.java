package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.AuditPageResponse;
import com.bloodlink.donor.service.AuditService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * Consultation du journal d'audit par l'administrateur [SCRUM-109] : qui a consulte quelles donnees donneur.
 * Lecture seule : aucune route pour ecrire ou supprimer une ligne.
 * Double protection : la gateway refuse deja tout role autre qu'ADMIN sur /api/admin/**, et le service le reverifie.
 */
@RestController
@RequestMapping("/api/admin/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * GET /api/admin/audit/donneurs?donneurId=17&acteurId=5&depuis=2026-12-01T00:00:00&jusqua=...&page=0&taille=20
     * Tous les filtres sont facultatifs ; resultat pagine, le plus recent d'abord : 200, ou 401 / 403.
     */
    @GetMapping("/donneurs")
    public AuditPageResponse consulter(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestParam(required = false) Long donneurId,
            @RequestParam(required = false) Long acteurId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime depuis,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime jusqua,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        auditService.verifierAdmin(userId, role);
        return auditService.consulter(donneurId, acteurId, depuis, jusqua, page, taille);
    }
}
