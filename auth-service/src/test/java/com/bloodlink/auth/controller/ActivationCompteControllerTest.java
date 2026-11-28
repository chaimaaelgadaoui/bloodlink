package com.bloodlink.auth.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bloodlink.auth.exception.ActivationInvalideException;
import com.bloodlink.auth.exception.GlobalExceptionHandler;
import com.bloodlink.auth.service.ActivationCompteService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** POST /api/auth/activer-compte : le centre choisit son mot de passe [SCRUM-251]. */
class ActivationCompteControllerTest {

    private final ActivationCompteService service = mock(ActivationCompteService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ActivationCompteController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private static String corps(String motDePasse) {
        return "{\"token\":\"jeton-test\",\"password\":\"" + motDePasse + "\"}";
    }

    @Test
    void unLienValableActiveLeCompte() throws Exception {
        mvc.perform(post("/api/auth/activer-compte").contentType(MediaType.APPLICATION_JSON).content(corps("Idammen2026!")))
                .andExpect(status().isOk());
        verify(service).activer("jeton-test", "Idammen2026!");
    }

    @Test
    void unMotDePasseTropFaibleEstRefuse() throws Exception {
        mvc.perform(post("/api/auth/activer-compte").contentType(MediaType.APPLICATION_JSON).content(corps("faible")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void unLienInvalideDonne400() throws Exception {
        doThrow(new ActivationInvalideException("Lien d'activation invalide ou deja utilise"))
                .when(service).activer("jeton-test", "Idammen2026!");

        mvc.perform(post("/api/auth/activer-compte").contentType(MediaType.APPLICATION_JSON).content(corps("Idammen2026!")))
                .andExpect(status().isBadRequest());
    }
}
