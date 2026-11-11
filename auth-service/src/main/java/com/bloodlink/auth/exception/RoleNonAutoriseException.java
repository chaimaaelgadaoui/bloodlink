package com.bloodlink.auth.exception;

/** Tentative d'inscription avec un role interdit (ADMIN) -> HTTP 403. */
public class RoleNonAutoriseException extends RuntimeException {
    public RoleNonAutoriseException(String role) {
        super("Inscription impossible avec le role : " + role);
    }
}