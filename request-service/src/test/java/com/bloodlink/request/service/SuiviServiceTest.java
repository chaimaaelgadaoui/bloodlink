package com.bloodlink.request.service;

import com.bloodlink.request.dto.SuiviDemandeResponse;
import com.bloodlink.request.dto.SuiviDonneurResponse;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.DonneurNotifie;
import com.bloodlink.request.entity.ReponseDonneur;
import com.bloodlink.request.enums.*;
import com.bloodlink.request.event.DonneursTrouvesEvent;
import com.bloodlink.request.event.DonneursTrouvesEvent.DonneurTrouve;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonneurNotifieRepository;
import com.bloodlink.request.repository.ReponseDonneurRepository;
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
class SuiviServiceTest {

    @Mock DemandeDonRepository demandeRepository;
    @Mock DonneurNotifieRepository notifieRepository;
    @Mock ReponseDonneurRepository reponseRepository;
    @InjectMocks SuiviService service;

    private final DemandeDon demande = DemandeDon.builder()
            .id(1L).centreId(3L).groupeSanguin(GroupeSanguin.O_NEGATIF).quantiteRequise(2)
            .niveauUrgence(NiveauUrgence.CRITIQUE).statut(StatutDemande.EN_COURS)
            .dateCreation(LocalDateTime.now()).build();

    private DonneurNotifie notifie(long donneurId, double km) {
        return DonneurNotifie.builder().demande(demande).donneurId(donneurId).distanceKm(km)
                .dateNotification(LocalDateTime.now()).build();
    }

    private ReponseDonneur reponse(long donneurId, TypeReponse type) {
        return ReponseDonneur.builder().demande(demande).donneurId(donneurId).reponse(type)
                .dateReponse(LocalDateTime.now()).build();
    }

    @Test
    void le_centre_voit_qui_a_confirme_decline_ou_pas_encore_repondu() {
        when(demandeRepository.findById(1L)).thenReturn(Optional.of(demande));
        when(notifieRepository.findByDemandeIdOrderByDistanceKmAsc(1L))
                .thenReturn(List.of(notifie(17, 2.3), notifie(25, 4.5), notifie(30, 6.0)));
        when(reponseRepository.findByDemandeIdOrderByDateReponseDesc(1L))
                .thenReturn(List.of(reponse(17, TypeReponse.CONFIRME), reponse(25, TypeReponse.DECLINE)));

        SuiviDemandeResponse suivi = service.suivre(1L);

        assertThat(suivi.notifies()).isEqualTo(3);
        assertThat(suivi.confirmes()).isEqualTo(1);
        assertThat(suivi.declines()).isEqualTo(1);
        assertThat(suivi.enAttente()).isEqualTo(1);
        assertThat(suivi.donneurs()).extracting(SuiviDonneurResponse::donneurId).containsExactly(17L, 25L, 30L);
        assertThat(suivi.donneurs()).extracting(SuiviDonneurResponse::etat)
                .containsExactly(EtatReponse.CONFIRME, EtatReponse.DECLINE, EtatReponse.EN_ATTENTE);
    }

    @Test
    void enregistre_les_donneurs_notifies_recus_de_kafka() {
        when(demandeRepository.findById(1L)).thenReturn(Optional.of(demande));
        var event = new DonneursTrouvesEvent("e1", 1L, "O_NEGATIF",
                List.of(new DonneurTrouve(17L, 2.3), new DonneurTrouve(25L, 4.5)), LocalDateTime.now());

        service.enregistrerNotifications(event);

        verify(notifieRepository, times(2)).save(any(DonneurNotifie.class));
    }

    @Test
    void ne_duplique_pas_un_donneur_deja_notifie() {
        when(demandeRepository.findById(1L)).thenReturn(Optional.of(demande));
        when(notifieRepository.existsByDemandeIdAndDonneurId(1L, 17L)).thenReturn(true);
        var event = new DonneursTrouvesEvent("e2", 1L, "O_NEGATIF",
                List.of(new DonneurTrouve(17L, 2.3), new DonneurTrouve(25L, 4.5)), LocalDateTime.now());

        service.enregistrerNotifications(event);

        verify(notifieRepository, times(1)).save(any(DonneurNotifie.class));
    }

    @Test
    void ignore_l_evenement_si_la_demande_est_inconnue() {
        when(demandeRepository.findById(99L)).thenReturn(Optional.empty());
        var event = new DonneursTrouvesEvent("e3", 99L, "O_NEGATIF",
                List.of(new DonneurTrouve(17L, 2.3)), LocalDateTime.now());

        service.enregistrerNotifications(event);

        verify(notifieRepository, never()).save(any());
    }

    @Test
    void suivi_d_une_demande_inconnue_renvoie_404() {
        when(demandeRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.suivre(99L))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}