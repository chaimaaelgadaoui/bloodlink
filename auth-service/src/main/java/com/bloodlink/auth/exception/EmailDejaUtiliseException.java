package com.bloodlink.auth.exception;

/** Email deja utilise a l'inscription -> HTTP 409. */
public class EmailDejaUtiliseException extends RuntimeException {
    public EmailDejaUtiliseException(String email) {
        super("Un compte existe deja avec l'email : " + email);
    }
}