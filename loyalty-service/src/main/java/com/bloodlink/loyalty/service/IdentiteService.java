package com.bloodlink.loyalty.service;

import com.bloodlink.loyalty.client.DonneurIdentiteClient;
import com.bloodlink.loyalty.client.DonneurServiceIndisponibleException;
import com.bloodlink.loyalty.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Identite de l'appelant [SCRUM-82]. Elle vient TOUJOURS des en-tetes poses par l'api-gateway
 * (X-User-Id = id du COMPTE, X-User-Role), jamais du body ni de l'URL.
 * Pour un donneur, l'id du compte est converti en id du PROFIL donneur par le donor-service
 * (aucun contournement : si ce service est indisponible, la reponse est 503).
 */
@Service
public class IdentiteService {

    public static final String ROLE_DONNEUR = "DONNEUR";
    public static final String ROLE_ADMIN = "ADMIN";

    private final DonneurIdentiteClient donneurClient;

    public IdentiteService(DonneurIdentiteClient donneurClient) {
        this.donneurClient = donneurClient;
    }

    /** Utilisateur authentifie (tout role) : renvoie l'id du compte, sinon 401. */
    public Long authentifie(String userIdHeader) {
        if (userIdHeader == null || userIdHeader.isBlank()) {
            throw ApiException.nonAuthentifie();
        }
        try {
            return Long.valueOf(userIdHeader.trim());
        } catch (NumberFormatException e) {
            throw ApiException.nonAuthentifie();
        }
    }

    /** Utilisateur authentifie avec le role attendu : renvoie l'id du compte, sinon 401 / 403. */
    public Long avecRole(String userIdHeader, String roleHeader, String roleAttendu) {
        Long utilisateurId = authentifie(userIdHeader);
        if (!roleAttendu.equals(roleHeader)) {
            throw ApiException.acces(roleAttendu);
        }
        return utilisateurId;
    }

    /** ADMIN uniquement. */
    public void admin(String userIdHeader, String roleHeader) {
        avecRole(userIdHeader, roleHeader, ROLE_ADMIN);
    }

    /** DONNEUR uniquement : renvoie l'id du PROFIL donneur (404 si pas de profil, 503 si donor-service indisponible). */
    public Long donneurId(String userIdHeader, String roleHeader) {
        Long utilisateurId = avecRole(userIdHeader, roleHeader, ROLE_DONNEUR);
        try {
            return donneurClient.donneurIdPourCompte(utilisateurId)
                    .orElseThrow(() -> ApiException.introuvable("PROFIL_DONNEUR_ABSENT",
                            "Aucun profil donneur pour ce compte : creez d'abord votre profil donneur"));
        } catch (DonneurServiceIndisponibleException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DONOR_SERVICE_INDISPONIBLE",
                    "Service donneur indisponible, reessayez plus tard");
        }
    }
}
