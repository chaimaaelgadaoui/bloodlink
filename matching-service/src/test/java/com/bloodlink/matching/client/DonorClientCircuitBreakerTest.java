package com.bloodlink.matching.client;

import com.bloodlink.matching.domain.GroupeSanguin;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Aucun donor-service n'est lancé (et Eureka est désactivé) :
 * on simule donc un donor-service ARRÊTÉ.
 */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false"
})
class DonorClientCircuitBreakerTest {

    @Autowired
    private DonorClient donorClient;

    @Autowired
    private Resilience4JCircuitBreakerFactory circuitBreakerFactory;

    @Test
    void donor_service_arrete_ne_plante_pas_et_renvoie_une_liste_vide() {
        assertThatCode(() -> donorClient.rechercherParGroupes(Set.of(GroupeSanguin.O_NEGATIF)))
                .doesNotThrowAnyException();
        assertThat(donorClient.rechercherParGroupes(Set.of(GroupeSanguin.O_NEGATIF))).isEmpty();
    }

    @Test
    void apres_plusieurs_echecs_le_circuit_s_ouvre() {
        for (int i = 0; i < 5; i++) {
            donorClient.rechercherParGroupes(Set.of(GroupeSanguin.A_POSITIF));
        }
        assertThat(circuitBreakerFactory.getCircuitBreakerRegistry().getAllCircuitBreakers())
                .anyMatch(cb -> cb.getState() == CircuitBreaker.State.OPEN);
    }
}