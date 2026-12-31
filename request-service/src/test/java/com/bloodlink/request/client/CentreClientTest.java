package com.bloodlink.request.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class CentreClientTest {

    private MockRestServiceServer serveur;
    private CentreClient client;

    @BeforeEach
    void preparer() {
        RestClient.Builder builder = RestClient.builder();
        serveur = MockRestServiceServer.bindTo(builder).build();
        client = new CentreClient(builder);
    }

    @Test
    void renvoieLaPositionDuCentre() {
        serveur.expect(requestTo("http://center-service/api/centers/me"))
                .andExpect(header("X-User-Id", "1"))
                .andExpect(header("X-User-Role", "CENTRE"))
                .andRespond(withSuccess("{\"id\":1,\"nom\":\"CRTS\",\"latitude\":31.6295,\"longitude\":-7.9811}", MediaType.APPLICATION_JSON));
        assertThat(client.positionDuCentre(1L)).hasValueSatisfying(p -> {
            assertThat(p.latitude()).isEqualTo(31.6295);
            assertThat(p.longitude()).isEqualTo(-7.9811);
        });
        serveur.verify();
    }

    @Test
    void renvoieVideSiLeCenterServiceEstEnPanne() {
        serveur.expect(requestTo("http://center-service/api/centers/me")).andRespond(withServerError());
        assertThat(client.positionDuCentre(1L)).isEmpty();
    }

    @Test
    void renvoieLaFicheCompleteDuCentre() {
        serveur.expect(requestTo("http://center-service/api/centers/me"))
                .andExpect(header("X-User-Id", "4"))
                .andRespond(withSuccess("{\"id\":1,\"nom\":\"CRTS\",\"adresse\":\"Avenue Fictive 1\","
                        + "\"latitude\":31.6295,\"longitude\":-7.9811,\"telephone\":null}", MediaType.APPLICATION_JSON));
        assertThat(client.ficheDuCentre(4L)).hasValueSatisfying(f -> {
            assertThat(f.id()).isEqualTo(1L);
            assertThat(f.nom()).isEqualTo("CRTS");
            assertThat(f.adresse()).isEqualTo("Avenue Fictive 1");
        });
        serveur.verify();
    }

    @Test
    void ficheVideSiLeCenterServiceEstEnPanne() {
        serveur.expect(requestTo("http://center-service/api/centers/me")).andRespond(withServerError());
        assertThat(client.ficheDuCentre(4L)).isEmpty();
    }
}
