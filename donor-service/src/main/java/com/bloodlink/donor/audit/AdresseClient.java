package com.bloodlink.donor.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Adresse IP du client pour le journal d'audit [SCRUM-109].
 * X-Forwarded-For peut etre ecrit par le client : on ne le lit pas. Seul un en-tete pose par la gateway
 * est accepte, et son nom se configure (bloodlink.audit.entete-ip). Sans configuration : pas d'adresse.
 */
@Component
public class AdresseClient {

    private static final int LONGUEUR_MAX = 45;

    private final String entete;

    public AdresseClient(@Value("${bloodlink.audit.entete-ip:}") String entete) {
        this.entete = entete;
    }

    public String lire(HttpServletRequest requete) {
        if (requete == null || entete.isBlank()) {
            return null;
        }
        String valeur = requete.getHeader(entete);
        if (valeur == null || valeur.isBlank() || valeur.trim().length() > LONGUEUR_MAX) {
            return null;
        }
        return valeur.trim();
    }
}
