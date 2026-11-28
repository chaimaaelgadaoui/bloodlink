package com.bloodlink.auth.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bloodlink.auth.dto.CompteCentreResponse;
import com.bloodlink.auth.exception.CompteCentreIntrouvableException;
import com.bloodlink.auth.exception.GlobalExceptionHandler;
import com.bloodlink.auth.service.AdminCentreService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** /api/admin/centres : reserve au role ADMIN (403 sinon) [SCRUM-251]. */
class AdminCentreControllerTest {

    private final AdminCentreService service = mock(AdminCentreService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AdminCentreController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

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
        verifyNoInteractions(service);
    }

    @Test
    void lAdminVoitLaListeDesCentres() throws Exception {
        when(service.lister()).thenReturn(List.of(
                new CompteCentreResponse(5L, "Centre Rabat", "rabat@bloodlink.ma", true, true)));

        mvc.perform(get("/api/admin/centres").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nom").value("Centre Rabat"))
                .andExpect(jsonPath("$[0].actif").value(true));
    }

    @Test
    void lAdminDesactiveEtReactiveUnCentre() throws Exception {
        when(service.changerStatut(5L, false)).thenReturn(
                new CompteCentreResponse(5L, "Centre Rabat", "rabat@bloodlink.ma", false, true));
        when(service.changerStatut(5L, true)).thenReturn(
                new CompteCentreResponse(5L, "Centre Rabat", "rabat@bloodlink.ma", true, true));

        mvc.perform(patch("/api/admin/centres/5/desactiver").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false));
        mvc.perform(patch("/api/admin/centres/5/reactiver").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(true));
    }

    @Test
    void unCentreInconnuDonne404() throws Exception {
        when(service.changerStatut(99L, false)).thenThrow(new CompteCentreIntrouvableException(99L));

        mvc.perform(patch("/api/admin/centres/99/desactiver").header("X-User-Role", "ADMIN"))
                .andExpect(status().isNotFound());
    }
}
