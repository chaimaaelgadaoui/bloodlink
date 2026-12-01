package com.bloodlink.donor.controller;

import com.bloodlink.donor.service.DonneursProchesService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Validation de l'endpoint interne des donneurs proches [SCRUM-248]. Sans base ni Spring. */
class InternalProximiteControllerTest {

    private final DonneursProchesService service = mock(DonneursProchesService.class);
    private final InternalProximiteController controller = new InternalProximiteController(service);

    @Test
    @DisplayName("Parametres valides : la recherche est deleguee au service")
    void parametresValides() {
        when(service.trouver(33.57, -7.59, 15, "O-", true)).thenReturn(List.of());

        assertEquals(List.of(), controller.proches(33.57, -7.59, 15, "O-", true));
        verify(service).trouver(33.57, -7.59, 15, "O-", true);
    }

    @Test
    @DisplayName("Rayon nul, negatif ou superieur a 100 km : 400")
    void rayonInvalide() {
        for (double rayon : new double[] {0, -5, 100.1, 5000}) {
            ResponseStatusException e = assertThrows(ResponseStatusException.class,
                    () -> controller.proches(33.57, -7.59, rayon, null, false));
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        }
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("Coordonnees hors du globe : 400")
    void coordonneesInvalides() {
        assertThrows(ResponseStatusException.class, () -> controller.proches(91, 0, 10, null, false));
        assertThrows(ResponseStatusException.class, () -> controller.proches(0, 181, 10, null, false));
        verifyNoInteractions(service);
    }
}
