package com.bloodlink.center.service;

import com.bloodlink.center.client.Appelant;
import com.bloodlink.center.client.DonneurProche;
import com.bloodlink.center.client.DonneursProchesClient;
import com.bloodlink.center.dto.CentreResponse;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

/** Donneurs proches du centre connecte : sa position vient de sa fiche, la recherche du donor-service [SCRUM-248]. */
@Service
public class DonneursProchesService {

    /** Rayon maximal accepte : evite de demander tous les donneurs du pays. */
    public static final double RAYON_MAX_KM = 100;

    private final CentreService centreService;
    private final DonneursProchesClient client;

    public DonneursProchesService(CentreService centreService, DonneursProchesClient client) {
        this.centreService = centreService;
        this.client = client;
    }

    /** 400 si le rayon est hors limites, 404 si le compte n'a pas encore de fiche centre. */
    public List<DonneurProche> donneursProches(Long utilisateurId, double rayonKm,
                                               GroupeSanguin groupeReceveur, boolean eligiblesSeulement,
                                               String adresseIp) {
        if (rayonKm <= 0 || rayonKm > RAYON_MAX_KM) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Le rayon doit etre compris entre 0 et " + (int) RAYON_MAX_KM + " km");
        }
        CentreResponse centre = centreService.maFiche(utilisateurId);
        return client.trouver(centre.latitude(), centre.longitude(), rayonKm, groupeReceveur, eligiblesSeulement,
                new Appelant(utilisateurId, adresseIp));
    }
}
