package com.bloodlink.center.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bloodlink.center.dto.CentreInterneResponse;
import com.bloodlink.center.exception.GlobalExceptionHandler;
import com.bloodlink.center.service.CentreInterneService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** /internal/centres : appelable par l'auth-service, refuse depuis la gateway (403) [SCRUM-251]. */
class InternalCentreControllerTest {

    private final CentreInterneService service = mock(CentreInterneService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalCentreController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private static final String CORPS = """
            {"utilisateurId":20,"nom":"Centre Fes","adresse":"Avenue Hassan II","ville":"Fes",
             "latitude":34.03,"longitude":-5.0,"telephone":"0535000000"}""";

    private static CentreInterneResponse fiche() {
        return new CentreInterneResponse(20L, "Centre Fes", "Avenue Hassan II", "Fes", 34.03, -5.0, "0535000000");
    }

    @Test
    void lAuthServiceCreeUneFiche() throws Exception {
        when(service.creer(any())).thenReturn(fiche());

        mvc.perform(post("/internal/centres").contentType(MediaType.APPLICATION_JSON).content(CORPS))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ville").value("Fes"));
    }

    @Test
    void unAppelPasseParLaGatewayEstRefuse() throws Exception {
        mvc.perform(post("/internal/centres").header("X-User-Role", "CENTRE")
                        .contentType(MediaType.APPLICATION_JSON).content(CORPS))
                .andExpect(status().isForbidden());
        mvc.perform(get("/internal/centres").header("X-User-Id", "2").param("utilisateurIds", "20"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void lAuthServiceLitLesFiches() throws Exception {
        when(service.lister(List.of(20L))).thenReturn(List.of(fiche()));

        mvc.perform(get("/internal/centres").param("utilisateurIds", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nom").value("Centre Fes"));
    }
}
