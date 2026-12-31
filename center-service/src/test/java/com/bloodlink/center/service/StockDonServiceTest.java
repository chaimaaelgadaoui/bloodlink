package com.bloodlink.center.service;

import java.time.LocalDateTime;

import java.util.Optional;

import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.DonComptabilise;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.event.DonValideEvent;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.DonComptabiliseRepository;
import com.bloodlink.center.repository.StockSangRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockDonServiceTest {

    private CentreRepository centreRepository;
    private StockSangRepository stockRepository;
    private DonComptabiliseRepository donRepository;
    private StockDonService service;

    @BeforeEach
    void init() {
        centreRepository = mock(CentreRepository.class);
        stockRepository = mock(StockSangRepository.class);
        donRepository = mock(DonComptabiliseRepository.class);
        service = new StockDonService(centreRepository, stockRepository, donRepository,
                TransactionOperations.withoutTransaction());
        // l'evenement porte l'id du compte (3) ; la fiche centre a son propre id (30)
        Centre centre = new Centre();
        centre.setId(30L);
        when(centreRepository.findByUtilisateurId(3L)).thenReturn(Optional.of(centre));
    }

    private DonValideEvent evenement(Long donId, Long centreId, String groupe, Integer quantite) {
        return new DonValideEvent("evt-" + donId, donId, 42L, 17L, centreId, groupe, quantite, LocalDateTime.now());
    }

    @Test
    void donValide_ajouteLaPocheAuBonGroupe_etTraceLeDon() {
        boolean fait = service.traiter(evenement(108L, 3L, "O_NEGATIF", 1));

        assertThat(fait).isTrue();
        verify(stockRepository).ajouterPoches(eq(30L), eq("O_NEGATIF"), eq(1), any());
        ArgumentCaptor<DonComptabilise> trace = ArgumentCaptor.forClass(DonComptabilise.class);
        verify(donRepository).saveAndFlush(trace.capture());
        assertThat(trace.getValue().getDonId()).isEqualTo(108L);
        assertThat(trace.getValue().getEventId()).isEqualTo("evt-108");
        assertThat(trace.getValue().getCentreId()).isEqualTo(30L);
        assertThat(trace.getValue().getGroupeSanguin()).isEqualTo(GroupeSanguin.O_NEGATIF);
        assertThat(trace.getValue().getQuantite()).isEqualTo(1);
    }

    @Test
    void donDejaComptabilise_neRajouteRien() {
        when(donRepository.existsByDonId(108L)).thenReturn(true);

        assertThat(service.traiter(evenement(108L, 3L, "O_NEGATIF", 1))).isFalse();

        verify(stockRepository, never()).ajouterPoches(anyLong(), anyString(), anyInt(), any());
        verify(donRepository, never()).saveAndFlush(any());
    }

    @Test
    void traitementSimultane_uniciteViolee_estIgnoreSiLeDonEstDejaTrace() {
        when(donRepository.existsByDonId(108L)).thenReturn(false, true);
        when(donRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("doublon"));

        assertThat(service.traiter(evenement(108L, 3L, "O_NEGATIF", 1))).isFalse();
    }

    @Test
    void erreurDeBaseSansDonTrace_estRelanceePourQueKafkaReessaie() {
        when(donRepository.existsByDonId(108L)).thenReturn(false, false);
        when(donRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("autre erreur"));

        assertThatThrownBy(() -> service.traiter(evenement(108L, 3L, "O_NEGATIF", 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void centreInconnu_estIgnore() {
        assertThat(service.traiter(evenement(108L, 999L, "O_NEGATIF", 1))).isFalse();

        verify(stockRepository, never()).ajouterPoches(anyLong(), anyString(), anyInt(), any());
        verify(donRepository, never()).saveAndFlush(any());
    }

    @Test
    void evenementInvalide_estIgnore() {
        assertThat(service.traiter(null)).isFalse();
        assertThat(service.traiter(evenement(null, 3L, "O_NEGATIF", 1))).isFalse();
        assertThat(service.traiter(evenement(108L, null, "O_NEGATIF", 1))).isFalse();
        assertThat(service.traiter(evenement(108L, 3L, "O+", 1))).isFalse();
        assertThat(service.traiter(evenement(108L, 3L, null, 1))).isFalse();
        assertThat(service.traiter(evenement(108L, 3L, "O_NEGATIF", null))).isFalse();
        assertThat(service.traiter(evenement(108L, 3L, "O_NEGATIF", 0))).isFalse();
        assertThat(service.traiter(evenement(108L, 3L, "O_NEGATIF", -2))).isFalse();
        assertThat(service.traiter(evenement(108L, 3L, "O_NEGATIF", 100001))).isFalse();

        verify(stockRepository, never()).ajouterPoches(anyLong(), anyString(), anyInt(), any());
    }
}
