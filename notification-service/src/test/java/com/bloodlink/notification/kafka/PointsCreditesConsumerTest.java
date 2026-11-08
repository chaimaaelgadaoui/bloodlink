package com.bloodlink.notification.kafka;

import com.bloodlink.notification.event.PointsCreditesEvent;
import com.bloodlink.notification.service.ConfirmationDonService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class PointsCreditesConsumerTest {

    private final ConfirmationDonService service = mock(ConfirmationDonService.class);
    private final PointsCreditesConsumer consumer = new PointsCreditesConsumer(JsonMapper.builder().build(), service);

    @Test
    void messageDeLaDocumentation_estLuEtTransmis() {
        consumer.onPointsCredites("""
                {"eventId":"uuid-1","donId":108,"demandeId":42,"donneurId":17,"pointsGagnes":100,"pointsActuels":500,"pointsCumules":500,"niveau":"ARGENT","niveauPrecedent":"BRONZE","niveauChange":true,"dateCredit":"2026-11-08T10:00:00","champFutur":1}""");

        ArgumentCaptor<PointsCreditesEvent> captor = ArgumentCaptor.forClass(PointsCreditesEvent.class);
        verify(service).traiter(captor.capture());
        PointsCreditesEvent e = captor.getValue();
        assertThat(e.eventId()).isEqualTo("uuid-1");
        assertThat(e.donId()).isEqualTo(108L);
        assertThat(e.demandeId()).isEqualTo(42L);
        assertThat(e.donneurId()).isEqualTo(17L);
        assertThat(e.pointsGagnes()).isEqualTo(100);
        assertThat(e.pointsActuels()).isEqualTo(500);
        assertThat(e.niveau()).isEqualTo("ARGENT");
        assertThat(e.niveauPrecedent()).isEqualTo("BRONZE");
        assertThat(e.niveauChange()).isTrue();
        assertThat(e.dateCredit()).isNotNull();
    }

    @Test
    void messageIllisible_estIgnoreSansException() {
        consumer.onPointsCredites("{pas du json");
        consumer.onPointsCredites("");

        verify(service, never()).traiter(any());
    }
}
