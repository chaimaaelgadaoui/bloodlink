package com.bloodlink.loyalty.config;

import com.bloodlink.loyalty.entity.NiveauFidelite;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NiveauCalculateurTest {

    private final NiveauCalculateur calculateur =
            new NiveauCalculateur(new LoyaltyProperties(100, new LoyaltyProperties.Niveaux(500, 1500)));

    @Test
    void niveauChangeExactementAuSeuil_inclusif() {
        assertThat(calculateur.niveauPour(0)).isEqualTo(NiveauFidelite.BRONZE);
        assertThat(calculateur.niveauPour(100)).isEqualTo(NiveauFidelite.BRONZE);
        assertThat(calculateur.niveauPour(499)).isEqualTo(NiveauFidelite.BRONZE);
        assertThat(calculateur.niveauPour(500)).isEqualTo(NiveauFidelite.ARGENT);
        assertThat(calculateur.niveauPour(501)).isEqualTo(NiveauFidelite.ARGENT);
        assertThat(calculateur.niveauPour(1499)).isEqualTo(NiveauFidelite.ARGENT);
        assertThat(calculateur.niveauPour(1500)).isEqualTo(NiveauFidelite.OR);
        assertThat(calculateur.niveauPour(Integer.MAX_VALUE)).isEqualTo(NiveauFidelite.OR);
    }

    @Test
    void seuilsConfigurables() {
        NiveauCalculateur autre = new NiveauCalculateur(new LoyaltyProperties(10, new LoyaltyProperties.Niveaux(20, 30)));

        assertThat(autre.niveauPour(19)).isEqualTo(NiveauFidelite.BRONZE);
        assertThat(autre.niveauPour(20)).isEqualTo(NiveauFidelite.ARGENT);
        assertThat(autre.niveauPour(29)).isEqualTo(NiveauFidelite.ARGENT);
        assertThat(autre.niveauPour(30)).isEqualTo(NiveauFidelite.OR);
    }

    @Test
    void configurationIncoherente_estRefusee() {
        assertThatThrownBy(() -> new LoyaltyProperties(0, new LoyaltyProperties.Niveaux(500, 1500)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoyaltyProperties(100, new LoyaltyProperties.Niveaux(1500, 500)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoyaltyProperties(100, new LoyaltyProperties.Niveaux(500, 500)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoyaltyProperties(100, new LoyaltyProperties.Niveaux(0, 500)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
