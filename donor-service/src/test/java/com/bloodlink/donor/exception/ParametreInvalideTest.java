package com.bloodlink.donor.exception;

import com.bloodlink.donor.controller.AuditController;
import com.bloodlink.donor.service.AuditService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Un parametre du mauvais type renvoie 400, pas 500 (alerte du scan DAST OWASP ZAP) [SCRUM-263]. */
class ParametreInvalideTest {

    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AuditController(mock(AuditService.class)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("Date illisible dans ?depuis= -> 400 avec le nom du parametre")
    void dateIllisible() throws Exception {
        mvc.perform(get("/api/admin/audit/donneurs").param("depuis", "depuis")
                        .header("X-User-Id", "1").header("X-User-Role", "ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Parametre invalide : depuis"));
    }

    @Test
    @DisplayName("Identifiant non numerique dans ?donneurId= -> 400")
    void identifiantNonNumerique() throws Exception {
        mvc.perform(get("/api/admin/audit/donneurs").param("donneurId", "AAAA")
                        .header("X-User-Id", "1").header("X-User-Role", "ADMIN"))
                .andExpect(status().isBadRequest());
    }
}
