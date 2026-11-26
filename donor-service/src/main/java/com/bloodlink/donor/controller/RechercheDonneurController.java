package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonneurRechercheResponse;
import com.bloodlink.donor.service.RechercheDonneurService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * GET /api/donors?groupes=O-,O+ : recherche pour le matching-service (Feign + Eureka) [SCRUM-244].
 * Securite : la gateway ajoute TOUJOURS X-User-Id / X-User-Role aux requetes venant de l'exterieur.
 * Si ces en-tetes sont presents, l'appel vient d'un utilisateur et non d'un service : 403.
 * Ainsi, un donneur connecte ne peut pas lister la position, l'age et le poids des autres donneurs.
 */
@RestController
public class RechercheDonneurController {

    private final RechercheDonneurService rechercheDonneurService;

    public RechercheDonneurController(RechercheDonneurService rechercheDonneurService) {
        this.rechercheDonneurService = rechercheDonneurService;
    }

    @GetMapping("/api/donors")
    public List<DonneurRechercheResponse> rechercher(
            @RequestParam("groupes") List<String> groupes,
            @RequestHeader(value = "X-User-Id", required = false) String utilisateurId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (utilisateurId != null || role != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Recherche de donneurs reservee aux services internes");
        }
        return rechercheDonneurService.rechercherParGroupes(groupes);
    }
}