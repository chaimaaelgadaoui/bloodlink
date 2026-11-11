package com.bloodlink.donor.exception;

/** Requete sans identite (n'est pas passee par la gateway) -> HTTP 401. */
public class NonAuthentifieException extends RuntimeException {
    public NonAuthentifieException() {
        super("Authentification requise : passez par l'API Gateway avec un token valide");
    }
}