package com.bloodlink.request.client;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Position du centre aupres du center-service [SCRUM-245]. Vide si le service ne repond pas. */
@Component
public class CentreClient {

    private static final Logger log = LoggerFactory.getLogger(CentreClient.class);

    private final RestClient restClient;

    public CentreClient(@LoadBalanced RestClient.Builder builder) {
        this.restClient = builder.baseUrl("http://center-service").build();
    }

    public Optional<Position> positionDuCentre(Long utilisateurId) {
        try {
            CentreDto centre = restClient.get().uri("/api/centers/me")
                    .header("X-User-Id", String.valueOf(utilisateurId))
                    .header("X-User-Role", "CENTRE")
                    .retrieve().body(CentreDto.class);
            if (centre == null || centre.latitude() == null || centre.longitude() == null) {
                return Optional.empty();
            }
            return Optional.of(new Position(centre.latitude(), centre.longitude()));
        } catch (RuntimeException e) {
            log.warn("Position du centre {} indisponible : {}", utilisateurId, e.getMessage());
            return Optional.empty();
        }
    }

    public record Position(Double latitude, Double longitude) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CentreDto(Long id, String nom, Double latitude, Double longitude) {
    }
}