package com.bloodlink.donor.chiffrement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** Chiffrement AES-256-GCM des donnees des donneurs [SCRUM-102]. */
class ChiffrementDonneesTest {

    /** Cle generee pour le test : aucune cle ecrite dans le code. */
    private static String nouvelleCle() {
        byte[] octets = new byte[32];
        new SecureRandom().nextBytes(octets);
        return Base64.getEncoder().encodeToString(octets);
    }

    private final ChiffrementDonnees chiffrement = new ChiffrementDonnees(nouvelleCle());

    @Test
    void chiffrerPuisDechiffrerRedonneLaValeur() {
        String chiffre = chiffrement.chiffrer("0612345678");

        assertThat(chiffrement.dechiffrer(chiffre)).isEqualTo("0612345678");
    }

    @Test
    void deuxChiffrementsDeLaMemeValeurDonnentDeuxResultatsDifferents() {
        String premier = chiffrement.chiffrer("0612345678");
        String second = chiffrement.chiffrer("0612345678");

        assertThat(premier).isNotEqualTo(second); // IV aleatoire different a chaque fois
        assertThat(chiffrement.dechiffrer(premier)).isEqualTo(chiffrement.dechiffrer(second));
    }

    @Test
    void leResultatEstIllisible() {
        String chiffre = chiffrement.chiffrer("Youssef Alaoui");

        assertThat(chiffre).startsWith(ChiffrementDonnees.PREFIXE).doesNotContain("Youssef");
    }

    @Test
    void lesAccentsSontConserves() {
        assertThat(chiffrement.dechiffrer(chiffrement.chiffrer("Hélène Ait Ouahmane"))).isEqualTo("Hélène Ait Ouahmane");
    }

    @Test
    void nullResteNull() {
        assertThat(chiffrement.chiffrer(null)).isNull();
        assertThat(chiffrement.dechiffrer(null)).isNull();
    }

    @Test
    void uneDonneeAncienneEnClairEstRendueTelleQuelle() {
        // Avant la migration, la base contient encore des valeurs en clair (sans le prefixe v1:)
        assertThat(chiffrement.dechiffrer("0612345678")).isEqualTo("0612345678");
    }

    @Test
    void uneDonneeModifieeEstRefusee() {
        byte[] octets = Base64.getDecoder().decode(chiffrement.chiffrer("0612345678").substring(3));
        octets[octets.length - 1] ^= 1; // un seul bit change
        String alteree = ChiffrementDonnees.PREFIXE + Base64.getEncoder().encodeToString(octets);

        assertThatThrownBy(() -> chiffrement.dechiffrer(alteree))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("alteree");
    }

    @Test
    void uneAutreCleNePeutPasDechiffrer() {
        String chiffre = chiffrement.chiffrer("0612345678");
        ChiffrementDonnees autre = new ChiffrementDonnees(nouvelleCle());

        assertThatThrownBy(() -> autre.dechiffrer(chiffre)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sansCleLeServiceRefuseDeDemarrer() {
        assertThatThrownBy(() -> new ChiffrementDonnees(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DONNEES_CLE_CHIFFREMENT absente");
        assertThatThrownBy(() -> new ChiffrementDonnees(null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void uneCleDeMauvaiseTailleEstRefusee() {
        String cleCourte = Base64.getEncoder().encodeToString(new byte[16]); // AES-128 : refuse, on veut AES-256

        assertThatThrownBy(() -> new ChiffrementDonnees(cleCourte))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 octets");
    }

    @Test
    void uneCleQuiNestPasDuBase64EstRefusee() {
        assertThatThrownBy(() -> new ChiffrementDonnees("ceci n'est pas une cle !"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
    }

    @Test
    void unFichierChiffrePuisDechiffreRedonneLeContenu() {
        byte[] pdf = "%PDF-1.7 analyse de sang".getBytes(StandardCharsets.UTF_8);

        byte[] chiffre = chiffrement.chiffrerFichier(pdf);

        assertThat(ChiffrementDonnees.estFichierChiffre(chiffre)).isTrue();
        assertThat(new String(chiffre, StandardCharsets.ISO_8859_1)).doesNotContain("%PDF").doesNotContain("analyse");
        assertThat(chiffrement.dechiffrerFichier(chiffre)).isEqualTo(pdf);
    }

    @Test
    void unAncienFichierEnClairEstRenduTelQuel() {
        byte[] ancien = "%PDF-1.7 ancien document".getBytes(StandardCharsets.UTF_8);

        assertThat(chiffrement.dechiffrerFichier(ancien)).isEqualTo(ancien);
    }
}
