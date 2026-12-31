package com.bloodlink.center.controller;

import java.util.List;

import com.bloodlink.center.dto.DonMensuelResponse;
import com.bloodlink.center.service.StatistiqueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Statistiques du centre connecte. Identite fournie par la gateway (X-User-Id, X-User-Role). */
@Tag(name = "Statistiques", description = "Dons comptabilises par mois pour le centre connecte")
@RestController
@RequestMapping("/api/centers/me/stats")
public class StatistiqueController {

    private final StatistiqueService statistiqueService;

    public StatistiqueController(StatistiqueService statistiqueService) {
        this.statistiqueService = statistiqueService;
    }

    @Operation(summary = "Dons par mois sur les 6 derniers mois (role CENTRE)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @io.swagger.v3.oas.annotations.media.Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @io.swagger.v3.oas.annotations.media.Content)
    @ApiResponse(responseCode = "404", description = "Aucune fiche centre", content = @io.swagger.v3.oas.annotations.media.Content)
    @GetMapping("/dons-mensuels")
    public List<DonMensuelResponse> donsMensuels(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role) {
        return statistiqueService.donsMensuels(userId, role);
    }
}
