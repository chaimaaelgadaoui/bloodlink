package com.bloodlink.notification.client;

import java.util.Optional;

import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Appel HTTP au donor-service. Le builder est @LoadBalanced : "http://donor-service" est resolu via Eureka.
 */
public class RestDonneurContactClient implements DonneurContactClient {

    private final RestClient restClient;

    public RestDonneurContactClient(RestClient.Builder builder, String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public Optional<DonneurContact> trouver(Long donneurId) {
        try {
            DonneurContact contact = restClient.get()
                    .uri("/internal/donors/{id}/contact", donneurId)
                    .retrieve()
                    .body(DonneurContact.class);
            return Optional.ofNullable(contact);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            // pas de message d'origine : il pourrait contenir des donnees du donneur
            throw new DonneurServiceIndisponibleException(
                    "donor-service indisponible (" + e.getClass().getSimpleName() + ")", e);
        }
    }
}
