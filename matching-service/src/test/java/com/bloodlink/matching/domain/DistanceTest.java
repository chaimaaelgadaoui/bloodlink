package com.bloodlink.matching.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DistanceTest {

    @Test
    void meme_point_donne_zero() {
        assertThat(Distance.haversineKm(33.5731, -7.5898, 33.5731, -7.5898)).isZero();
    }

    @Test
    void casablanca_rabat_environ_85_km() {
        double km = Distance.haversineKm(33.5731, -7.5898, 34.0209, -6.8416);
        assertThat(km).isBetween(80.0, 95.0);
    }
}