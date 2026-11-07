package com.bloodlink.notification.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SmsSimuleSenderTest {

    @Test
    void masquer_neGardeQueLesQuatreDerniersChiffres() {
        assertThat(SmsSimuleSender.masquer("+212 600-123456")).isEqualTo("***3456");
        assertThat(SmsSimuleSender.masquer("0600123456")).isEqualTo("***3456");
    }

    @Test
    void masquer_numeroCourtOuAbsent() {
        assertThat(SmsSimuleSender.masquer("123")).isEqualTo("***");
        assertThat(SmsSimuleSender.masquer(null)).isEqualTo("***");
    }
}
