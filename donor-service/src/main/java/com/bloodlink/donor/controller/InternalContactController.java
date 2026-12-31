package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonneurContactResponse;
import com.bloodlink.donor.service.ContactDonneurService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Endpoints INTERNES (service a service, via Eureka) : coordonnees d'un donneur.
 * Jamais routes par l'api-gateway (aucune route /internal/**). En plus, comme GET /api/donors :
 * si les en-tetes d'identite de la gateway sont presents, l'appel vient d'un utilisateur -> 403.
 * Deux routes explicites pour ne plus jamais confondre les identifiants :
 * - /internal/donors/by-user/{utilisateurId}/contact : id du COMPTE (cas general) ;
 * - /internal/donors/{donneurId}/contact             : id du PROFIL (evenement points-credites).
 */
@RestController
@RequestMapping("/internal/donors")
public class InternalContactController {

    private final ContactDonneurService service;

    public InternalContactController(ContactDonneurService service) {
        this.service = service;
    }

    /** 200 avec les coordonnees ; 404 si ce compte n'a pas de profil donneur ; 403 si appel d'un utilisateur. */
    @GetMapping("/by-user/{utilisateurId}/contact")
    public DonneurContactResponse parCompte(@PathVariable Long utilisateurId,
                                            @RequestHeader(value = "X-User-Id", required = false) String userId,
                                            @RequestHeader(value = "X-User-Role", required = false) String role) {
        refuserSiUtilisateur(userId, role);
        return service.parCompte(utilisateurId);
    }

    /** 200 avec les coordonnees ; 404 si ce profil n'existe pas ; 403 si appel d'un utilisateur. */
    @GetMapping("/{donneurId}/contact")
    public DonneurContactResponse parProfil(@PathVariable Long donneurId,
                                            @RequestHeader(value = "X-User-Id", required = false) String userId,
                                            @RequestHeader(value = "X-User-Role", required = false) String role) {
        refuserSiUtilisateur(userId, role);
        return service.parProfil(donneurId);
    }

    private static void refuserSiUtilisateur(String userId, String role) {
        if (userId != null || role != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Coordonnees reservees aux services internes");
        }
    }
}
