package com.bloodlink.donor.chiffrement;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** Convertisseurs JPA : chiffrement a l'ecriture, dechiffrement a la lecture [SCRUM-102]. */
class ConvertisseursChiffrementTest {

    private static ChiffrementDonnees chiffrementDeTest() {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        return new ChiffrementDonnees(Base64.getEncoder().encodeToString(cle));
    }

    private final ChiffrementDonnees chiffrement = chiffrementDeTest();
    private final ChaineChiffreeConverter texte = new ChaineChiffreeConverter(chiffrement);
    private final DateChiffreeConverter date = new DateChiffreeConverter(chiffrement);
    private final NombreChiffreConverter nombre = new NombreChiffreConverter(chiffrement);

    @Test
    void texteChiffreEnBaseEtRelu() {
        String enBase = texte.convertToDatabaseColumn("0612345678");

        assertThat(enBase).startsWith("v1:").doesNotContain("0612345678");
        assertThat(texte.convertToEntityAttribute(enBase)).isEqualTo("0612345678");
    }

    @Test
    void dateChiffreeEnBaseEtRelue() {
        LocalDate naissance = LocalDate.of(1995, 4, 17);

        String enBase = date.convertToDatabaseColumn(naissance);

        assertThat(enBase).startsWith("v1:").doesNotContain("1995");
        assertThat(date.convertToEntityAttribute(enBase)).isEqualTo(naissance);
    }

    @Test
    void nombreChiffreEnBaseEtRelu() {
        String enBase = nombre.convertToDatabaseColumn(72.5);

        assertThat(enBase).startsWith("v1:").doesNotContain("72.5");
        assertThat(nombre.convertToEntityAttribute(enBase)).isEqualTo(72.5);
    }

    @Test
    void lesValeursVidesRestentVides() {
        assertThat(texte.convertToDatabaseColumn(null)).isNull();
        assertThat(date.convertToDatabaseColumn(null)).isNull();
        assertThat(nombre.convertToDatabaseColumn(null)).isNull();
        assertThat(texte.convertToEntityAttribute(null)).isNull();
        assertThat(date.convertToEntityAttribute(null)).isNull();
        assertThat(nombre.convertToEntityAttribute(null)).isNull();
    }

    @Test
    void lesAnciennesValeursEnClairSontRelues() {
        // Avant la migration, la base contient encore "1995-04-17", "72.5" ou "0612345678" en clair
        assertThat(texte.convertToEntityAttribute("0612345678")).isEqualTo("0612345678");
        assertThat(date.convertToEntityAttribute("1995-04-17")).isEqualTo(LocalDate.of(1995, 4, 17));
        assertThat(nombre.convertToEntityAttribute("72.5")).isEqualTo(72.5);
    }
}
