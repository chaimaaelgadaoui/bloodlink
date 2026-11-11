package com.bloodlink.loyalty.kafka;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.bloodlink.loyalty.entity.EvenementSortant;
import com.bloodlink.loyalty.repository.EvenementSortantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicationOutboxTest {

    private EvenementSortantRepository repository;
    private KafkaTemplate<String, String> kafkaTemplate;
    private PublicationOutbox publieur;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void init() {
        repository = mock(EvenementSortantRepository.class);
        kafkaTemplate = mock(KafkaTemplate.class);
        publieur = new PublicationOutbox(repository, kafkaTemplate);
    }

    private EvenementSortant evenement(String cle) {
        return new EvenementSortant("points-credites", cle, "{\"donId\":" + cle + "}", Instant.now());
    }

    @Test
    void evenementEnAttente_estEnvoye_puisMarquePublieApresLAccuse() {
        EvenementSortant e = evenement("17");
        when(repository.findTop50ByPublieLeIsNullOrderByIdAsc()).thenReturn(List.of(e));
        when(kafkaTemplate.send("points-credites", "17", "{\"donId\":17}"))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));

        publieur.publierEnAttente();

        assertThat(e.getPublieLe()).isNotNull();
        assertThat(e.getTentatives()).isZero();
        verify(repository).save(e);
    }

    @Test
    void kafkaIndisponible_laLigneResteEnAttente_estComptee_etReessayeAuPassageSuivant() {
        EvenementSortant e = evenement("17");
        when(repository.findTop50ByPublieLeIsNullOrderByIdAsc()).thenReturn(List.of(e));
        when(kafkaTemplate.send(any(), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker injoignable")))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));

        publieur.publierEnAttente();

        assertThat(e.getPublieLe()).isNull();                      // jamais marque publie sans accuse
        assertThat(e.getTentatives()).isEqualTo(1);

        publieur.publierEnAttente();                               // Kafka est de retour

        assertThat(e.getPublieLe()).isNotNull();
        assertThat(e.getTentatives()).isEqualTo(1);
        verify(kafkaTemplate, times(2)).send(eq("points-credites"), eq("17"), any());
    }

    @Test
    void premiereErreur_arreteLePassage_pourConserverLOrdre() {
        EvenementSortant a = evenement("1");
        EvenementSortant b = evenement("2");
        when(repository.findTop50ByPublieLeIsNullOrderByIdAsc()).thenReturn(new ArrayList<>(List.of(a, b)));
        when(kafkaTemplate.send(eq("points-credites"), eq("1"), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("panne")));

        publieur.publierEnAttente();

        assertThat(a.getPublieLe()).isNull();
        assertThat(b.getPublieLe()).isNull();
        verify(kafkaTemplate, never()).send(eq("points-credites"), eq("2"), any());
    }

    @Test
    void rienEnAttente_nenvoieRien() {
        when(repository.findTop50ByPublieLeIsNullOrderByIdAsc()).thenReturn(List.of());

        publieur.publierEnAttente();

        verify(kafkaTemplate, never()).send(any(), any(), any());
    }
}
