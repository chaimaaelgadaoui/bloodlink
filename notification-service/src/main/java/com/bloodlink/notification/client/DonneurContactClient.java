package com.bloodlink.notification.client;

import java.util.Optional;

/**
 * Recupere les coordonnees d'un donneur aupres du donor-service (seul proprietaire de ces donnees).
 * Deux methodes explicites pour ne jamais confondre les identifiants :
 * - par COMPTE (X-User-Id) : evenement donneurs-trouves ;
 * - par PROFIL (Donneur.id) : evenement points-credites.
 */
public interface DonneurContactClient {

    /**
     * @param utilisateurId id du COMPTE (auth-service)
     * @return les coordonnees, ou vide si ce compte n'a pas de profil donneur (404)
     * @throws DonneurServiceIndisponibleException si le donor-service est injoignable ou repond en erreur
     */
    Optional<DonneurContact> trouverParCompte(Long utilisateurId);

    /**
     * @param donneurId id du PROFIL donneur (Donneur.id du donor-service)
     * @return les coordonnees, ou vide si ce profil n'existe pas (404)
     * @throws DonneurServiceIndisponibleException si le donor-service est injoignable ou repond en erreur
     */
    Optional<DonneurContact> trouverParProfil(Long donneurId);
}
