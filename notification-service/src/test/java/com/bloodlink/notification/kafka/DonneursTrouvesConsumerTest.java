package com.bloodlink.notification.kafka;

import com.bloodlink.notification.event.DonneursTrouvesEvent;
import com.bloodlink.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DonneursTrouvesConsumerTest {

    private final NotificationService service = mock(NotificationService.class);
    private final DonneursTrouvesConsumer consumer = new DonneursTrouvesConsumer(JsonMapper.builder().build(), service);

    @Test
    void messageDeLaDocumentation_estLuEtTransmis() {
        consumer.onDonneursTrouves("""
                {"eventId":"uuid-1","demandeId":42,"groupeSanguin":"O_NEGATIF","donneurs":[{"donneurId":17,"distanceKm":2.4},{"donneurId":25,"distanceKm":5.1}],"dateMatching":"2026-10-14T10:15:03","champFutur":true}""");

        ArgumentCaptor<DonneursTrouvesEvent> captor = ArgumentCaptor.forClass(DonneursTrouvesEvent.class);
        verify(service).traiter(captor.capture());
        DonneursTrouvesEvent event = captor.getValue();
        assertThat(event.eventId()).isEqualTo("uuid-1");
        assertThat(event.demandeId()).isEqualTo(42L);
        assertThat(event.groupeSanguin()).isEqualTo("O_NEGATIF");
        assertThat(event.donneurs()).hasSize(2);
        assertThat(event.donneurs().get(1).donneurId()).isEqualTo(25L);
        assertThat(event.donneurs().get(1).distanceKm()).isEqualTo(5.1);
        assertThat(event.dateMatching()).isNotNull();
    }

    @Test
    void messageIllisible_estIgnoreSansException() {
        consumer.onDonneursTrouves("{pas du json");
        consumer.onDonneursTrouves("");

        verify(service, never()).traiter(any());
    }
}
