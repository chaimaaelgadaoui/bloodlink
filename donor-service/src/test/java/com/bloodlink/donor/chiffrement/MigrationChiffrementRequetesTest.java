package com.bloodlink.donor.chiffrement;

import static org.assertj.core.api.Assertions.assertThat;

import com.bloodlink.donor.chiffrement.MigrationChiffrement.Colonne;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * [SCRUM-102] Les requetes de la migration sont ecrites en entier (alerte Sonar S2077) :
 * ce test verifie que chacune vise exactement sa table et sa colonne, sans faute de frappe.
 */
class MigrationChiffrementRequetesTest {

    @Test
    @DisplayName("Chaque requete de la migration vise exactement sa table et sa colonne")
    void requetesCoherentesAvecLaColonne() {
        assertThat(MigrationChiffrement.COLONNES).hasSize(6);
        for (Colonne c : MigrationChiffrement.COLONNES) {
            String t = c.table();
            String n = c.nom();
            assertThat(c.sqlConversion()).isEqualTo(
                    "alter table " + t + " alter column " + n + " type varchar(" + c.longueur() + ") using " + n + "::text");
            assertThat(c.sqlValeursEnClair()).isEqualTo(
                    "select id, " + n + " as valeur from " + t + " where " + n + " is not null and " + n + " not like 'v1:%'");
            assertThat(c.sqlMiseAJour()).isEqualTo("update " + t + " set " + n + " = ? where id = ?");
        }
    }

    @Test
    @DisplayName("Les colonnes chiffrees sont celles du ticket")
    void colonnesDuTicket() {
        assertThat(MigrationChiffrement.COLONNES)
                .extracting(c -> c.table() + "." + c.nom())
                .containsExactly("donneur.nom", "donneur.telephone", "donneur.date_naissance",
                        "donneur.poids", "donneur.date_dernier_don", "document_donneur.nom_original");
    }
}
