package com.bloodlink.center.kafka;

import com.bloodlink.center.event.DonValideEvent;
import com.bloodlink.center.service.StockDonService;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DonValideConsumerTest {

    private final StockDonService service = mock(StockDonService.class);
    // meme configuration que l'ObjectMapper de Spring Boot : dates ISO, champs inconnus ignores
    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final DonValideConsumer consumer = new DonValideConsumer(mapper, service);

    @Test
    void messageDeLaDocumentation_estLuEtTransmis() {
        consumer.onDonValide("""
                {"eventId":"uuid-1","donId":108,"demandeId":42,"donneurId":17,"centreId":3,"groupeSanguin":"O_NEGATIF","quantite":1,"dateDon":"2026-10-14T15:40:00","champFutur":true}""");

        ArgumentCaptor<DonValideEvent> captor = ArgumentCaptor.forClass(DonValideEvent.class);
        verify(service).traiter(captor.capture());
        DonValideEvent event = captor.getValue();
        assertThat(event.eventId()).isEqualTo("uuid-1");
        assertThat(event.donId()).isEqualTo(108L);
        assertThat(event.centreId()).isEqualTo(3L);
        assertThat(event.groupeSanguin()).isEqualTo("O_NEGATIF");
        assertThat(event.quantite()).isEqualTo(1);
        assertThat(event.dateDon()).isNotNull();
    }

    @Test
    void messageIllisible_estIgnoreSansException() {
        consumer.onDonValide("{pas du json");
        consumer.onDonValide("");

        verify(service, never()).traiter(any());
    }
}
