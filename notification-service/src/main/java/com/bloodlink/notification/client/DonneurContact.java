package com.bloodlink.notification.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Coordonnees d'un donneur, fournies par le donor-service (GET /internal/donors/by-user/{utilisateurId}/contact
 * ou /internal/donors/{donneurId}/contact). Les autres champs de la reponse (utilisateurId, groupeSanguin)
 * ne servent pas ici : ils sont ignores.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DonneurContact(Long donneurId, String nom, String email, String telephone) {
}
