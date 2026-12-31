package com.bloodlink.request.client;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Fiche du centre aupres du center-service [SCRUM-245]. Vide si le service ne repond pas.
 * L'identifiant recu est celui du COMPTE du centre (auth-service), comme DemandeDon.centreId.
 */
@Component
public class CentreClient {

    private static final Logger log = LoggerFactory.getLogger(CentreClient.class);

    private final RestClient restClient;

    public CentreClient(@LoadBalanced RestClient.Builder builder) {
        this.restClient = builder.baseUrl("http://center-service").build();
    }

    /** Nom, adresse, position et telephone du centre ; vide si le center-service ne repond pas. */
    public Optional<Fiche> ficheDuCentre(Long utilisateurId) {
        try {
            Fiche fiche = restClient.get().uri("/api/centers/me")
                    .header("X-User-Id", String.valueOf(utilisateurId))
                    .header("X-User-Role", "CENTRE")
                    .retrieve().body(Fiche.class);
            return Optional.ofNullable(fiche);
        } catch (RuntimeException e) {
            log.warn("Fiche du centre {} indisponible : {}", utilisateurId, e.getMessage());
            return Optional.empty();
        }
    }

    public Optional<Position> positionDuCentre(Long utilisateurId) {
        return ficheDuCentre(utilisateurId)
                .filter(f -> f.latitude() != null && f.longitude() != null)
                .map(f -> new Position(f.latitude(), f.longitude()));
    }

    public record Position(Double latitude, Double longitude) {
    }

    /** id = id de la fiche (center-service), jamais l'id du compte. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fiche(Long id, String nom, String adresse, Double latitude, Double longitude, String telephone) {
    }
}
