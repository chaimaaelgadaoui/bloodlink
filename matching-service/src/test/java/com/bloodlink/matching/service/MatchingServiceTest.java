package com.bloodlink.matching.service;

import com.bloodlink.matching.client.DonneurDto;
import com.bloodlink.matching.domain.GroupeSanguin;
import com.bloodlink.matching.event.DemandeCreeeEvent;
import com.bloodlink.matching.event.DonneursTrouvesEvent.DonneurTrouve;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static com.bloodlink.matching.domain.GroupeSanguin.*;
import static org.assertj.core.api.Assertions.assertThat;

class MatchingServiceTest {

    // Demande depuis Casablanca ; points proches : ~2.3 km et ~4.5 km ; Rabat : ~85 km
    private static final double LAT = 33.5731, LON = -7.5898;
    private static final double PROCHE_LAT = 33.5850, PROCHE_LON = -7.6100;
    private final LocalDate today = LocalDate.now();

    private DemandeCreeeEvent demande(String groupe) {
        return new DemandeCreeeEvent("e1", 1L, 3L, groupe, 2, "CRITIQUE", LAT, LON, LocalDateTime.now());
    }

    /** Donneur de 30 ans, 70 kg. */
    private DonneurDto donneur(long id, String groupe, double lat, double lon, LocalDate dernierDon, String statut) {
        return new DonneurDto(id, groupe, lat, lon, dernierDon, statut, today.minusYears(30), 70.0);
    }

    private MatchingService service(List<DonneurDto> candidats, double rayonKm) {
        return new MatchingService(groupes -> candidats, rayonKm, 56);
    }

    @Test
    void ne_garde_que_les_donneurs_compatibles_eligibles_et_dans_le_rayon() {
        List<DonneurDto> candidats = List.of(
                donneur(1L, "O_NEGATIF", 33.5500, -7.5500, null, "ELIGIBLE"),                 // ~4.5 km -> retenu
                donneur(2L, "A_POSITIF", PROCHE_LAT, PROCHE_LON, today.minusDays(90), "ELIGIBLE"), // ~2.3 km -> retenu
                donneur(3L, "B_POSITIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE"),           // incompatible
                donneur(4L, "O_POSITIF", PROCHE_LAT, PROCHE_LON, today.minusDays(20), "ELIGIBLE"), // don trop récent
                donneur(5L, "A_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "NON_ELIGIBLE"),       // non éligible
                donneur(6L, "O_POSITIF", 34.0209, -6.8416, null, "ELIGIBLE")                  // Rabat : trop loin
        );

        List<DonneurTrouve> resultat = service(candidats, 10).trouverDonneurs(demande("A_POSITIF"));

        assertThat(resultat).extracting(DonneurTrouve::donneurId).containsExactly(2L, 1L);
        assertThat(resultat).extracting(DonneurTrouve::distanceKm).isSorted();
    }

    @Test
    void pour_o_negatif_seul_un_donneur_o_negatif_est_retenu() {
        List<DonneurDto> candidats = List.of(
                donneur(1L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE"),
                donneur(2L, "O_POSITIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE"));

        assertThat(service(candidats, 10).trouverDonneurs(demande("O_NEGATIF")))
                .extracting(DonneurTrouve::donneurId).containsExactly(1L);
    }

    @Test
    void le_donneur_redevient_eligible_apres_56_jours() {
        List<DonneurDto> candidats = List.of(
                donneur(1L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, today.minusDays(56), "ELIGIBLE"),
                donneur(2L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, today.minusDays(55), "ELIGIBLE"));

        assertThat(service(candidats, 10).trouverDonneurs(demande("O_NEGATIF")))
                .extracting(DonneurTrouve::donneurId).containsExactly(1L);
    }

    @Test
    void exclut_statut_ineligible_age_et_poids_hors_limites() {
        List<DonneurDto> candidats = List.of(
                new DonneurDto(1L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE", today.minusYears(30), 70.0),   // OK
                new DonneurDto(2L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "INELIGIBLE", today.minusYears(30), 70.0), // statut
                new DonneurDto(3L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE", today.minusYears(17), 70.0),   // 17 ans
                new DonneurDto(4L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE", today.minusYears(70), 70.0),   // 70 ans
                new DonneurDto(5L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE", today.minusYears(30), 45.0));  // 45 kg

        assertThat(service(candidats, 10).trouverDonneurs(demande("O_NEGATIF")))
                .extracting(DonneurTrouve::donneurId).containsExactly(1L);
    }

    @Test
    void accepte_le_format_court_du_groupe_sanguin() {
        List<DonneurDto> candidats = List.of(donneur(1L, "O-", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE"));

        assertThat(service(candidats, 10).trouverDonneurs(demande("O_NEGATIF")))
                .extracting(DonneurTrouve::donneurId).containsExactly(1L);
    }

    @Test
    void le_rayon_est_configurable() {
        List<DonneurDto> rabat = List.of(donneur(6L, "O_NEGATIF", 34.0209, -6.8416, null, "ELIGIBLE"));

        assertThat(service(rabat, 10).trouverDonneurs(demande("O_NEGATIF"))).isEmpty();
        assertThat(service(rabat, 100).trouverDonneurs(demande("O_NEGATIF"))).hasSize(1);
    }

    @Test
    void demande_au_donor_service_uniquement_les_groupes_compatibles() {
        AtomicReference<Set<GroupeSanguin>> demandes = new AtomicReference<>();
        MatchingService service = new MatchingService(groupes -> { demandes.set(groupes); return List.of(); }, 10, 56);

        service.trouverDonneurs(demande("O_NEGATIF"));
        assertThat(demandes.get()).containsExactly(O_NEGATIF);

        service.trouverDonneurs(demande("AB_POSITIF"));
        assertThat(demandes.get()).hasSize(8);
    }

    @Test
    void donor_service_indisponible_renvoie_une_liste_vide() {
        MatchingService service = new MatchingService(groupes -> { throw new RuntimeException("connexion refusée"); }, 10, 56);
        assertThat(service.trouverDonneurs(demande("O_NEGATIF"))).isEmpty();
    }

    @Test
    void demande_sans_position_renvoie_une_liste_vide() {
        var sansPosition = new DemandeCreeeEvent("e2", 2L, 3L, "O_NEGATIF", 1, "NORMAL", null, null, LocalDateTime.now());
        List<DonneurDto> candidats = List.of(donneur(1L, "O_NEGATIF", PROCHE_LAT, PROCHE_LON, null, "ELIGIBLE"));
        assertThat(service(candidats, 10).trouverDonneurs(sansPosition)).isEmpty();
    }
}