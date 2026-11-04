package com.bloodlink.request.service;

import com.bloodlink.request.dto.DonResponse;
import com.bloodlink.request.dto.ValiderDonRequest;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import com.bloodlink.request.enums.StatutDemande;
import com.bloodlink.request.enums.StatutDon;
import com.bloodlink.request.kafka.DonValideProducer;
import com.bloodlink.request.repository.DonRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DonServiceTest {

    @Mock DonRepository donRepository;
    @Mock DonValideProducer producer;
    @InjectMocks DonService service;

    private Don don(StatutDon statut, int quantiteRequise) {
        DemandeDon demande = DemandeDon.builder()
                .id(1L).centreId(3L).groupeSanguin(GroupeSanguin.O_NEGATIF).quantiteRequise(quantiteRequise)
                .niveauUrgence(NiveauUrgence.CRITIQUE).statut(StatutDemande.EN_COURS)
                .dateCreation(LocalDateTime.now()).build();
        return Don.builder().id(10L).donneurId(17L).demande(demande).quantite(1).statut(statut).build();
    }

    private void verifierStatut(Runnable action, HttpStatus attendu) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(attendu));
    }

    @Test
    void validation_passe_le_don_a_valide_enregistre_qui_et_quand_et_publie_l_evenement() {
        Don don = don(StatutDon.PLANIFIE, 4);
        when(donRepository.findById(10L)).thenReturn(Optional.of(don));
        when(donRepository.findByDemandeIdAndStatut(1L, StatutDon.VALIDE)).thenReturn(List.of());

        DonResponse resultat = service.valider(10L, new ValiderDonRequest("agent.centre3"));

        assertThat(resultat.statut()).isEqualTo(StatutDon.VALIDE);
        assertThat(resultat.validePar()).isEqualTo("agent.centre3");
        assertThat(resultat.dateValidation()).isNotNull();
        assertThat(resultat.dateDon()).isNotNull();
        verify(donRepository).save(don);
        verify(producer).publier(don);
    }

    @Test
    void la_demande_reste_en_cours_si_la_quantite_n_est_pas_atteinte() {
        Don don = don(StatutDon.PLANIFIE, 4);
        when(donRepository.findById(10L)).thenReturn(Optional.of(don));
        when(donRepository.findByDemandeIdAndStatut(1L, StatutDon.VALIDE)).thenReturn(List.of());

        assertThat(service.valider(10L, new ValiderDonRequest("agent")).statutDemande())
                .isEqualTo(StatutDemande.EN_COURS);
    }

    @Test
    void la_demande_devient_satisfaite_quand_la_quantite_est_atteinte() {
        Don don = don(StatutDon.PLANIFIE, 2);
        Don dejaValide = Don.builder().id(11L).donneurId(25L).demande(don.getDemande())
                .quantite(1).statut(StatutDon.VALIDE).build();
        when(donRepository.findById(10L)).thenReturn(Optional.of(don));
        when(donRepository.findByDemandeIdAndStatut(1L, StatutDon.VALIDE)).thenReturn(List.of(dejaValide));

        assertThat(service.valider(10L, new ValiderDonRequest("agent")).statutDemande())
                .isEqualTo(StatutDemande.SATISFAITE);
    }

    @Test
    void don_introuvable_renvoie_404() {
        when(donRepository.findById(99L)).thenReturn(Optional.empty());
        verifierStatut(() -> service.valider(99L, new ValiderDonRequest("agent")), HttpStatus.NOT_FOUND);
        verify(producer, never()).publier(any());
    }

    @Test
    void un_don_deja_valide_ne_peut_pas_etre_revalide() {
        when(donRepository.findById(10L)).thenReturn(Optional.of(don(StatutDon.VALIDE, 4)));
        verifierStatut(() -> service.valider(10L, new ValiderDonRequest("agent")), HttpStatus.CONFLICT);
        verify(producer, never()).publier(any());
    }

    @Test
    void un_don_annule_ne_peut_pas_etre_valide() {
        when(donRepository.findById(10L)).thenReturn(Optional.of(don(StatutDon.ANNULE, 4)));
        verifierStatut(() -> service.valider(10L, new ValiderDonRequest("agent")), HttpStatus.CONFLICT);
    }
}