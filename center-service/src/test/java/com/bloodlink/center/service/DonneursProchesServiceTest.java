package com.bloodlink.center.service;

import com.bloodlink.center.client.Appelant;
import com.bloodlink.center.client.DonneurProche;
import com.bloodlink.center.client.DonneursProchesClient;
import com.bloodlink.center.dto.CentreResponse;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.exception.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Donneurs proches du centre connecte [SCRUM-248]. Sans base ni Spring : fiche centre et donor-service simules. */
class DonneursProchesServiceTest {

    private final CentreService centreService = mock(CentreService.class);
    private final DonneursProchesClient client = mock(DonneursProchesClient.class);
    private final DonneursProchesService service = new DonneursProchesService(centreService, client);

    private static CentreResponse centre() {
        return new CentreResponse(1L, "CRTS Casablanca", "Quartier des Hopitaux", 33.5779, -7.6185, "+212 522 00 00 00");
    }

    @Test
    @DisplayName("La recherche part de la position de la fiche du centre, avec le rayon demande")
    void rechercheDepuisLaFicheDuCentre() {
        DonneurProche donneur = new DonneurProche(3L, "Mehdi", "+212 600 00 00 00", "O_POSITIF",
                33.58, -7.62, "ELIGIBLE", 0.6);
        when(centreService.maFiche(5L)).thenReturn(centre());
        when(client.trouver(33.5779, -7.6185, 20, GroupeSanguin.A_POSITIF, true, new Appelant(5L, "203.0.113.10"))).thenReturn(List.of(donneur));

        assertEquals(List.of(donneur), service.donneursProches(5L, 20, GroupeSanguin.A_POSITIF, true, "203.0.113.10"));
        verify(client).trouver(33.5779, -7.6185, 20, GroupeSanguin.A_POSITIF, true, new Appelant(5L, "203.0.113.10"));
    }

    @Test
    @DisplayName("Rayon nul, negatif ou superieur a 100 km : 400, sans appeler le donor-service")
    void rayonInvalide() {
        for (double rayon : new double[] {0, -1, 100.5}) {
            ApiException e = assertThrows(ApiException.class, () -> service.donneursProches(5L, rayon, null, false, null));
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        }
        verifyNoInteractions(client);
    }

    @Test
    @DisplayName("Compte sans fiche centre : l'erreur 404 du service est conservee")
    void ficheAbsente() {
        when(centreService.maFiche(9L)).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Fiche centre introuvable"));

        ApiException e = assertThrows(ApiException.class, () -> service.donneursProches(9L, 15, null, false, null));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        verifyNoInteractions(client);
    }

    @Test
    @DisplayName("donor-service indisponible : 503 propage")
    void donorServiceIndisponible() {
        when(centreService.maFiche(5L)).thenReturn(centre());
        when(client.trouver(33.5779, -7.6185, 15, null, false, new Appelant(5L, null)))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Service donneurs indisponible"));

        ApiException e = assertThrows(ApiException.class, () -> service.donneursProches(5L, 15, null, false, null));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
    }
}
