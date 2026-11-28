package com.bloodlink.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bloodlink.auth.dto.CompteCentreResponse;
import com.bloodlink.auth.exception.CompteCentreIntrouvableException;
import com.bloodlink.auth.exception.GlobalExceptionHandler;
import com.bloodlink.auth.service.AdminCentreService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** /api/admin/centres : reserve au role ADMIN (403 sinon) [SCRUM-251]. */
class AdminCentreControllerTest {

    private final AdminCentreService service = mock(AdminCentreService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AdminCentreController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private static final String CENTRE_JSON = """
            {"nom":"Centre Fes","email":"contact@centrefes.ma","adresse":"Avenue Hassan II","ville":"Fes",
             "latitude":34.03,"longitude":-5.0}""";

    private static CompteCentreResponse reponse(boolean actif) {
        return new CompteCentreResponse(5L, "Centre Rabat", "rabat@bloodlink.ma", "Rabat", "Rue 1", actif, true);
    }

    @Test
    void sansRoleOnRecoit403() throws Exception {
        mvc.perform(get("/api/admin/centres")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void unCentreOuUnDonneurRecoit403() throws Exception {
        mvc.perform(get("/api/admin/centres").header("X-User-Role", "CENTRE")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/admin/centres/5/desactiver").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/centres").header("X-User-Role", "CENTRE")
                        .contentType(MediaType.APPLICATION_JSON).content(CENTRE_JSON))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void lAdminVoitLaListeDesCentres() throws Exception {
        when(service.lister()).thenReturn(List.of(reponse(true)));

        mvc.perform(get("/api/admin/centres").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nom").value("Centre Rabat"))
                .andExpect(jsonPath("$[0].ville").value("Rabat"))
                .andExpect(jsonPath("$[0].actif").value(true));
    }

    @Test
    void lAdminCreeUnCentre() throws Exception {
        when(service.creer(any())).thenReturn(
                new CompteCentreResponse(9L, "Centre Fes", "contact@centrefes.ma", "Fes", "Avenue Hassan II", true, false));

        mvc.perform(post("/api/admin/centres").header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(CENTRE_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ville").value("Fes"))
                .andExpect(jsonPath("$.emailVerifie").value(false));
    }

    @Test
    void uneCreationIncompleteEstRefusee() throws Exception {
        mvc.perform(post("/api/admin/centres").header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nom\":\"Centre Fes\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void lAdminDesactiveEtReactiveUnCentre() throws Exception {
        when(service.changerStatut(5L, false)).thenReturn(reponse(false));
        when(service.changerStatut(5L, true)).thenReturn(reponse(true));

        mvc.perform(patch("/api/admin/centres/5/desactiver").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false));
        mvc.perform(patch("/api/admin/centres/5/reactiver").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(true));
    }

    @Test
    void lAdminRenvoieLeLienDActivation() throws Exception {
        mvc.perform(post("/api/admin/centres/5/renvoyer-activation").header("X-User-Role", "ADMIN"))
                .andExpect(status().isAccepted());
        verify(service).renvoyerActivation(5L);
    }

    @Test
    void unCentreInconnuDonne404() throws Exception {
        when(service.changerStatut(99L, false)).thenThrow(new CompteCentreIntrouvableException(99L));

        mvc.perform(patch("/api/admin/centres/99/desactiver").header("X-User-Role", "ADMIN"))
                .andExpect(status().isNotFound());
    }
}
