package com.bloodlink.auth.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.event.CentreStatutChange;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Le message centre-statut respecte le contrat de docs/kafka-events.md, et une panne de Kafka ne remonte jamais. */
class CentreStatutProducerTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final JsonMapper json = JsonMapper.builder().build();
    // Executeur "dans le meme fil" : le test voit l'envoi tout de suite
    private final CentreStatutProducer producer = new CentreStatutProducer(kafka, json, Runnable::run);

    @Test
    void leMessageRespecteLeContrat() {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));

        producer.apresChangement(new CentreStatutChange(3L, false, Instant.parse("2026-12-16T10:00:00Z")));

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(org.mockito.ArgumentMatchers.eq("centre-statut"), org.mockito.ArgumentMatchers.eq("3"),
                message.capture());
        @SuppressWarnings("unchecked")
        Map<String, Object> champs = json.readValue(message.getValue(), Map.class);
        assertThat(champs).containsEntry("utilisateurId", 3)
                .containsEntry("actif", false)
                .containsEntry("dateChangement", "2026-12-16T10:00:00Z")
                .containsKey("eventId");
        assertThat(UUID.fromString((String) champs.get("eventId"))).isNotNull();
    }

    @Test
    void uneReactivationEnvoieActifVrai() {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));

        producer.apresChangement(new CentreStatutChange(7L, true, Instant.parse("2026-12-16T11:00:00Z")));

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(org.mockito.ArgumentMatchers.eq("centre-statut"), org.mockito.ArgumentMatchers.eq("7"),
                message.capture());
        assertThat(message.getValue()).contains("\"actif\":true");
    }

    @Test
    void kafkaEnPanneNeFaitPasEchouerLaDesactivation() {
        when(kafka.send(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("Kafka indisponible"));

        assertThatCode(() -> producer.apresChangement(
                new CentreStatutChange(3L, false, Instant.parse("2026-12-16T10:00:00Z")))).doesNotThrowAnyException();
    }

    @Test
    void unEnvoiQuiEchoueEnArrierePlanNeRemontePas() {
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("timeout")));

        assertThatCode(() -> producer.apresChangement(
                new CentreStatutChange(3L, false, Instant.parse("2026-12-16T10:00:00Z")))).doesNotThrowAnyException();
    }
}
