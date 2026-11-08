package com.bloodlink.loyalty.exception;

import org.springframework.http.HttpStatus;

/** Erreur metier portant son code HTTP et un code fonctionnel stable (SOLDE_INSUFFISANT, STOCK_EPUISE...). */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public static ApiException nonAuthentifie() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE", "Utilisateur non authentifie");
    }

    public static ApiException acces(String roleAttendu) {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCES_REFUSE", "Acces reserve au role " + roleAttendu);
    }

    public static ApiException introuvable(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    public static ApiException conflit(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
