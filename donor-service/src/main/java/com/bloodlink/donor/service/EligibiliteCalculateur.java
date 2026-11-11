package com.bloodlink.donor.service;

import com.bloodlink.donor.entity.Donneur;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Calcule l'eligibilite d'un donneur [SCRUM-72].
 * Regles : age, poids, delai depuis le dernier don.
 * Memes valeurs par defaut que matching-service (SCRUM-65) : 18-65 ans, 50 kg, 56 jours.
 * Calcul pur (pas d'acces a la base) : facile a tester.
 */
@Component
public class EligibiliteCalculateur {

    public static final String ELIGIBLE = "ELIGIBLE";
    public static final String NON_ELIGIBLE = "NON_ELIGIBLE";

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final int ageMin;
    private final int ageMax;
    private final double poidsMin;
    private final int delaiMinJours;

    public EligibiliteCalculateur(
            @Value("${bloodlink.eligibilite.age-min:18}") int ageMin,
            @Value("${bloodlink.eligibilite.age-max:65}") int ageMax,
            @Value("${bloodlink.eligibilite.poids-min:50}") double poidsMin,
            @Value("${bloodlink.eligibilite.delai-min-jours:56}") int delaiMinJours) {
        this.ageMin = ageMin;
        this.ageMax = ageMax;
        this.poidsMin = poidsMin;
        this.delaiMinJours = delaiMinJours;
    }

    /**
     * Resultat du calcul.
     * @param eligible        vrai si les 3 regles sont respectees
     * @param statut          ELIGIBLE ou NON_ELIGIBLE (valeur stockee dans Donneur)
     * @param dateEligibilite date a partir de laquelle le donneur pourra donner (null si imprevisible)
     * @param raisons         pourquoi le donneur n'est pas eligible (vide si eligible)
     */
    public record Resultat(boolean eligible, String statut, LocalDate dateEligibilite, List<String> raisons) {
    }

    public Resultat calculer(Donneur donneur, LocalDate aujourdhui) {
        return calculer(donneur.getDateNaissance(), donneur.getPoids(), donneur.getDateDernierDon(), aujourdhui);
    }

    public Resultat calculer(LocalDate dateNaissance, double poids, LocalDate dateDernierDon, LocalDate aujourdhui) {
        List<String> raisons = new ArrayList<>();
        LocalDate dateEligibilite = aujourdhui;
        boolean datePrevisible = true;

        // Regle 1 : age
        if (dateNaissance == null) {
            raisons.add("Date de naissance manquante");
            datePrevisible = false;
        } else {
            int age = Period.between(dateNaissance, aujourdhui).getYears();
            if (age < ageMin) {
                raisons.add("Age minimum : " + ageMin + " ans");
                dateEligibilite = plusTard(dateEligibilite, dateNaissance.plusYears(ageMin));
            } else if (age > ageMax) {
                raisons.add("Age maximum depasse : " + ageMax + " ans");
                datePrevisible = false;
            }
        }

        // Regle 2 : poids
        if (poids < poidsMin) {
            raisons.add("Poids minimum : " + (int) poidsMin + " kg");
            datePrevisible = false;
        }

        // Regle 3 : delai depuis le dernier don (le donneur redevient eligible le jour J+delai)
        if (dateDernierDon != null) {
            LocalDate prochainDon = dateDernierDon.plusDays(delaiMinJours);
            if (prochainDon.isAfter(aujourdhui)) {
                raisons.add("Delai de " + delaiMinJours + " jours depuis le dernier don non ecoule"
                        + " (prochain don possible le " + prochainDon.format(FORMAT) + ")");
                dateEligibilite = plusTard(dateEligibilite, prochainDon);
            }
        }

        boolean eligible = raisons.isEmpty();
        return new Resultat(
                eligible,
                eligible ? ELIGIBLE : NON_ELIGIBLE,
                datePrevisible ? dateEligibilite : null,
                List.copyOf(raisons));
    }

    public int getDelaiMinJours() {
        return delaiMinJours;
    }

    private static LocalDate plusTard(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }
}