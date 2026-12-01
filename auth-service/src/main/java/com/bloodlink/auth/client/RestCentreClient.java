package com.bloodlink.auth.client;

import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/** Client HTTP vers le center-service : "http://center-service" est resolu via Eureka [SCRUM-251]. */
public class RestCentreClient implements CentreClient {

    private final RestClient restClient;

    public RestCentreClient(RestClient.Builder builder, String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public void creerFiche(FicheCentre fiche) {
        restClient.post()
                .uri("/internal/centres")
                .contentType(MediaType.APPLICATION_JSON)
                .body(fiche)
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public List<FicheCentre> lireFiches(List<Long> utilisateurIds) {
        if (utilisateurIds == null || utilisateurIds.isEmpty()) {
            return List.of();
        }
        FicheCentre[] fiches = restClient.get()
                .uri(uri -> uri.path("/internal/centres").queryParam("utilisateurIds", utilisateurIds.toArray()).build())
                .retrieve()
                .body(FicheCentre[].class);
        return fiches == null ? List.of() : List.of(fiches);
    }
}
