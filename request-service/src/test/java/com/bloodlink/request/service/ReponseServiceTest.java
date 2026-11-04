package com.bloodlink.request.service;

import com.bloodlink.request.dto.RepondreRequest;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.entity.ReponseDonneur;
import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import com.bloodlink.request.enums.StatutDemande;
import com.bloodlink.request.enums.StatutDon;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonRepository;
import com.bloodlink.request.repository.ReponseDonneurRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;

import static com.bloodlink.request.enums.TypeReponse.CONFIRME;
import static com.bloodlink.request.enums.TypeReponse.DECLINE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReponseServiceTest {

    @Mock DemandeDonRepository demandeRepository;
    @Mock ReponseDonneurRepository reponseRepository;
    @Mock DonRepository donRepository;
    @InjectMocks ReponseService service;

    private DemandeDon demande(StatutDemande statut, LocalDateTime expiration) {
        return DemandeDon.builder()
                .id(1L).centreId(3L).groupeSanguin(GroupeSanguin.O_NEGATIF).quantiteRequise(2)
                .niveauUrgence(NiveauUrgence.CRITIQUE).statut(statut)
                .dateCreation(LocalDateTime.now()).dateExpiration(expiration)
                .build();
    }

    private void verifierStatut(Runnable action, HttpStatus attendu) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(attendu));
    }

    @Test
    void confirmation_enregistre_la_reponse_et_cree_un_don_planifie() {
        DemandeDon d = demande(StatutDemande.EN_ATTENTE, LocalDateTime.now().plusDays(2));
        when(demandeRepository.findById(1L)).thenReturn(Optional.of(d));
        when(reponseRepository.save(any(ReponseDonneur.class))).thenAnswer(inv -> inv.getArgument(0));
        when(donRepository.save(any(Don.class))).thenAnswer(inv -> inv.getArgument(0));

        var resultat = service.repondre(1L, new RepondreRequest(17L, CONFIRME));

        assertThat(resultat.reponse()).isEqualTo(CONFIRME);
        assertThat(resultat.donneurId()).isEqualTo(17L);
        verify(reponseRepository).save(any(ReponseDonneur.class));

        ArgumentCaptor<Don> don = ArgumentCaptor.forClass(Don.class);
        verify(donRepository).save(don.capture());
        assertThat(don.getValue().getStatut()).isEqualTo(StatutDon.PLANIFIE);
        assertThat(don.getValue().getDonneurId()).isEqualTo(17L);
        assertThat(d.getStatut()).isEqualTo(StatutDemande.EN_COURS);
    }

    @Test
    void declin_enregistre_la_reponse_sans_creer_de_don() {
        DemandeDon d = demande(StatutDemande.EN_ATTENTE, null);
        when(demandeRepository.findById(1L)).thenReturn(Optional.of(d));
        when(reponseRepository.save(any(ReponseDonneur.class))).thenAnswer(inv -> inv.getArgument(0));

        var resultat = service.repondre(1L, new RepondreRequest(25L, DECLINE));

        assertThat(resultat.reponse()).isEqualTo(DECLINE);
        assertThat(resultat.donId()).isNull();
        verify(donRepository, never()).save(any());
        assertThat(d.getStatut()).isEqualTo(StatutDemande.EN_ATTENTE);
    }

    @Test
    void demande_introuvable_renvoie_404() {
        when(demandeRepository.findById(99L)).thenReturn(Optional.empty());
        verifierStatut(() -> service.repondre(99L, new RepondreRequest(17L, CONFIRME)), HttpStatus.NOT_FOUND);
    }

    @Test
    void un_donneur_ne_peut_pas_repondre_deux_fois() {
        when(demandeRepository.findById(1L)).thenReturn(Optional.of(demande(StatutDemande.EN_COURS, null)));
        when(reponseRepository.existsByDemandeIdAndDonneurId(1L, 17L)).thenReturn(true);
        verifierStatut(() -> service.repondre(1L, new RepondreRequest(17L, CONFIRME)), HttpStatus.CONFLICT);
    }

    @Test
    void demande_fermee_renvoie_409() {
        when(demandeRepository.findById(1L)).thenReturn(Optional.of(demande(StatutDemande.SATISFAITE, null)));
        verifierStatut(() -> service.repondre(1L, new RepondreRequest(17L, CONFIRME)), HttpStatus.CONFLICT);
    }

    @Test
    void demande_expiree_renvoie_409() {
        when(demandeRepository.findById(1L))
                .thenReturn(Optional.of(demande(StatutDemande.EN_ATTENTE, LocalDateTime.now().minusHours(1))));
        verifierStatut(() -> service.repondre(1L, new RepondreRequest(17L, CONFIRME)), HttpStatus.CONFLICT);
    }
}