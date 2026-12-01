package com.bloodlink.loyalty.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.bloodlink.loyalty.dto.CodeResponse;
import com.bloodlink.loyalty.service.CodeService;
import com.bloodlink.loyalty.service.IdentiteService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Verification et utilisation d'un code [SCRUM-82]. Reserve a l'ADMIN, qui agit au nom du partenaire
 * (il n'existe pas de role PARTENAIRE pour l'instant).
 */
@Tag(name = "Codes", description = "Verification et utilisation des codes de recompense (role ADMIN)")
@RestController
@RequestMapping("/api/loyalty/codes")
public class CodeController {

    private final CodeService codeService;
    private final IdentiteService identiteService;

    public CodeController(CodeService codeService, IdentiteService identiteService) {
        this.codeService = codeService;
        this.identiteService = identiteService;
    }

    @Operation(summary = "Verifier un code")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role ADMIN", content = @Content)
    @ApiResponse(responseCode = "404", description = "CODE_INCONNU", content = @Content)
    @GetMapping("/{code}")
    public CodeResponse consulter(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role,
            @PathVariable String code) {
        identiteService.admin(userId, role);
        return codeService.consulter(code);
    }

    @Operation(summary = "Marquer un code comme utilise (une seule fois)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role ADMIN", content = @Content)
    @ApiResponse(responseCode = "404", description = "CODE_INCONNU", content = @Content)
    @ApiResponse(responseCode = "409", description = "CODE_DEJA_UTILISE", content = @Content)
    @PostMapping("/{code}/utiliser")
    public CodeResponse utiliser(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role,
            @PathVariable String code) {
        identiteService.admin(userId, role);
        return codeService.utiliser(code);
    }
}
