package com.bloodlink.donor.exception;

/** Fichier refuse : vide, type non autorise ou contenu falsifie [SCRUM-74]. */
public class FichierInvalideException extends RuntimeException {
    public FichierInvalideException(String message) {
        super(message);
    }
}