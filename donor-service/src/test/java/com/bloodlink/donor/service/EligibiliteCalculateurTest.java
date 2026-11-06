package com.bloodlink.donor.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests unitaires des regles d'eligibilite [SCRUM-72]. Aucune base ni Spring : calcul pur. */
class EligibiliteCalculateurTest {

    /** Date du jour fixe : les tests donnent toujours le meme resultat. */
    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 6);
    private static final LocalDate NE_IL_Y_A_30_ANS = AUJOURDHUI.minusYears(30);

    private final EligibiliteCalculateur calculateur = new EligibiliteCalculateur(18, 65, 50, 56);

    private EligibiliteCalculateur.Resultat calculer(LocalDate naissance, double poids, LocalDate dernierDon) {
        return calculateur.calculer(naissance, poids, dernierDon, AUJOURDHUI);
    }

    @Test
    @DisplayName("1. 30 ans, 70 kg, jamais donne : eligible")
    void donneurValideJamaisDonne() {
        var r = calculer(NE_IL_Y_A_30_ANS, 70, null);
        assertTrue(r.eligible());
        assertEquals(EligibiliteCalculateur.ELIGIBLE, r.statut());
        assertEquals(AUJOURDHUI, r.dateEligibilite());
        assertTrue(r.raisons().isEmpty());
    }

    @Test
    @DisplayName("2. Critere d'acceptation : don il y a 20 jours -> non eligible")
    void donRecentNonEligible() {
        LocalDate dernierDon = AUJOURDHUI.minusDays(20);
        var r = calculer(NE_IL_Y_A_30_ANS, 70, dernierDon);
        assertFalse(r.eligible());
        assertEquals(EligibiliteCalculateur.NON_ELIGIBLE, r.statut());
        assertEquals(dernierDon.plusDays(56), r.dateEligibilite());
        assertEquals(1, r.raisons().size());
    }

    @Test
    @DisplayName("3. Don il y a 55 jours (veille du delai) : non eligible")
    void veilleDuDelai() {
        assertFalse(calculer(NE_IL_Y_A_30_ANS, 70, AUJOURDHUI.minusDays(55)).eligible());
    }

    @Test
    @DisplayName("4. Don il y a pile 56 jours : eligible")
    void delaiPileAtteint() {
        assertTrue(calculer(NE_IL_Y_A_30_ANS, 70, AUJOURDHUI.minusDays(56)).eligible());
    }

    @Test
    @DisplayName("5. 17 ans : non eligible, eligible le jour de ses 18 ans")
    void tropJeune() {
        LocalDate naissance = AUJOURDHUI.minusYears(17);
        var r = calculer(naissance, 60, null);
        assertFalse(r.eligible());
        assertEquals(naissance.plusYears(18), r.dateEligibilite());
    }

    @Test
    @DisplayName("6. 18 ans aujourd'hui : eligible")
    void dixHuitAnsPile() {
        assertTrue(calculer(AUJOURDHUI.minusYears(18), 60, null).eligible());
    }

    @Test
    @DisplayName("7. 66 ans : non eligible, aucune date previsible")
    void tropAge() {
        var r = calculer(AUJOURDHUI.minusYears(66), 70, null);
        assertFalse(r.eligible());
        assertNull(r.dateEligibilite());
    }

    @Test
    @DisplayName("8. 65 ans : eligible")
    void soixanteCinqAns() {
        assertTrue(calculer(AUJOURDHUI.minusYears(65), 70, null).eligible());
    }

    @Test
    @DisplayName("9. 49,9 kg : non eligible, aucune date previsible")
    void tropLeger() {
        var r = calculer(NE_IL_Y_A_30_ANS, 49.9, null);
        assertFalse(r.eligible());
        assertNull(r.dateEligibilite());
    }

    @Test
    @DisplayName("10. 50 kg pile : eligible")
    void cinquanteKgPile() {
        assertTrue(calculer(NE_IL_Y_A_30_ANS, 50, null).eligible());
    }

    @Test
    @DisplayName("11. 17 ans ET don recent : 2 raisons, on garde la date la plus tardive")
    void plusieursRaisons() {
        LocalDate naissance = AUJOURDHUI.minusYears(17).minusMonths(11); // 18 ans dans 1 mois
        LocalDate dernierDon = AUJOURDHUI.minusDays(10);                 // eligible dans 46 jours
        var r = calculer(naissance, 60, dernierDon);
        assertFalse(r.eligible());
        assertEquals(2, r.raisons().size());
        assertEquals(dernierDon.plusDays(56), r.dateEligibilite());
    }

    @Test
    @DisplayName("12. Date de naissance manquante : non eligible")
    void dateNaissanceManquante() {
        var r = calculer(null, 70, null);
        assertFalse(r.eligible());
        assertNull(r.dateEligibilite());
    }

    @Test
    @DisplayName("13. Delai configure a 60 jours : don il y a 56 jours -> non eligible")
    void delaiConfigurable() {
        var calculateur60 = new EligibiliteCalculateur(18, 65, 50, 60);
        var r = calculateur60.calculer(NE_IL_Y_A_30_ANS, 70, AUJOURDHUI.minusDays(56), AUJOURDHUI);
        assertFalse(r.eligible());
    }
}