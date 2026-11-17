package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonneurIdentiteResponse;
import com.bloodlink.donor.repository.DonneurRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint INTERNE (service a service, via Eureka) : retrouve l'id du profil donneur a partir de l'id du compte.
 * Utilise par le loyalty-service [SCRUM-82]. Il ne doit jamais etre route par l'api-gateway (aucune route /internal/**).
 */
@RestController
@RequestMapping("/internal/donors")
public class InternalDonorController {

    private final DonneurRepository donneurRepository;

    public InternalDonorController(DonneurRepository donneurRepository) {
        this.donneurRepository = donneurRepository;
    }

    /** 200 {"donneurId": 17} ; 404 si ce compte n'a pas encore de profil donneur. */
    @GetMapping("/by-user/{utilisateurId}")
    public ResponseEntity<DonneurIdentiteResponse> parCompte(@PathVariable Long utilisateurId) {
        return donneurRepository.findByUtilisateurId(utilisateurId)
                .map(donneur -> ResponseEntity.ok(new DonneurIdentiteResponse(donneur.getId())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
