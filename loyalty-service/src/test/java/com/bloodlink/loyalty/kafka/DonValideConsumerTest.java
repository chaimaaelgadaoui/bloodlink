package com.bloodlink.loyalty.kafka;

import java.util.Optional;

import com.bloodlink.loyalty.client.DonneurIdentiteClient;
import com.bloodlink.loyalty.event.DonValideEvent;
import com.bloodlink.loyalty.service.PointsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DonValideConsumerTest {

    private final PointsService service = mock(PointsService.class);
    private final DonneurIdentiteClient identite = mock(DonneurIdentiteClient.class);
    private final DonValideConsumer consumer =
            new DonValideConsumer(JsonMapper.builder().build(), service, identite);

    @Test
    void messageDeLaDocumentation_estLuEtTransmis() {
        when(identite.donneurIdPourCompte(17L)).thenReturn(Optional.of(5L)); // compte 17 = profil 5
        consumer.onDonValide("""
                {"eventId":"uuid-1","donId":108,"demandeId":42,"donneurId":17,"centreId":3,"groupeSanguin":"O_NEGATIF","quantite":1,"dateDon":"2026-10-14T15:40:00","champFutur":true}""");

        ArgumentCaptor<DonValideEvent> captor = ArgumentCaptor.forClass(DonValideEvent.class);
        verify(service).traiter(captor.capture());
        DonValideEvent event = captor.getValue();
        assertThat(event.eventId()).isEqualTo("uuid-1");
        assertThat(event.donId()).isEqualTo(108L);
        assertThat(event.donneurId()).isEqualTo(5L); // id du profil, pas du compte
        assertThat(event.dateDon()).isNotNull();
    }

    @Test
    void compteSansProfilDonneur_estIgnore() {
        when(identite.donneurIdPourCompte(17L)).thenReturn(Optional.empty());

        consumer.onDonValide("""
                {"eventId":"uuid-1","donId":108,"demandeId":42,"donneurId":17,"centreId":3,"groupeSanguin":"O_NEGATIF","quantite":1,"dateDon":"2026-10-14T15:40:00"}""");

        verify(service, never()).traiter(any());
    }

    @Test
    void messageIllisible_estIgnoreSansException() {
        consumer.onDonValide("{pas du json");
        consumer.onDonValide("");

        verify(service, never()).traiter(any());
    }
}
