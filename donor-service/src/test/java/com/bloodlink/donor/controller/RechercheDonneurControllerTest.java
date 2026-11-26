package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonneurRechercheResponse;
import com.bloodlink.donor.service.RechercheDonneurService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Securite de GET /api/donors : reserve aux appels entre services [SCRUM-244]. */
class RechercheDonneurControllerTest {

    private final RechercheDonneurService service = mock(RechercheDonneurService.class);
    private final RechercheDonneurController controller = new RechercheDonneurController(service);

    @Test
    @DisplayName("Securite : appel venant de la gateway (utilisateur connecte) -> 403, aucune recherche")
    void appelDepuisLaGateway() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> controller.rechercher(List.of("O-"), "2", "DONNEUR"));

        assertEquals(403, e.getStatusCode().value());
        verify(service, never()).rechercherParGroupes(anyList());
    }

    @Test
    @DisplayName("Securite : meme un CENTRE connecte passe par la gateway -> 403")
    void roleSeulBloque() {
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> controller.rechercher(List.of("O-"), null, "CENTRE")).getStatusCode().value());
    }

    @Test
    @DisplayName("Appel interne (matching-service, sans en-tete d'identite) : recherche effectuee")
    void appelInterne() {
        List<DonneurRechercheResponse> attendu = List.of(
                new DonneurRechercheResponse(2L, "O-", 33.57, -7.59, null, "ELIGIBLE", null, 70.0));
        when(service.rechercherParGroupes(List.of("O-"))).thenReturn(attendu);

        assertEquals(attendu, controller.rechercher(List.of("O-"), null, null));
    }

    @Test
    @DisplayName("?groupes=O-,O+ est decoupe en 2 groupes par Spring (format du ticket)")
    void virgulesDecoupees() throws Exception {
        when(service.rechercherParGroupes(anyList())).thenReturn(List.of());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        mvc.perform(get("/api/donors").param("groupes", "O-,O_POSITIF")).andExpect(status().isOk());

        verify(service).rechercherParGroupes(List.of("O-", "O_POSITIF"));
    }
}