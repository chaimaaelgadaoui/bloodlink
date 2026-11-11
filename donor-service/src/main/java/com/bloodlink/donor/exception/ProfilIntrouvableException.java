package com.bloodlink.donor.exception;

/** Le compte connecte n'a pas encore de profil donneur -> HTTP 404. */
public class ProfilIntrouvableException extends RuntimeException {
    public ProfilIntrouvableException() {
        super("Aucun profil donneur pour ce compte. Completez votre profil avec PUT /api/donors/me");
    }
}