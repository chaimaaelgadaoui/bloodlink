package com.bloodlink.center.controller;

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
    @GetMapping("/me/nearby-donors")
    public List<DonneurProche> donneursProches(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @RequestParam(defaultValue = "15") double rayonKm,
            @RequestParam(required = false) GroupeSanguin groupeSanguin,
            @RequestParam(defaultValue = "false") boolean eligiblesSeulement) {
        return donneursProchesService.donneursProches(centreService.verifierCentre(userId, role), rayonKm,
                groupeSanguin, eligiblesSeulement);
    }

    /** Liste des centres. Tout utilisateur authentifie. */
    @GetMapping
    public List<CentreResponse> lister(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId) {
        centreService.verifierAuthentifie(userId);
        return centreService.lister();
    }

    /** Un centre par id. Tout utilisateur authentifie. */
    @GetMapping("/{id}")
    public CentreResponse consulter(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @PathVariable Long id) {
        centreService.verifierAuthentifie(userId);
        return centreService.consulter(id);
    }
}
