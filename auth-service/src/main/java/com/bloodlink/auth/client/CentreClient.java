package com.bloodlink.auth.client;

import java.util.List;

/** Appels de l'auth-service vers le center-service (routes /internal/centres) [SCRUM-251]. */
public interface CentreClient {

    /** Fiche d'un centre (memes champs que la route interne du center-service). */
    record FicheCentre(Long utilisateurId, String nom, String adresse, String ville,
                       Double latitude, Double longitude, String telephone) {
    }

    /** Cree la fiche du centre. Leve une exception si le center-service refuse ou ne repond pas. */
    void creerFiche(FicheCentre fiche);

    /** Fiches de plusieurs comptes (liste de l'administrateur). */
    List<FicheCentre> lireFiches(List<Long> utilisateurIds);
}
