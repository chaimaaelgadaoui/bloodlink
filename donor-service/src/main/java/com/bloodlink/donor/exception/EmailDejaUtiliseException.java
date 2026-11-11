package com.bloodlink.donor.exception;

/** Email deja utilise par un autre donneur -> HTTP 409. */
public class EmailDejaUtiliseException extends RuntimeException {
    public EmailDejaUtiliseException(String email) {
        super("Cet email est deja utilise par un autre donneur : " + email);
    }
}