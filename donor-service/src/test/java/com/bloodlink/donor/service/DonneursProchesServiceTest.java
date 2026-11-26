package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.DonneurProcheResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DonneurRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Recherche des donneurs proches [SCRUM-248]. Sans base ni Spring : la base est simulee. */
class DonneursProchesServiceTest {

    /** Centre de transfusion de Casablanca (coordonnees du jeu de donnees de test). */
    private static final double CASA_LAT = 33.5779;
    private static final double CASA_LON = -7.6185;

    private final DonneurRepository repository = mock(DonneurRepository.class);
    private final DonneursProchesService service = new DonneursProchesService(repository);

    private static Donneur donneur(long id, String nom, double latitude, double longitude) {
        Donneur d = new Donneur();
        d.setId(id);
        d.setNom(nom);
        d.setTelephone("+212 600 00 00 0" + id);
        d.setGroupeSanguin("O_POSITIF");
        d.setStatutEligibilite("ELIGIBLE");
        d.setLatitude(latitude);
        d.setLongitude(longitude);
        return d;
    }

    private void baseRenvoie(Donneur... donneurs) {
        when(repository.findByLatitudeBetweenAndLongitudeBetween(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(donneurs));
    }

    @Test
    @DisplayName("Haversine : Casablanca - Rabat, environ 87 km")
    void distanceCasablancaRabat() {
        double km = DonneursProchesService.distanceKm(CASA_LAT, CASA_LON, 34.0209, -6.8416);
        assertTrue(km > 85 && km < 95, "distance inattendue : " + km);
    }

    @Test
    @DisplayName("Meme point : distance nulle")
    void memePoint() {
        assertEquals(0.0, DonneursProchesService.distanceKm(CASA_LAT, CASA_LON, CASA_LAT, CASA_LON), 1e-9);
    }

    @Test
    @DisplayName("Les donneurs sont tries du plus proche au plus eloigne")
    void triesParDistance() {
        baseRenvoie(
                donneur(1, "Loin", CASA_LAT + 0.08, CASA_LON),
                donneur(2, "Tout pres", CASA_LAT + 0.005, CASA_LON),
                donneur(3, "Moyen", CASA_LAT + 0.04, CASA_LON));

        List<DonneurProcheResponse> resultat = service.trouver(CASA_LAT, CASA_LON, 15);

        assertEquals(List.of("Tout pres", "Moyen", "Loin"),
                resultat.stream().map(DonneurProcheResponse::nom).toList());
    }

    @Test
    @DisplayName("Un donneur dans le carre mais hors du cercle est ecarte")
    void horsDuCercle() {
        // Coin du carre de 10 km de cote : a environ 14 km du centre, donc hors d'un rayon de 10 km.
        double coinLat = CASA_LAT + 10.0 / 111.0 * 0.99;
        double coinLon = CASA_LON + 10.0 / (111.0 * Math.cos(Math.toRadians(CASA_LAT))) * 0.99;
        baseRenvoie(donneur(1, "Dans le coin", coinLat, coinLon), donneur(2, "Pres", CASA_LAT + 0.01, CASA_LON));

        List<DonneurProcheResponse> resultat = service.trouver(CASA_LAT, CASA_LON, 10);

        assertEquals(1, resultat.size());
        assertEquals("Pres", resultat.get(0).nom());
    }

    @Test
    @DisplayName("La reponse ne contient que les champs utiles a la carte, avec la distance arrondie")
    void champsEtDistance() {
        baseRenvoie(donneur(7, "Youssef", CASA_LAT + 0.0225, CASA_LON));

        DonneurProcheResponse r = service.trouver(CASA_LAT, CASA_LON, 15).get(0);

        assertEquals(7L, r.id());
        assertEquals("O_POSITIF", r.groupeSanguin());
        assertEquals("ELIGIBLE", r.statutEligibilite());
        assertEquals(2.5, r.distanceKm(), 0.1);
    }

    @Test
    @DisplayName("Aucun donneur dans le carre : liste vide")
    void aucunDonneur() {
        baseRenvoie();
        assertTrue(service.trouver(CASA_LAT, CASA_LON, 15).isEmpty());
    }
}
