package com.bloodlink.loyalty.client;

import java.util.Optional;

/**
 * Passage de l'id du COMPTE (X-User-Id, auth-service) a l'id du PROFIL donneur (Donneur.id, donor-service).
 * Le loyalty-service ne lit jamais la base du donor-service : il l'interroge par HTTP [SCRUM-82].
 */
public interface DonneurIdentiteClient {

    /**
     * @return l'id du profil donneur, ou vide si ce compte n'a pas encore de profil (404)
     * @throws DonneurServiceIndisponibleException si le donor-service est injoignable, absent ou en erreur
     */
    Optional<Long> donneurIdPourCompte(Long utilisateurId);
}
