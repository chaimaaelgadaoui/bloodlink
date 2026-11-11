package com.bloodlink.center.controller;

import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.repository.StockSangRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API de stock et seuils d'alerte [SCRUM-67] contre un PostgreSQL temporaire (Testcontainers). */
@SpringBootTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
@Import(StockApiIntegrationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional
class StockApiIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("center_stock_test")
                    .withReuse(false);
        }
    }

    private static final String FICHE = """
            {"nom":"Centre %s","adresse":"1 rue A","latitude":33.57,"longitude":-7.59}""";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StockSangRepository stockRepository;

    private ResultActions creerFiche(String userId) throws Exception {
        return mockMvc.perform(put("/api/centers/me").contentType(MediaType.APPLICATION_JSON)
                .header("X-User-Id", userId).header("X-User-Role", "CENTRE")
                .content(FICHE.formatted(userId)));
    }

    private MockHttpServletRequestBuilder avecIdentite(MockHttpServletRequestBuilder b, String userId, String role) {
        if (userId != null) {
            b.header("X-User-Id", userId);
        }
        if (role != null) {
            b.header("X-User-Role", role);
        }
        return b;
    }

    private ResultActions definir(String userId, String groupe, String corps) throws Exception {
        return mockMvc.perform(avecIdentite(put("/api/stocks/me/" + groupe)
                .contentType(MediaType.APPLICATION_JSON).content(corps), userId, "CENTRE"));
    }

    private ResultActions lire(String userId, String chemin) throws Exception {
        return mockMvc.perform(avecIdentite(get("/api/stocks/me" + chemin), userId, "CENTRE"));
    }

    @Test
    void put_cree_201_puis_remplace_200_et_un_seul_stock_par_groupe() throws Exception {
        creerFiche("1").andExpect(status().isCreated());

        definir("1", "O_NEGATIF", "{\"quantitePoches\":12,\"seuilAlerte\":5}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.groupeSanguin").value("O_NEGATIF"))
                .andExpect(jsonPath("$.quantitePoches").value(12))
                .andExpect(jsonPath("$.seuilAlerte").value(5))
                .andExpect(jsonPath("$.enAlerte").value(false))
                .andExpect(jsonPath("$.dateMAJ").exists());
        definir("1", "O_NEGATIF", "{\"quantitePoches\":7,\"seuilAlerte\":9}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantitePoches").value(7))
                .andExpect(jsonPath("$.enAlerte").value(true));

        assertThat(stockRepository.count()).isEqualTo(1);
        lire("1", "/O_NEGATIF").andExpect(status().isOk()).andExpect(jsonPath("$.seuilAlerte").value(9));
    }

    @Test
    void un_groupe_sous_son_seuil_apparait_en_alerte_puis_disparait_quand_on_le_releve() throws Exception {
        creerFiche("1").andExpect(status().isCreated());
        definir("1", "O_NEGATIF", "{\"quantitePoches\":2,\"seuilAlerte\":10}").andExpect(status().isCreated());
        definir("1", "A_POSITIF", "{\"quantitePoches\":40,\"seuilAlerte\":10}").andExpect(status().isCreated());
        definir("1", "B_NEGATIF", "{\"quantitePoches\":10,\"seuilAlerte\":10}").andExpect(status().isCreated());

        lire("1", "/alertes")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].groupeSanguin").value("O_NEGATIF"))
                .andExpect(jsonPath("$[0].enAlerte").value(true));
        lire("1", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreGroupesEnAlerte").value(1))
                .andExpect(jsonPath("$.stocks.length()").value(3))
                .andExpect(jsonPath("$.stocks[0].groupeSanguin").value("A_POSITIF"));

        definir("1", "O_NEGATIF", "{\"quantitePoches\":10,\"seuilAlerte\":10}").andExpect(status().isOk());
        lire("1", "/alertes").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void chaque_centre_ne_voit_et_ne_modifie_que_son_stock() throws Exception {
        creerFiche("1").andExpect(status().isCreated());
        creerFiche("2").andExpect(status().isCreated());
        definir("1", "O_NEGATIF", "{\"quantitePoches\":1,\"seuilAlerte\":5}").andExpect(status().isCreated());
        definir("2", "O_NEGATIF", "{\"quantitePoches\":30,\"seuilAlerte\":5}").andExpect(status().isCreated());

        assertThat(stockRepository.count()).isEqualTo(2);
        lire("1", "/O_NEGATIF").andExpect(jsonPath("$.quantitePoches").value(1));
        lire("2", "/O_NEGATIF").andExpect(jsonPath("$.quantitePoches").value(30));
        lire("1", "/alertes").andExpect(jsonPath("$.length()").value(1));
        lire("2", "/alertes").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void sans_fiche_centre_404_et_groupe_non_saisi_404() throws Exception {
        definir("9", "O_NEGATIF", "{\"quantitePoches\":1,\"seuilAlerte\":1}").andExpect(status().isNotFound());
        lire("9", "").andExpect(status().isNotFound());

        creerFiche("1").andExpect(status().isCreated());
        lire("1", "/AB_NEGATIF").andExpect(status().isNotFound());
        lire("1", "").andExpect(status().isOk()).andExpect(jsonPath("$.stocks.length()").value(0));
        assertThat(stockRepository.count()).isZero();
    }

    @Test
    void sans_identite_401_et_mauvais_role_403() throws Exception {
        String corps = "{\"quantitePoches\":1,\"seuilAlerte\":1}";
        mockMvc.perform(put("/api/stocks/me/O_NEGATIF").contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/stocks/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(avecIdentite(get("/api/stocks/me"), "x", "CENTRE")).andExpect(status().isUnauthorized());
        for (String role : new String[] {"DONNEUR", "ADMIN"}) {
            mockMvc.perform(avecIdentite(put("/api/stocks/me/O_NEGATIF")
                            .contentType(MediaType.APPLICATION_JSON).content(corps), "1", role))
                    .andExpect(status().isForbidden());
            mockMvc.perform(avecIdentite(get("/api/stocks/me/alertes"), "1", role)).andExpect(status().isForbidden());
        }
        assertThat(stockRepository.count()).isZero();
    }

    @Test
    void validation_400_groupe_inconnu_negatifs_absents_et_json_invalide() throws Exception {
        creerFiche("1").andExpect(status().isCreated());
        definir("1", "O+", "{\"quantitePoches\":1,\"seuilAlerte\":1}").andExpect(status().isBadRequest());
        definir("1", "o_negatif", "{\"quantitePoches\":1,\"seuilAlerte\":1}").andExpect(status().isBadRequest());
        definir("1", "O_NEGATIF", "{\"quantitePoches\":-1,\"seuilAlerte\":1}").andExpect(status().isBadRequest());
        definir("1", "O_NEGATIF", "{\"quantitePoches\":1,\"seuilAlerte\":-1}").andExpect(status().isBadRequest());
        definir("1", "O_NEGATIF", "{\"quantitePoches\":100001,\"seuilAlerte\":1}").andExpect(status().isBadRequest());
        definir("1", "O_NEGATIF", "{\"seuilAlerte\":1}").andExpect(status().isBadRequest());
        definir("1", "O_NEGATIF", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs.length()").value(2));
        definir("1", "O_NEGATIF", "{\"quantitePoches\":\"beaucoup\",\"seuilAlerte\":1}").andExpect(status().isBadRequest());
        definir("1", "O_NEGATIF", "{pas du json").andExpect(status().isBadRequest());
        lire("1", "/XYZ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("A_POSITIF"),
                        org.hamcrest.Matchers.containsString("AB_NEGATIF"),
                        org.hamcrest.Matchers.containsString("O_NEGATIF"))));
        assertThat(stockRepository.count()).isZero();
    }

    @Test
    void zero_est_accepte_et_les_8_groupes_sont_geres() throws Exception {
        creerFiche("1").andExpect(status().isCreated());
        for (GroupeSanguin g : GroupeSanguin.values()) {
            definir("1", g.name(), "{\"quantitePoches\":0,\"seuilAlerte\":0}").andExpect(status().isCreated());
        }
        assertThat(stockRepository.count()).isEqualTo(8);
        lire("1", "").andExpect(jsonPath("$.nombreGroupesEnAlerte").value(0));
        lire("1", "/alertes").andExpect(jsonPath("$.length()").value(0));
    }
}
