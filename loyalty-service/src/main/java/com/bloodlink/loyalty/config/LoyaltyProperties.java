package com.bloodlink.loyalty.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Parametres des points de fidelite (application.yaml, prefixe "loyalty") [SCRUM-81].
 * Valeurs par defaut : 100 points par don, ARGENT a 500 points, OR a 1500 points.
 */
@ConfigurationProperties(prefix = "loyalty")
public record LoyaltyProperties(
        @DefaultValue("100") int pointsParDon,
        @DefaultValue Niveaux niveaux) {

    public LoyaltyProperties {
        if (pointsParDon < 1) {
            throw new IllegalArgumentException("loyalty.points-par-don doit etre superieur ou egal a 1");
        }
        if (niveaux.argentSeuil() < 1 || niveaux.orSeuil() <= niveaux.argentSeuil()) {
            throw new IllegalArgumentException("loyalty.niveaux : il faut 1 <= argent-seuil < or-seuil");
        }
    }

    public record Niveaux(
            @DefaultValue("500") int argentSeuil,
            @DefaultValue("1500") int orSeuil) {
    }
}
