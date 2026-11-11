package com.bloodlink.auth.exception;

/** Email ou mot de passe incorrect -> HTTP 401 (message volontairement generique). */
public class IdentifiantsInvalidesException extends RuntimeException {
    public IdentifiantsInvalidesException() {
        super("Email ou mot de passe incorrect");
    }
}