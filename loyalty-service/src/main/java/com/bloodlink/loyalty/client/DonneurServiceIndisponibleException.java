package com.bloodlink.loyalty.client;

/** Le donor-service est injoignable, absent d'Eureka, ou a repondu par une erreur autre que 404. */
public class DonneurServiceIndisponibleException extends RuntimeException {

    public DonneurServiceIndisponibleException(String message, Throwable cause) {
        super(message, cause);
    }
}
