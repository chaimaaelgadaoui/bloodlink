package com.bloodlink.loyalty.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;

import com.bloodlink.loyalty.dto.EchangeEffectueResponse;
import com.bloodlink.loyalty.dto.EchangeRequest;
import com.bloodlink.loyalty.dto.EchangeResponse;
import com.bloodlink.loyalty.dto.MesPointsResponse;
import com.bloodlink.loyalty.service.EchangeService;
import com.bloodlink.loyalty.service.IdentiteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Points et echanges du donneur connecte [SCRUM-82]. Role DONNEUR ; le profil donneur est resolu via le donor-service. */
@Tag(name = "Points et echanges", description = "Points et echanges du donneur connecte (role DONNEUR)")
@RestController
@RequestMapping("/api/loyalty")
public class EchangeController {

    private final EchangeService echangeService;
    private final IdentiteService identiteService;

    public EchangeController(EchangeService echangeService, IdentiteService identiteService) {
        this.echangeService = echangeService;
        this.identiteService = identiteService;
    }

    @Operation(summary = "Consulter mes points et mon niveau")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role DONNEUR", content = @Content)
    @ApiResponse(responseCode = "404", description = "PROFIL_DONNEUR_ABSENT : aucun profil donneur pour ce compte", content = @Content)
    @ApiResponse(responseCode = "503", description = "DONOR_SERVICE_INDISPONIBLE", content = @Content)
    @GetMapping("/mes-points")
    public MesPointsResponse mesPoints(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role) {
        return echangeService.mesPoints(identiteService.donneurId(userId, role));
    }

    @Operation(summary = "Echanger mes points contre une recompense")
    @ApiResponse(responseCode = "201", description = "Cree", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "DONNEES_INVALIDES ou CORPS_INVALIDE", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role DONNEUR", content = @Content)
    @ApiResponse(responseCode = "404", description = "PROFIL_DONNEUR_ABSENT ou RECOMPENSE_INCONNUE", content = @Content)
    @ApiResponse(responseCode = "409", description = "SOLDE_INSUFFISANT, STOCK_EPUISE ou CONFLIT", content = @Content)
    @ApiResponse(responseCode = "503", description = "DONOR_SERVICE_INDISPONIBLE", content = @Content)
    @PostMapping("/echanges")
    @ResponseStatus(HttpStatus.CREATED)
    public EchangeEffectueResponse echanger(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role,
            @Valid @RequestBody EchangeRequest request) {
        return echangeService.echanger(identiteService.donneurId(userId, role), request.recompenseId());
    }

    @Operation(summary = "Lister l'historique de mes echanges")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role DONNEUR", content = @Content)
    @ApiResponse(responseCode = "404", description = "PROFIL_DONNEUR_ABSENT : aucun profil donneur pour ce compte", content = @Content)
    @ApiResponse(responseCode = "503", description = "DONOR_SERVICE_INDISPONIBLE", content = @Content)
    @GetMapping("/mes-echanges")
    public List<EchangeResponse> mesEchanges(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role) {
        return echangeService.mesEchanges(identiteService.donneurId(userId, role));
    }
}
