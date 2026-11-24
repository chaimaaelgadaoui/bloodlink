package com.bloodlink.notification.health;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaAdmin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Etat DOWN de l'indicateur Kafka [SCRUM-95]. Sans Docker : le broker injoignable suffit (localhost:1). */
class KafkaHealthIndicatorTest {

    @SuppressWarnings("unchecked")
    private static ObjectProvider<KafkaAdmin> fournisseur(KafkaAdmin admin) {
        ObjectProvider<KafkaAdmin> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(admin);
        return provider;
    }

    @Test
    @DisplayName("Broker injoignable : DOWN, sans bloquer plus de quelques secondes")
    void brokerInjoignable() {
        KafkaAdmin admin = new KafkaAdmin(Map.of("bootstrap.servers", "localhost:1"));
        Health sante = new KafkaHealthIndicator(fournisseur(admin)).health();
        assertEquals(Status.DOWN, sante.getStatus());
    }

    @Test
    @DisplayName("KafkaAdmin absent : DOWN")
    void adminAbsent() {
        Health sante = new KafkaHealthIndicator(fournisseur(null)).health();
        assertEquals(Status.DOWN, sante.getStatus());
    }
}
