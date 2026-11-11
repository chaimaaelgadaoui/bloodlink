package com.bloodlink.matching.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static com.bloodlink.matching.domain.GroupeSanguin.*;
import static org.assertj.core.api.Assertions.assertThat;

class CompatibiliteSanguineTest {

    // ---- Critère d'acceptation ----

    @Test
    void ab_positif_peut_recevoir_de_tous_les_groupes() {
        assertThat(CompatibiliteSanguine.donneursCompatibles(AB_POSITIF))
                .containsExactlyInAnyOrder(GroupeSanguin.values());
    }

    @Test
    void o_negatif_ne_peut_recevoir_que_de_o_negatif() {
        assertThat(CompatibiliteSanguine.donneursCompatibles(O_NEGATIF))
                .containsExactly(O_NEGATIF);
    }

    // ---- Tests des 8 groupes ----

    @ParameterizedTest(name = "{0} reçoit de {1} groupe(s)")
    @CsvSource({
            "O_NEGATIF, 1", "O_POSITIF, 2",
            "A_NEGATIF, 2", "A_POSITIF, 4",
            "B_NEGATIF, 2", "B_POSITIF, 4",
            "AB_NEGATIF, 4", "AB_POSITIF, 8"
    })
    void nombre_de_groupes_compatibles(GroupeSanguin receveur, int attendu) {
        assertThat(CompatibiliteSanguine.donneursCompatibles(receveur)).hasSize(attendu);
    }

    @ParameterizedTest(name = "O- peut donner à {0}")
    @EnumSource(GroupeSanguin.class)
    void o_negatif_est_donneur_universel(GroupeSanguin receveur) {
        assertThat(CompatibiliteSanguine.estCompatible(O_NEGATIF, receveur)).isTrue();
    }

    @ParameterizedTest(name = "{0} peut recevoir son propre groupe")
    @EnumSource(GroupeSanguin.class)
    void chaque_groupe_peut_recevoir_son_propre_groupe(GroupeSanguin groupe) {
        assertThat(CompatibiliteSanguine.estCompatible(groupe, groupe)).isTrue();
    }

    @Test
    void la_table_respecte_la_regle_des_antigenes_ABO_et_Rh() {
        // Règle : le donneur ne doit avoir aucun antigène (A, B, Rh+) que le receveur n'a pas
        for (GroupeSanguin donneur : GroupeSanguin.values()) {
            for (GroupeSanguin receveur : GroupeSanguin.values()) {
                boolean attendu = (!a(donneur) || a(receveur))
                        && (!b(donneur) || b(receveur))
                        && (!rh(donneur) || rh(receveur));
                assertThat(CompatibiliteSanguine.estCompatible(donneur, receveur))
                        .as("%s -> %s", donneur, receveur)
                        .isEqualTo(attendu);
            }
        }
    }

    private static boolean a(GroupeSanguin g)  { return g.name().startsWith("A"); }
    private static boolean b(GroupeSanguin g)  { return g.name().startsWith("B") || g.name().startsWith("AB"); }
    private static boolean rh(GroupeSanguin g) { return g.name().endsWith("POSITIF"); }
}