package com.bloodlink.donor.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regles de validation du profil (erreurs 400) [SCRUM-62]. Sans Spring [SCRUM-89]. */
class ProfilRequestValidationTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final LocalDate TRENTE_ANS = LocalDate.now().minusYears(30);

    private static Set<String> champsEnErreur(ProfilRequest requete) {
        return VALIDATOR.validate(requete).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    @Test
    @DisplayName("1. Profil complet et correct : aucune erreur")
    void profilValide() {
        ProfilRequest requete = new ProfilRequest("Youssef Alaoui", "youssef@example.com", "0612345678", "O+",
                TRENTE_ANS, 75.0, 31.6295, -7.9811);
        assertTrue(champsEnErreur(requete).isEmpty());
    }

    @Test
    @DisplayName("2. Telephone non marocain : refuse")
    void telephoneInvalide() {
        ProfilRequest requete = new ProfilRequest("Youssef Alaoui", "youssef@example.com", "0512345678", "O+",
                TRENTE_ANS, 75.0, 31.6295, -7.9811);
        assertTrue(champsEnErreur(requete).contains("telephone"));
    }

    @Test
    @DisplayName("3. Groupe sanguin inconnu (C+) : refuse")
    void groupeSanguinInvalide() {
        ProfilRequest requete = new ProfilRequest("Youssef Alaoui", "youssef@example.com", "0612345678", "C+",
                TRENTE_ANS, 75.0, 31.6295, -7.9811);
        assertTrue(champsEnErreur(requete).contains("groupeSanguin"));
    }

    @Test
    @DisplayName("4. Moins de 50 kg : refuse")
    void poidsTropFaible() {
        ProfilRequest requete = new ProfilRequest("Youssef Alaoui", "youssef@example.com", "0612345678", "O+",
                TRENTE_ANS, 49.5, 31.6295, -7.9811);
        assertTrue(champsEnErreur(requete).contains("poids"));
    }

    @Test
    @DisplayName("5. 17 ans : refuse (18 a 65 ans)")
    void tropJeune() {
        ProfilRequest requete = new ProfilRequest("Youssef Alaoui", "youssef@example.com", "0612345678", "O+",
                LocalDate.now().minusYears(17), 75.0, 31.6295, -7.9811);
        assertTrue(champsEnErreur(requete).contains("ageValide"));
    }

    @Test
    @DisplayName("6. Email sans extension (nom@test) : refuse")
    void emailInvalide() {
        ProfilRequest requete = new ProfilRequest("Youssef Alaoui", "nom@test", "0612345678", "O+",
                TRENTE_ANS, 75.0, 31.6295, -7.9811);
        assertTrue(champsEnErreur(requete).contains("email"));
    }

    @Test
    @DisplayName("7. Coordonnees GPS hors limites : refuse")
    void gpsInvalide() {
        ProfilRequest requete = new ProfilRequest("Youssef Alaoui", "youssef@example.com", "0612345678", "O+",
                TRENTE_ANS, 75.0, 95.0, -7.9811);
        assertTrue(champsEnErreur(requete).contains("latitude"));
    }

    @Test
    @DisplayName("8. Champs obligatoires manquants : refuses")
    void champsManquants() {
        ProfilRequest requete = new ProfilRequest(null, null, null, null, null, null, null, null);
        Set<String> erreurs = champsEnErreur(requete);
        assertTrue(erreurs.containsAll(Set.of("nom", "email", "telephone", "groupeSanguin",
                "dateNaissance", "poids", "latitude", "longitude")));
    }
}