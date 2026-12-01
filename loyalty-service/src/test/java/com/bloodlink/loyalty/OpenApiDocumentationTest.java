package com.bloodlink.loyalty;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Documentation Swagger du loyalty-service [SCRUM-97] : interface accessible et endpoints documentes. */
@SpringBootTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
@Import(OpenApiDocumentationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OpenApiDocumentationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16-alpine");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void swaggerUi_estAccessible() throws Exception {
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void chaqueEndpoint_aUnResumeEtSesReponses() throws Exception {
        var documentation = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("BloodLink - loyalty-service"));
        for (String[] route : new String[][] {
                {"/api/loyalty/recompenses", "get"},
                {"/api/loyalty/recompenses", "post"},
                {"/api/loyalty/recompenses/{id}", "get"},
                {"/api/loyalty/recompenses/{id}", "put"},
                {"/api/loyalty/partenaires", "get"},
                {"/api/loyalty/partenaires", "post"},
                {"/api/loyalty/codes/{code}", "get"},
                {"/api/loyalty/codes/{code}/utiliser", "post"},
                {"/api/loyalty/mes-points", "get"},
                {"/api/loyalty/echanges", "post"},
                {"/api/loyalty/mes-echanges", "get"},
        }) {
            String operation = "$.paths['" + route[0] + "']." + route[1];
            documentation.andExpect(jsonPath(operation + ".summary").isNotEmpty())
                    .andExpect(jsonPath(operation + ".responses['401']").exists());
        }
    }
}
