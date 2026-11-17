package com.bloodlink.request.service;

import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import com.bloodlink.request.enums.StatutDemande;
import com.bloodlink.request.enums.StatutDon;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExpirationServiceTest {

    @Mock DemandeDonRepository demandeRepository;
    @Mock DonRepository donRepository;
    @InjectMocks ExpirationService service;

    private final LocalDateTime maintenant = LocalDateTime.of(2026, 11, 4, 12, 0);

    private DemandeDon demande(long id, StatutDemande statut, LocalDateTime expiration) {
        return DemandeDon.builder()
                .id(id).centreId(3L).groupeSanguin(GroupeSanguin.O_NEGATIF).quantiteRequise(2)
                .niveauUrgence(NiveauUrgence.CRITIQUE).statut(statut)
                .dateCreation(maintenant.minusDays(1)).dateExpiration(expiration)
                .build();
    }

    @Test
    void expire_les_demandes_depassees_et_annule_leurs_dons_planifies() {
        DemandeDon depassee = demande(1L, StatutDemande.EN_COURS, maintenant.minusHours(1));
        Don planifie = Don.builder().id(10L).donneurId(17L).demande(depassee).quantite(1)
                .statut(StatutDon.PLANIFIE).build();
        when(demandeRepository.findByStatutInAndDateExpirationBefore(any(), eq(maintenant)))
                .thenReturn(List.of(depassee));
        when(donRepository.findByDemandeIdAndStatut(1L, StatutDon.PLANIFIE)).thenReturn(List.of(planifie));

        int nb = service.expirer(maintenant);

        assertThat(nb).isEqualTo(1);
        assertThat(depassee.getStatut()).isEqualTo(StatutDemande.EXPIREE);
        assertThat(planifie.getStatut()).isEqualTo(StatutDon.ANNULE);
    }

    @Test
    void rien_ne_change_si_aucune_demande_n_est_depassee() {
        when(demandeRepository.findByStatutInAndDateExpirationBefore(any(), eq(maintenant))).thenReturn(List.of());

        assertThat(service.expirer(maintenant)).isZero();
        verify(donRepository, never()).findByDemandeIdAndStatut(anyLong(), any());
    }

    @Test
    void ne_cherche_que_les_demandes_encore_ouvertes() {
        when(demandeRepository.findByStatutInAndDateExpirationBefore(any(), eq(maintenant))).thenReturn(List.of());

        service.expirer(maintenant);

        verify(demandeRepository).findByStatutInAndDateExpirationBefore(
                eq(ExpirationService.STATUTS_OUVERTS), eq(maintenant));
    }

    @Test
    void une_demande_expiree_n_est_plus_proposee_aux_donneurs() {
        DemandeDon ouverte = demande(1L, StatutDemande.EN_ATTENTE, maintenant.plusDays(1));
        DemandeDon depassee = demande(2L, StatutDemande.EN_ATTENTE, maintenant.minusMinutes(5));
        DemandeDon sansDate = demande(3L, StatutDemande.EN_COURS, null);
        when(demandeRepository.findByStatutIn(ExpirationService.STATUTS_OUVERTS))
                .thenReturn(List.of(ouverte, depassee, sansDate));

        List<DemandeResponse> proposees = service.demandesProposees(maintenant);

        assertThat(proposees).extracting(DemandeResponse::id).containsExactlyInAnyOrder(1L, 3L);
    }
}