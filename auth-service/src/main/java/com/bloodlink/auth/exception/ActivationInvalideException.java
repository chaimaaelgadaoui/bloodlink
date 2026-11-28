package com.bloodlink.auth.exception;

/** Lien d'activation inconnu, deja utilise ou expire -> 400 [SCRUM-251]. */
public class ActivationInvalideException extends RuntimeException {
    public ActivationInvalideException(String message) {
        super(message);
    }
}
