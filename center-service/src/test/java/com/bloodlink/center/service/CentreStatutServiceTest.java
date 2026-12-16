package com.bloodlink.center.service;

import java.time.Instant;
import java.util.Optional;

import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.event.CentreStatutEvent;
import com.bloodlink.center.repository.CentreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CentreStatutServiceTest {

    private static final Instant T1 = Instant.parse("2026-12-16T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-16T11:00:00Z");

    private final CentreRepository repository = mock(CentreRepository.class);
    private final CentreStatutService service = new CentreStatutService(repository);
    private Centre centre;

    @BeforeEach
    void ficheDuCompte3() {
        centre = new Centre();
        centre.setId(30L);
        centre.setUtilisateurId(3L);
        when(repository.findByUtilisateurId(3L)).thenReturn(Optional.of(centre));
    }

    @Test
    void desactivationPuisReactivation() {
        assertThat(service.appliquer(new CentreStatutEvent("e1", 3L, false, T1))).isTrue();
        assertThat(centre.isActif()).isFalse();

        assertThat(service.appliquer(new CentreStatutEvent("e2", 3L, true, T2))).isTrue();
        assertThat(centre.isActif()).isTrue();
        assertThat(centre.getStatutModifieLe()).isEqualTo(T2);
    }

    @Test
    void evenementPlusAncienRecuEnRetard_estIgnore() {
        service.appliquer(new CentreStatutEvent("e2", 3L, true, T2));

        assertThat(service.appliquer(new CentreStatutEvent("e1", 3L, false, T1))).isFalse();
        assertThat(centre.isActif()).isTrue();
    }

    @Test
    void memeEvenementRejoue_neChangeRien() {
        service.appliquer(new CentreStatutEvent("e1", 3L, false, T1));

        assertThat(service.appliquer(new CentreStatutEvent("e1", 3L, false, T1))).isFalse();
        assertThat(centre.isActif()).isFalse();
    }

    @Test
    void compteSansFicheOuEvenementIncomplet_estIgnore() {
        when(repository.findByUtilisateurId(99L)).thenReturn(Optional.empty());

        assertThat(service.appliquer(new CentreStatutEvent("e1", 99L, false, T1))).isFalse();
        assertThat(service.appliquer(new CentreStatutEvent("e1", 3L, null, T1))).isFalse();
        assertThat(service.appliquer(new CentreStatutEvent("e1", 3L, false, null))).isFalse();
        assertThat(service.appliquer(null)).isFalse();
        verify(repository, never()).save(any());
        assertThat(centre.isActif()).isTrue();
    }
}
