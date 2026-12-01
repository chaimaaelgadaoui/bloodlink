package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonneurProcheResponse;
import com.bloodlink.donor.service.DonneursProchesService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Endpoint INTERNE (service a service, via Eureka) : donneurs proches d'un point [SCRUM-248].
 * Utilise par le center-service pour la carte du centre. Jamais route par l'api-gateway (aucune route /internal/**).
 */
@RestController
@RequestMapping("/internal/donors")
public class InternalProximiteController {

    /** Rayon maximal accepte : evite de renvoyer tous les donneurs du pays. */
    static final double RAYON_MAX_KM = 100;

    private final DonneursProchesService service;

    public InternalProximiteController(DonneursProchesService service) {
        this.service = service;
    }

    /**
     * GET /internal/donors/nearby?latitude=33.57&longitude=-7.59&rayonKm=15 -> liste triee par distance.
     * Filtres optionnels : groupeSanguin (groupe du receveur) et eligiblesSeulement.
     */
    @GetMapping("/nearby")
    public List<DonneurProcheResponse> proches(@RequestParam double latitude,
                                               @RequestParam double longitude,
                                               @RequestParam(defaultValue = "15") double rayonKm,
                                               @RequestParam(required = false) String groupeSanguin,
                                               @RequestParam(defaultValue = "false") boolean eligiblesSeulement) {
        boolean coordonneesValides = latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
        if (!coordonneesValides || rayonKm <= 0 || rayonKm > RAYON_MAX_KM) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Coordonnees invalides ou rayon hors de 0-" + (int) RAYON_MAX_KM + " km");
        }
        return service.trouver(latitude, longitude, rayonKm, groupeSanguin, eligiblesSeulement);
    }
}
