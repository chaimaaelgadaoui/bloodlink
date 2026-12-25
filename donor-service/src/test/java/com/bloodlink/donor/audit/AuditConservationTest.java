package com.bloodlink.donor.audit;

import com.bloodlink.donor.repository.AuditAccesRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Planification et securites de l'effacement des adresses IP [SCRUM-109]. Sans base de donnees. */
class AuditConservationTest {

    private static final ZoneId FUSEAU = ZoneOffset.UTC;
    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), FUSEAU);
    private static final LocalDateTime MAINTENANT = LocalDateTime.of(2026, 12, 18, 12, 0);

    @Test
    @DisplayName("Le passage utilise la limite maintenant moins la duree")
    void limiteCalculee() {
        AuditAccesRepository repository = mock(AuditAccesRepository.class);
        AuditConservation conservation = new AuditConservation(repository, 30, HORLOGE);

        conservation.passageQuotidien();
        conservation.passageAuDemarrage();

        verify(repository, org.mockito.Mockito.times(2)).anonymiserAdressesAvant(MAINTENANT.minusDays(30));
    }

    @Test
    @DisplayName("Une duree nulle ou negative garde la duree par defaut (365 jours)")
    void dureeAbsurdeRemplacee() {
        AuditAccesRepository repository = mock(AuditAccesRepository.class);
        when(repository.anonymiserAdressesAvant(any())).thenReturn(4);

        assertEquals(4, new AuditConservation(repository, 0, HORLOGE).anonymiserAdresses(MAINTENANT));
        assertEquals(4, new AuditConservation(repository, -5, HORLOGE).anonymiserAdresses(MAINTENANT));

        verify(repository, org.mockito.Mockito.times(2)).anonymiserAdressesAvant(MAINTENANT.minusDays(365));
    }

    @Test
    @DisplayName("Une erreur de base n'arrete pas le service")
    void erreurAvalee() {
        AuditAccesRepository repository = mock(AuditAccesRepository.class);
        when(repository.anonymiserAdressesAvant(any())).thenThrow(new IllegalStateException("base indisponible"));
        AuditConservation conservation = new AuditConservation(repository, 30, HORLOGE);

        conservation.passageQuotidien();
        conservation.passageAuDemarrage();
    }
}
