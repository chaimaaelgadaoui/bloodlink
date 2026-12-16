package com.bloodlink.center.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;

import com.bloodlink.center.client.DonneurProche;
import com.bloodlink.center.dto.CentreRequest;
import com.bloodlink.center.dto.CentreResponse;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.service.CentreService;
import com.bloodlink.center.service.DonneursProchesService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Gestion de la fiche centre [SCRUM-66]. Identite fournie par la gateway (X-User-Id, X-User-Role). */
@Tag(name = "Centres", description = "Fiche des centres de transfusion et donneurs proches")
@RestController
@RequestMapping("/api/centers")
public class CentreController {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLE = "X-User-Role";

    private final CentreService centreService;
    private final DonneursProchesService donneursProchesService;

    public CentreController(CentreService centreService, DonneursProchesService donneursProchesService) {
        this.centreService = centreService;
        this.donneursProchesService = donneursProchesService;
    }

    /** Cree (201) ou modifie (200) la fiche du centre connecte. Role CENTRE uniquement. */
    @Operation(summary = "Creer ou modifier la fiche du centre connecte (role CENTRE)")
    @ApiResponse(responseCode = "200", description = "Modifie", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "201", description = "Cree", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Donnees invalides", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @Content)
    @ApiResponse(responseCode = "409", description = "Conflit avec une ressource existante", content = @Content)
    @PutMapping("/me")
    public ResponseEntity<CentreResponse> creerOuModifier(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @Valid @RequestBody CentreRequest request) {
        Long utilisateurId = centreService.verifierCentre(userId, role);
        CentreService.Resultat resultat = centreService.creerOuModifier(utilisateurId, request);
        HttpStatus status = resultat.cree() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(resultat.centre());
    }

    /** La fiche du centre connecte. Role CENTRE uniquement. */
    @Operation(summary = "Consulter la fiche du centre connecte (role CENTRE)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @Content)
    @ApiResponse(responseCode = "404", description = "Aucune fiche centre pour ce compte", content = @Content)
    @GetMapping("/me")
    public CentreResponse maFiche(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role) {
        return centreService.maFiche(centreService.verifierCentre(userId, role));
    }

    /**
     * Donneurs autour du centre connecte, du plus proche au plus eloigne. Role CENTRE uniquement [SCRUM-248].
     * Filtres optionnels : groupeSanguin (groupe du receveur, ex. A_POSITIF) et eligiblesSeulement.
     */
    @Operation(summary = "Lister les donneurs autour du centre, du plus proche au plus eloigne (role CENTRE)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Rayon hors limites (0 a 100 km) ou groupe sanguin invalide", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @Content)
    @ApiResponse(responseCode = "404", description = "Aucune fiche centre pour ce compte", content = @Content)
    @ApiResponse(responseCode = "503", description = "donor-service indisponible", content = @Content)
    @GetMapping("/me/nearby-donors")
    public List<DonneurProche> donneursProches(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @RequestParam(defaultValue = "15") double rayonKm,
            @Parameter(description = "Groupe du receveur : ne renvoie que les donneurs compatibles")
            @RequestParam(required = false) GroupeSanguin groupeSanguin,
            @Parameter(description = "true : ne renvoie que les donneurs eligibles")
            @RequestParam(defaultValue = "false") boolean eligiblesSeulement,
            @Parameter(hidden = true)
            @RequestHeader(value = "X-Client-Ip", required = false) String adresseIp) {
        return donneursProchesService.donneursProches(centreService.verifierCentre(userId, role), rayonKm,
                groupeSanguin, eligiblesSeulement, adresseIp);
    }

    /** Liste des centres. Tout utilisateur authentifie. */
    @Operation(summary = "Lister les centres (tout utilisateur authentifie)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @GetMapping
    public List<CentreResponse> lister(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId) {
        centreService.verifierAuthentifie(userId);
        return centreService.lister();
    }

    /** Un centre par id. Tout utilisateur authentifie. */
    @Operation(summary = "Consulter un centre par son identifiant (tout utilisateur authentifie)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Identifiant invalide", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "404", description = "Centre introuvable", content = @Content)
    @GetMapping("/{id}")
    public CentreResponse consulter(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @PathVariable Long id) {
        centreService.verifierAuthentifie(userId);
        return centreService.consulter(id);
    }
}
