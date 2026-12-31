package com.bloodlink.notification.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

class RestDonneurContactClientTest {

    private MockRestServiceServer server;
    private RestDonneurContactClient client;

    @BeforeEach
    void init() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RestDonneurContactClient(builder, "http://donor-service");
    }

    @Test
    void contactTrouve_200() {
        server.expect(requestTo("http://donor-service/internal/donors/17/contact"))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"donneurId":17,"nom":"Sara","email":"sara@example.com","telephone":"+212600123456","champInconnu":1}""",
                        MediaType.APPLICATION_JSON));

        DonneurContact contact = client.trouverParProfil(17L).orElseThrow();

        assertThat(contact.donneurId()).isEqualTo(17L);
        assertThat(contact.email()).isEqualTo("sara@example.com");
        assertThat(contact.telephone()).isEqualTo("+212600123456");
        server.verify();
    }

    @Test
    void parCompte_appelleLaRouteByUser_avecLIdDuCompte() {
        server.expect(requestTo("http://donor-service/internal/donors/by-user/17/contact"))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"donneurId":5,"utilisateurId":17,"nom":"Sara","email":"sara@example.com","telephone":"+212600123456","groupeSanguin":"O-"}""",
                        MediaType.APPLICATION_JSON));

        DonneurContact contact = client.trouverParCompte(17L).orElseThrow();

        assertThat(contact.donneurId()).isEqualTo(5L);
        assertThat(contact.email()).isEqualTo("sara@example.com");
        server.verify();
    }

    @Test
    void parCompte_compteSansProfil_404_donneUnResultatVide() {
        server.expect(requestTo("http://donor-service/internal/donors/by-user/99/contact"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.trouverParCompte(99L)).isEmpty();
    }

    @Test
    void donneurInconnu_404_donneUnResultatVide() {
        server.expect(requestTo("http://donor-service/internal/donors/99/contact"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.trouverParProfil(99L)).isEmpty();
    }

    @Test
    void erreurServeur_500_leveUneExceptionSansDonneesPersonnelles() {
        server.expect(requestTo("http://donor-service/internal/donors/17/contact"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("sara@example.com").contentType(MediaType.TEXT_PLAIN));

        assertThatThrownBy(() -> client.trouverParProfil(17L))
                .isInstanceOf(DonneurServiceIndisponibleException.class)
                .hasMessageNotContaining("sara@example.com");
    }
}
