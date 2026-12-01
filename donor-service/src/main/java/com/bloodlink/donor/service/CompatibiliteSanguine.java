package com.bloodlink.donor.service;

import java.util.List;
import java.util.Map;

/**
 * Compatibilite des globules rouges [SCRUM-248] : pour chaque groupe RECEVEUR, les groupes DONNEURS compatibles.
 * Meme table que le matching-service.
 */
final class CompatibiliteSanguine {

    private static final Map<String, List<String>> DONNEURS_COMPATIBLES = Map.of(
            "O_NEGATIF", List.of("O_NEGATIF"),
            "O_POSITIF", List.of("O_NEGATIF", "O_POSITIF"),
            "A_NEGATIF", List.of("O_NEGATIF", "A_NEGATIF"),
            "A_POSITIF", List.of("O_NEGATIF", "O_POSITIF", "A_NEGATIF", "A_POSITIF"),
            "B_NEGATIF", List.of("O_NEGATIF", "B_NEGATIF"),
            "B_POSITIF", List.of("O_NEGATIF", "O_POSITIF", "B_NEGATIF", "B_POSITIF"),
            "AB_NEGATIF", List.of("O_NEGATIF", "A_NEGATIF", "B_NEGATIF", "AB_NEGATIF"),
            "AB_POSITIF", List.of("O_NEGATIF", "O_POSITIF", "A_NEGATIF", "A_POSITIF",
                    "B_NEGATIF", "B_POSITIF", "AB_NEGATIF", "AB_POSITIF"));

    private CompatibiliteSanguine() {
    }

    /** Groupes (noms longs) qui peuvent donner au receveur (nom long). */
    static List<String> donneursCompatibles(String receveur) {
        return DONNEURS_COMPATIBLES.get(receveur);
    }
}
