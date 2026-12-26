package com.bloodlink.center.kafka;

import java.time.Instant;

import com.bloodlink.center.event.CentreStatutEvent;
import com.bloodlink.center.service.CentreStatutService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class CentreStatutConsumerTest {

    private final CentreStatutService service = mock(CentreStatutService.class);
    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private final CentreStatutConsumer consumer = new CentreStatutConsumer(mapper, service);

    @Test
    void messageDeLaDocumentation_estLuEtTransmis() {
        consumer.onCentreStatut("""
                {"eventId":"uuid-1","utilisateurId":3,"actif":false,"dateChangement":"2026-12-16T10:00:00Z","champFutur":1}""");

        ArgumentCaptor<CentreStatutEvent> captor = ArgumentCaptor.forClass(CentreStatutEvent.class);
        verify(service).appliquer(captor.capture());
        assertThat(captor.getValue().utilisateurId()).isEqualTo(3L);
        assertThat(captor.getValue().actif()).isFalse();
        assertThat(captor.getValue().dateChangement()).isEqualTo(Instant.parse("2026-12-16T10:00:00Z"));
    }

    @Test
    void messageIllisible_estIgnoreSansException() {
        consumer.onCentreStatut("{pas du json");

        verify(service, never()).appliquer(any());
    }
}
