package com.bloodlink.center.client;

import com.bloodlink.center.entity.GroupeSanguin;

import java.util.List;

/** Acces au donor-service pour chercher les donneurs autour d'un point [SCRUM-248]. */
public interface DonneursProchesClient {

    /**
     * Donneurs a moins de {@code rayonKm} du point, du plus proche au plus eloigne.
     * {@code groupeReceveur} (peut etre null) garde les donneurs compatibles ;
     * {@code eligiblesSeulement} garde les donneurs eligibles.
     * {@code appelant} : le centre a l'origine de la recherche, pour le journal d'audit du donor-service [SCRUM-277].
     */
    List<DonneurProche> trouver(double latitude, double longitude, double rayonKm,
                                GroupeSanguin groupeReceveur, boolean eligiblesSeulement, Appelant appelant);
}
