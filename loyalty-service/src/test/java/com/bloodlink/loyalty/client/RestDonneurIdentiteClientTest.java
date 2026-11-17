package com.bloodlink.loyalty.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RestDonneurIdentiteClientTest {

    private MockRestServiceServer server;
    private RestDonneurIdentiteClient client;

    @BeforeEach
    void init() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RestDonneurIdentiteClient(builder, "http://donor-service");
    }

    @Test
    void profilTrouve_200() {
        server.expect(requestTo("http://donor-service/internal/donors/by-user/7"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"donneurId\":17,\"champInconnu\":1}", MediaType.APPLICATION_JSON));

        assertThat(client.donneurIdPourCompte(7L)).contains(17L);
        server.verify();
    }

    @Test
    void pasDeProfil_404_donneUnResultatVide() {
        server.expect(requestTo("http://donor-service/internal/donors/by-user/8"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.donneurIdPourCompte(8L)).isEmpty();
    }

    @Test
    void erreurServeur_500_leveUneExceptionSansDonneesPersonnelles() {
        server.expect(requestTo("http://donor-service/internal/donors/by-user/7"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("sara@example.com").contentType(MediaType.TEXT_PLAIN));

        assertThatThrownBy(() -> client.donneurIdPourCompte(7L))
                .isInstanceOf(DonneurServiceIndisponibleException.class)
                .hasMessageNotContaining("sara@example.com");
    }
}
