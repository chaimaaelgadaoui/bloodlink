package com.bloodlink.auth.exception;

/** Aucun compte CENTRE avec cet id (inexistant, ou compte d'un autre role) -> 404 [SCRUM-251]. */
public class CompteCentreIntrouvableException extends RuntimeException {
    public CompteCentreIntrouvableException(Long id) {
        super("Aucun compte centre avec l'id " + id);
    }
}
