package com.bloodlink.loyalty.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;

import com.bloodlink.loyalty.dto.PartenaireRequest;
import com.bloodlink.loyalty.dto.PartenaireResponse;
import com.bloodlink.loyalty.dto.RecompenseModification;
import com.bloodlink.loyalty.dto.RecompenseRequest;
import com.bloodlink.loyalty.dto.RecompenseResponse;
import com.bloodlink.loyalty.service.CatalogueService;
import com.bloodlink.loyalty.service.IdentiteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Catalogue des recompenses et partenaires [SCRUM-82] : lecture pour tout utilisateur authentifie, gestion ADMIN. */
@Tag(name = "Catalogue", description = "Recompenses et partenaires : lecture pour tous les comptes, gestion ADMIN")
@RestController
@RequestMapping("/api/loyalty")
public class CatalogueController {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLE = "X-User-Role";

    private final CatalogueService catalogueService;
    private final IdentiteService identiteService;

    public CatalogueController(CatalogueService catalogueService, IdentiteService identiteService) {
        this.catalogueService = catalogueService;
        this.identiteService = identiteService;
    }

    @Operation(summary = "Lister les recompenses (disponibles=true : seulement celles en stock)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "PARAMETRE_INVALIDE", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @GetMapping("/recompenses")
    public List<RecompenseResponse> recompenses(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestParam(defaultValue = "false") boolean disponibles) {
        identiteService.authentifie(userId);
        return catalogueService.recompenses(disponibles);
    }

    @Operation(summary = "Consulter une recompense")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "PARAMETRE_INVALIDE", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "404", description = "RECOMPENSE_INCONNUE", content = @Content)
    @GetMapping("/recompenses/{id}")
    public RecompenseResponse recompense(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId, @PathVariable Long id) {
        identiteService.authentifie(userId);
        return catalogueService.recompense(id);
    }

    @Operation(summary = "Lister les partenaires")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @GetMapping("/partenaires")
    public List<PartenaireResponse> partenaires(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId) {
        identiteService.authentifie(userId);
        return catalogueService.partenaires();
    }

    @Operation(summary = "Creer un partenaire (role ADMIN)")
    @ApiResponse(responseCode = "201", description = "Cree", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "DONNEES_INVALIDES ou CORPS_INVALIDE", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role ADMIN", content = @Content)
    @PostMapping("/partenaires")
    @ResponseStatus(HttpStatus.CREATED)
    public PartenaireResponse creerPartenaire(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @Valid @RequestBody PartenaireRequest request) {
        identiteService.admin(userId, role);
        return catalogueService.creerPartenaire(request);
    }

    @Operation(summary = "Creer une recompense (role ADMIN)")
    @ApiResponse(responseCode = "201", description = "Cree", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "DONNEES_INVALIDES ou CORPS_INVALIDE", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role ADMIN", content = @Content)
    @ApiResponse(responseCode = "404", description = "PARTENAIRE_INCONNU", content = @Content)
    @PostMapping("/recompenses")
    @ResponseStatus(HttpStatus.CREATED)
    public RecompenseResponse creerRecompense(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @Valid @RequestBody RecompenseRequest request) {
        identiteService.admin(userId, role);
        return catalogueService.creerRecompense(request);
    }

    @Operation(summary = "Modifier une recompense (role ADMIN)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "DONNEES_INVALIDES ou CORPS_INVALIDE", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve au role ADMIN", content = @Content)
    @ApiResponse(responseCode = "404", description = "RECOMPENSE_INCONNUE", content = @Content)
    @PutMapping("/recompenses/{id}")
    public RecompenseResponse modifierRecompense(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @PathVariable Long id, @Valid @RequestBody RecompenseModification modification) {
        identiteService.admin(userId, role);
        return catalogueService.modifierRecompense(id, modification);
    }
}
