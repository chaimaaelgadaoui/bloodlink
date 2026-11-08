package com.bloodlink.loyalty.client;

import java.util.Optional;

import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Appel HTTP au donor-service : GET /internal/donors/by-user/{utilisateurId} -> {"donneurId": 17} (404 = pas de profil).
 * Le builder est @LoadBalanced : "http://donor-service" est resolu via Eureka.
 */
public class RestDonneurIdentiteClient implements DonneurIdentiteClient {

    /** Reponse du donor-service. */
    public record DonneurIdentite(Long donneurId) {
    }

    private final RestClient restClient;

    public RestDonneurIdentiteClient(RestClient.Builder builder, String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public Optional<Long> donneurIdPourCompte(Long utilisateurId) {
        try {
            DonneurIdentite identite = restClient.get()
                    .uri("/internal/donors/by-user/{id}", utilisateurId)
                    .retrieve()
                    .body(DonneurIdentite.class);
            return Optional.ofNullable(identite).map(DonneurIdentite::donneurId);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException | IllegalStateException e) {
            // IllegalStateException : "No instances available for donor-service" (absent d'Eureka).
            // Pas de message d'origine : il pourrait contenir des donnees du donneur.
            throw new DonneurServiceIndisponibleException(
                    "donor-service indisponible (" + e.getClass().getSimpleName() + ")", e);
        }
    }
}
