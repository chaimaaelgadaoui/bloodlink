package com.bloodlink.auth.exception;

/** Le center-service n'a pas pu creer la fiche : rien n'est cree (transaction annulee) -> 503 [SCRUM-251]. */
public class ServiceCentreIndisponibleException extends RuntimeException {
    public ServiceCentreIndisponibleException(Throwable cause) {
        super("Le service des centres est indisponible : le compte n'a pas ete cree, reessayez", cause);
    }
}
