package com.bloodlink.matching.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GroupeSanguinTest {

    @Test
    void accepte_les_deux_formats() {
        assertThat(GroupeSanguin.depuis("O_NEGATIF")).isEqualTo(GroupeSanguin.O_NEGATIF);
        assertThat(GroupeSanguin.depuis("o-")).isEqualTo(GroupeSanguin.O_NEGATIF);
        assertThat(GroupeSanguin.depuis("AB+")).isEqualTo(GroupeSanguin.AB_POSITIF);
        assertThat(GroupeSanguin.depuis("XYZ")).isNull();
    }
}