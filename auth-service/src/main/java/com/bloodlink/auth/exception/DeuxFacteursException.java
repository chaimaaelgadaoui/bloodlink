package com.bloodlink.auth.exception;

import org.springframework.http.HttpStatus;

/** Erreur de la double authentification par application (code faux, deja activee...). */
public class DeuxFacteursException extends RuntimeException {

    private final HttpStatus statut;

    public DeuxFacteursException(HttpStatus statut, String message) {
        super(message);
        this.statut = statut;
    }

    public HttpStatus getStatut() {
        return statut;
    }
}
