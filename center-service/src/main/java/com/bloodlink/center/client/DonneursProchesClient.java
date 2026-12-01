package com.bloodlink.center.client;

import com.bloodlink.center.entity.GroupeSanguin;

import java.util.List;

/** Acces au donor-service pour chercher les donneurs autour d'un point [SCRUM-248]. */
public interface DonneursProchesClient {

    /**
     * Donneurs a moins de {@code rayonKm} du point, du plus proche au plus eloigne.
     * {@code groupeReceveur} (peut etre null) garde les donneurs compatibles ;
     * {@code eligiblesSeulement} garde les donneurs eligibles.
     */
    List<DonneurProche> trouver(double latitude, double longitude, double rayonKm,
                                GroupeSanguin groupeReceveur, boolean eligiblesSeulement);
}
