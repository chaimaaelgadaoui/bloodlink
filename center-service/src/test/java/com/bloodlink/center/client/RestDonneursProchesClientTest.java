package com.bloodlink.center.client;

import com.bloodlink.center.entity.GroupeSanguin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Requete envoyee au donor-service, avec et sans filtres [SCRUM-248]. donor-service simule. */
class RestDonneursProchesClientTest {

    private static final Appelant CENTRE = new Appelant(5L, null);

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(builder).build();
    private final DonneursProchesClient client = new RestDonneursProchesClient(builder, "http://donor-service");

    @Test
    @DisplayName("L'identite et l'adresse du centre sont transmises pour le journal d'audit [SCRUM-277]")
    void identiteDuCentreTransmise() {
        serveur.expect(header("X-User-Id", "5"))
                .andExpect(header("X-User-Role", "CENTRE"))
                .andExpect(header("X-Client-Ip", "203.0.113.10"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        client.trouver(33.57, -7.59, 15, null, false, new Appelant(5L, "203.0.113.10"));

        serveur.verify();
    }

    @Test
    @DisplayName("Avec filtres : le groupe du receveur et eligiblesSeulement sont transmis")
    void avecFiltres() {
        serveur.expect(requestTo("http://donor-service/internal/donors/nearby"
                        + "?latitude=33.57&longitude=-7.59&rayonKm=15.0&groupeSanguin=A_POSITIF&eligiblesSeulement=true"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        client.trouver(33.57, -7.59, 15, GroupeSanguin.A_POSITIF, true, CENTRE);

        serveur.verify();
    }

    @Test
    @DisplayName("Sans groupe : aucun parametre groupeSanguin")
    void sansGroupe() {
        serveur.expect(requestTo("http://donor-service/internal/donors/nearby"
                        + "?latitude=33.57&longitude=-7.59&rayonKm=15.0&eligiblesSeulement=false"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        client.trouver(33.57, -7.59, 15, null, false, CENTRE);

        serveur.verify();
    }
}
