package com.bloodlink.notification.client;

import java.util.Optional;

/** Recupere les coordonnees d'un donneur aupres du donor-service (seul proprietaire de ces donnees). */
public interface DonneurContactClient {

    /**
     * @return les coordonnees, ou vide si le donor-service ne connait pas ce donneur (404)
     * @throws DonneurServiceIndisponibleException si le donor-service est injoignable ou repond en erreur
     */
    Optional<DonneurContact> trouver(Long donneurId);
}
