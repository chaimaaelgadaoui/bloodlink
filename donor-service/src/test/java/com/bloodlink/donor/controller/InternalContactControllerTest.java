package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonneurContactResponse;
import com.bloodlink.donor.service.ContactDonneurService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Endpoints internes des coordonnees : bonne route, bon identifiant, refus des appels d'utilisateurs. */
class InternalContactControllerTest {

    private final ContactDonneurService service = mock(ContactDonneurService.class);
    private final InternalContactController controller = new InternalContactController(service);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
    private final DonneurContactResponse sara =
            new DonneurContactResponse(5L, 17L, "Sara", "sara@example.com", "+212600123456", "O-");

    @Test
    @DisplayName("GET /internal/donors/by-user/17/contact : recherche par COMPTE")
    void routeParCompte() throws Exception {
        when(service.parCompte(17L)).thenReturn(sara);

        mvc.perform(get("/internal/donors/by-user/17/contact"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.donneurId").value(5))
                .andExpect(jsonPath("$.utilisateurId").value(17))
                .andExpect(jsonPath("$.groupeSanguin").value("O-"));
        verify(service, never()).parProfil(any());
    }

    @Test
    @DisplayName("GET /internal/donors/5/contact : recherche par PROFIL")
    void routeParProfil() throws Exception {
        when(service.parProfil(5L)).thenReturn(sara);

        mvc.perform(get("/internal/donors/5/contact")).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("sara@example.com"));
        verify(service, never()).parCompte(any());
    }

    @Test
    @DisplayName("Securite : appel avec les en-tetes de la gateway (utilisateur) -> 403, rien n'est lu")
    void appelDUnUtilisateurRefuse() {
        ResponseStatusException e1 = assertThrows(ResponseStatusException.class,
                () -> controller.parCompte(17L, "17", "DONNEUR"));
        ResponseStatusException e2 = assertThrows(ResponseStatusException.class,
                () -> controller.parProfil(5L, null, "CENTRE"));

        assertEquals(HttpStatus.FORBIDDEN, e1.getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, e2.getStatusCode());
        verify(service, never()).parCompte(any());
        verify(service, never()).parProfil(any());
    }
}
