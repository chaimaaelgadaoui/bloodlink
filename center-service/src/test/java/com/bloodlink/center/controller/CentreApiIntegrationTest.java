package com.bloodlink.center.controller;

import com.bloodlink.center.repository.CentreRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API de la fiche centre [SCRUM-66] contre un PostgreSQL temporaire (Testcontainers). */
@SpringBootTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
@Import(CentreApiIntegrationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional
class CentreApiIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("center_api_test")
                    .withReuse(false);
        }
    }

    private static final String CORPS_VALIDE = """
            {"nom":"Centre Nord","adresse":"1 rue A","latitude":33.57,"longitude":-7.59,"telephone":"+212 600-000000"}""";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CentreRepository centreRepository;

    private MockHttpServletRequestBuilder putMe(String userId, String role, String corps) {
        MockHttpServletRequestBuilder b = put("/api/centers/me").contentType(MediaType.APPLICATION_JSON).content(corps);
        if (userId != null) {
            b.header("X-User-Id", userId);
        }
        if (role != null) {
            b.header("X-User-Role", role);
        }
        return b;
    }

    @Test
    void put_cree_201_puis_modifie_200_avec_le_meme_id() throws Exception {
        mockMvc.perform(putMe("1", "CENTRE", CORPS_VALIDE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.nom").value("Centre Nord"))
                .andExpect(jsonPath("$.latitude").value(33.57))
                .andExpect(jsonPath("$.longitude").value(-7.59))
                .andExpect(jsonPath("$.utilisateurId").doesNotExist());

        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"Centre Nord 2\",\"adresse\":\"2 rue B\",\"latitude\":34.0,\"longitude\":-6.8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Centre Nord 2"))
                .andExpect(jsonPath("$.latitude").value(34.0));

        assertThat(centreRepository.count()).isEqualTo(1);
        mockMvc.perform(get("/api/centers/me").header("X-User-Id", "1").header("X-User-Role", "CENTRE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adresse").value("2 rue B"));
    }

    @Test
    void un_centre_ne_modifie_pas_la_fiche_d_un_autre() throws Exception {
        mockMvc.perform(putMe("1", "CENTRE", CORPS_VALIDE)).andExpect(status().isCreated());
        mockMvc.perform(putMe("2", "CENTRE",
                        "{\"nom\":\"Autre\",\"adresse\":\"3 rue C\",\"latitude\":1.0,\"longitude\":1.0}"))
                .andExpect(status().isCreated());

        assertThat(centreRepository.count()).isEqualTo(2);
        assertThat(centreRepository.findByUtilisateurId(1L).orElseThrow().getNom()).isEqualTo("Centre Nord");
        assertThat(centreRepository.findByUtilisateurId(2L).orElseThrow().getNom()).isEqualTo("Autre");
    }

    @Test
    void get_me_sans_fiche_404() throws Exception {
        mockMvc.perform(get("/api/centers/me").header("X-User-Id", "9").header("X-User-Role", "CENTRE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void lecture_par_id_et_liste_ouvertes_a_tout_utilisateur_authentifie() throws Exception {
        String reponse = mockMvc.perform(putMe("1", "CENTRE", CORPS_VALIDE))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(reponse.replaceAll(".*\"id\":(\\d+).*", "$1"));

        mockMvc.perform(get("/api/centers/" + id).header("X-User-Id", "50").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Centre Nord"));
        mockMvc.perform(get("/api/centers").header("X-User-Id", "50").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/centers/999999").header("X-User-Id", "50"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/centers/abc").header("X-User-Id", "50"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sans_identite_401_et_mauvais_role_403() throws Exception {
        mockMvc.perform(putMe(null, null, CORPS_VALIDE)).andExpect(status().isUnauthorized());
        mockMvc.perform(putMe("x", "CENTRE", CORPS_VALIDE)).andExpect(status().isUnauthorized());
        mockMvc.perform(putMe("1", "DONNEUR", CORPS_VALIDE)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/centers/me").header("X-User-Id", "1").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/centers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/centers/1")).andExpect(status().isUnauthorized());
        assertThat(centreRepository.count()).isZero();
    }

    @Test
    void validation_400_latitude_longitude_et_champs_obligatoires() throws Exception {
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":91,\"longitude\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":-90.1,\"longitude\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":0,\"longitude\":-181}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":0,\"longitude\":180.5}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(putMe("1", "CENTRE", "{\"nom\":\"\",\"adresse\":\" \",\"latitude\":0,\"longitude\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs.length()").value(2));
        mockMvc.perform(putMe("1", "CENTRE", "{\"nom\":\"N\",\"adresse\":\"A\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs.length()").value(2));
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":0,\"longitude\":0,\"telephone\":\"abc\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(putMe("1", "CENTRE", "{pas du json"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":\"texte\",\"longitude\":0}"))
                .andExpect(status().isBadRequest());
        assertThat(centreRepository.count()).isZero();
    }

    @Test
    void limites_exactes_acceptees() throws Exception {
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":90,\"longitude\":180}"))
                .andExpect(status().isCreated());
        mockMvc.perform(putMe("1", "CENTRE",
                        "{\"nom\":\"N\",\"adresse\":\"A\",\"latitude\":-90,\"longitude\":-180}"))
                .andExpect(status().isOk());
    }
}
