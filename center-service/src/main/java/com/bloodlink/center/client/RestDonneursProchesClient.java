package com.bloodlink.center.client;

import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.service.CentreService;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bloodlink.center.entity.GroupeSanguin;
import java.util.List;
import java.util.Optional;

/**
 * Appel HTTP au donor-service : GET /internal/donors/nearby.
 * Le builder est @LoadBalanced : "http://donor-service" est resolu via Eureka.
 * L'identite du centre est transmise (memes en-tetes que la gateway) pour le journal d'audit [SCRUM-277].
 */
public class RestDonneursProchesClient implements DonneursProchesClient {

    private final RestClient restClient;

    public RestDonneursProchesClient(RestClient.Builder builder, String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public List<DonneurProche> trouver(double latitude, double longitude, double rayonKm,
                                       GroupeSanguin groupeReceveur, boolean eligiblesSeulement,
                                       Appelant appelant) {
        try {
            List<DonneurProche> donneurs = restClient.get()
                    .uri(uri -> uri.path("/internal/donors/nearby")
                            .queryParam("latitude", latitude)
                            .queryParam("longitude", longitude)
                            .queryParam("rayonKm", rayonKm)
                            .queryParamIfPresent("groupeSanguin", Optional.ofNullable(groupeReceveur))
                            .queryParam("eligiblesSeulement", eligiblesSeulement)
                            .build())
                    .headers(entetes -> {
                        entetes.set("X-User-Id", String.valueOf(appelant.utilisateurId()));
                        entetes.set("X-User-Role", CentreService.ROLE_CENTRE);
                        if (appelant.adresseIp() != null) {
                            entetes.set("X-Client-Ip", appelant.adresseIp());
                        }
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<DonneurProche>>() { });
            return donneurs == null ? List.of() : donneurs;
        } catch (RestClientException | IllegalStateException e) {
            // IllegalStateException : "No instances available for donor-service" (absent d'Eureka).
            // Pas de message d'origine : il pourrait contenir des donnees de donneurs.
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Service donneurs indisponible, reessayez plus tard");
        }
    }
}
