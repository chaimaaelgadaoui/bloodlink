package com.bloodlink.loyalty.config;

import com.bloodlink.loyalty.entity.NiveauFidelite;
import org.springframework.stereotype.Component;

/**
 * Regle unique "points cumules -> niveau" [SCRUM-81]. Seuils inclusifs :
 * pointsCumules >= or-seuil donne OR, >= argent-seuil donne ARGENT, sinon BRONZE.
 * Calcule sur les points CUMULES (jamais diminues), donc le niveau ne baisse pas quand le solde est depense.
 */
@Component
public class NiveauCalculateur {

    private final LoyaltyProperties proprietes;

    public NiveauCalculateur(LoyaltyProperties proprietes) {
        this.proprietes = proprietes;
    }

    public NiveauFidelite niveauPour(int pointsCumules) {
        if (pointsCumules >= proprietes.niveaux().orSeuil()) {
            return NiveauFidelite.OR;
        }
        if (pointsCumules >= proprietes.niveaux().argentSeuil()) {
            return NiveauFidelite.ARGENT;
        }
        return NiveauFidelite.BRONZE;
    }
}
