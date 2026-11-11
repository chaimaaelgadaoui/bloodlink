package com.bloodlink.notification.client;

/** Coordonnees d'un donneur, fournies par le donor-service (GET /internal/donors/{id}/contact). */
public record DonneurContact(Long donneurId, String nom, String email, String telephone) {
}
