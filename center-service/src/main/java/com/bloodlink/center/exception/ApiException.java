package com.bloodlink.center.exception;

import org.springframework.http.HttpStatus;

/** Erreur metier portant son code HTTP (401, 403, 404...). */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
