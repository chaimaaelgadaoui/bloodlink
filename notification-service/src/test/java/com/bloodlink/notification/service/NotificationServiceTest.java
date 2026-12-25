package com.bloodlink.notification.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.bloodlink.notification.client.DonneurContact;
import com.bloodlink.notification.client.DonneurContactClient;
import com.bloodlink.notification.client.DonneurServiceIndisponibleException;
import com.bloodlink.notification.entity.Canal;
import com.bloodlink.notification.entity.MotifEchec;
import com.bloodlink.notification.entity.Notification;
import com.bloodlink.notification.entity.StatutNotification;
import com.bloodlink.notification.event.DonneursTrouvesEvent;
import com.bloodlink.notification.event.DonneursTrouvesEvent.DonneurTrouve;
import com.bloodlink.notification.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailSendException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificationServiceTest {

    private DonneurContactClient contactClient;
    private EmailSender emailSender;
    private SmsSimuleSender smsSender;
    private NotificationRepository repository;
    private NotificationService service;

    @BeforeEach
    void init() {
        contactClient = mock(DonneurContactClient.class);
        emailSender = mock(EmailSender.class);
        smsSender = mock(SmsSimuleSender.class);
        repository = mock(NotificationRepository.class);
        service = new NotificationService(contactClient, emailSender, smsSender, repository);
    }

    private DonneursTrouvesEvent evenement(Long... donneurIds) {
        List<DonneurTrouve> donneurs = new ArrayList<>();
        for (Long id : donneurIds) {
            donneurs.add(new DonneurTrouve(id, 2.4));
        }
        return new DonneursTrouvesEvent("evt-1", 42L, "O_NEGATIF", donneurs, null);
    }

    private List<Notification> enregistrees(int attendu) {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository, times(attendu)).saveAndFlush(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void chaqueDonneurRecoitUnEmailEtUnSms_etChaqueNotificationEstTracee() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", "+212600123456")));
        when(contactClient.trouverParCompte(25L)).thenReturn(Optional.of(new DonneurContact(25L, "Omar", "omar@example.com", "+212611987654")));

        service.traiter(evenement(17L, 25L));

        verify(emailSender).envoyer(eq("sara@example.com"), contains("O_NEGATIF"), anyString());
        verify(emailSender).envoyer(eq("omar@example.com"), contains("O_NEGATIF"), anyString());
        verify(smsSender, times(2)).envoyer(anyString(), eq(42L), anyString());
        List<Notification> traces = enregistrees(4);
        assertThat(traces).allSatisfy(n -> {
            assertThat(n.getStatut()).isEqualTo(StatutNotification.ENVOYEE);
            assertThat(n.getMotifEchec()).isNull();
            assertThat(n.getEventId()).isEqualTo("evt-1");
            assertThat(n.getDemandeId()).isEqualTo(42L);
            assertThat(n.getDateEnvoi()).isNotNull();
        });
        assertThat(traces).extracting(Notification::getCanal)
                .containsExactlyInAnyOrder(Canal.EMAIL, Canal.EMAIL, Canal.SMS, Canal.SMS);
    }

    @Test
    void emailEnEchec_estTraceEnEchecSansArreterLesAutresDonneurs() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", "+212600123456")));
        when(contactClient.trouverParCompte(25L)).thenReturn(Optional.of(new DonneurContact(25L, "Omar", "omar@example.com", "+212611987654")));
        doThrow(new MailSendException("SMTP refuse sara@example.com")).when(emailSender)
                .envoyer(eq("sara@example.com"), anyString(), anyString());

        service.traiter(evenement(17L, 25L));

        List<Notification> traces = enregistrees(4);
        Notification emailSara = traces.stream()
                .filter(n -> n.getDonneurId() == 17L && n.getCanal() == Canal.EMAIL).findFirst().orElseThrow();
        assertThat(emailSara.getStatut()).isEqualTo(StatutNotification.ECHEC);
        assertThat(emailSara.getMotifEchec()).isEqualTo(MotifEchec.ENVOI_IMPOSSIBLE);
        Notification emailOmar = traces.stream()
                .filter(n -> n.getDonneurId() == 25L && n.getCanal() == Canal.EMAIL).findFirst().orElseThrow();
        assertThat(emailOmar.getStatut()).isEqualTo(StatutNotification.ENVOYEE);
        verify(emailSender).envoyer(eq("omar@example.com"), anyString(), anyString());
    }

    @Test
    void donneurIntrouvable_ouDonorServiceIndisponible_sontTracesEnEchecSurLesDeuxCanaux() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.empty());
        when(contactClient.trouverParCompte(25L)).thenThrow(new DonneurServiceIndisponibleException("donor-service indisponible", null));

        service.traiter(evenement(17L, 25L));

        List<Notification> traces = enregistrees(4);
        assertThat(traces).allSatisfy(n -> assertThat(n.getStatut()).isEqualTo(StatutNotification.ECHEC));
        assertThat(traces).filteredOn(n -> n.getDonneurId() == 17L)
                .extracting(Notification::getMotifEchec).containsOnly(MotifEchec.DONNEUR_INTROUVABLE);
        assertThat(traces).filteredOn(n -> n.getDonneurId() == 25L)
                .extracting(Notification::getMotifEchec).containsOnly(MotifEchec.CONTACT_INDISPONIBLE);
        verifyNoInteractions(emailSender, smsSender);
    }

    @Test
    void erreurInattendueSurLeContact_estTraceeEnEchecAuLieuDEtrePerdue() {
        when(contactClient.trouverParCompte(17L)).thenThrow(new IllegalStateException("No instances available"));

        service.traiter(evenement(17L));

        List<Notification> traces = enregistrees(2);
        assertThat(traces).extracting(Notification::getMotifEchec).containsOnly(MotifEchec.CONTACT_INDISPONIBLE);
        assertThat(traces).extracting(Notification::getStatut).containsOnly(StatutNotification.ECHEC);
    }

    @Test
    void donneursTrouves_chercheLeContactParCompte_jamaisParProfil() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(5L, "Sara", "sara@example.com", null)));

        service.traiter(evenement(17L));

        verify(contactClient).trouverParCompte(17L);
        verify(contactClient, never()).trouverParProfil(any());
        verify(emailSender).envoyer(eq("sara@example.com"), anyString(), anyString());
    }

    @Test
    void raison_masqueLesAdressesEtPrendLaCauseRacine() {
        Exception e = new MailSendException("Failed messages",
                new RuntimeException("550 5.7.0 Too many emails per second, rejected sara@example.com"));

        assertThat(NotificationService.raison(e)).isEqualTo("550 5.7.0 Too many emails per second, rejected ***")
                .doesNotContain("@");
    }

    @Test
    void emailOuTelephoneAbsent_donneUnEchecSurCeCanalSeulement() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", " ", "+212600123456")));
        when(contactClient.trouverParCompte(25L)).thenReturn(Optional.of(new DonneurContact(25L, "Omar", "omar@example.com", null)));

        service.traiter(evenement(17L, 25L));

        List<Notification> traces = enregistrees(4);
        Notification emailSara = traces.stream()
                .filter(n -> n.getDonneurId() == 17L && n.getCanal() == Canal.EMAIL).findFirst().orElseThrow();
        assertThat(emailSara.getMotifEchec()).isEqualTo(MotifEchec.EMAIL_ABSENT);
        Notification smsSara = traces.stream()
                .filter(n -> n.getDonneurId() == 17L && n.getCanal() == Canal.SMS).findFirst().orElseThrow();
        assertThat(smsSara.getStatut()).isEqualTo(StatutNotification.ENVOYEE);
        Notification smsOmar = traces.stream()
                .filter(n -> n.getDonneurId() == 25L && n.getCanal() == Canal.SMS).findFirst().orElseThrow();
        assertThat(smsOmar.getMotifEchec()).isEqualTo(MotifEchec.TELEPHONE_ABSENT);
        verify(emailSender, times(1)).envoyer(eq("omar@example.com"), anyString(), anyString());
    }

    @Test
    void evenementDejaTraite_neRenvoieRien() {
        when(repository.existsByEventIdAndDonneurIdAndCanal("evt-1", 17L, Canal.EMAIL)).thenReturn(true);
        when(repository.existsByEventIdAndDonneurIdAndCanal("evt-1", 17L, Canal.SMS)).thenReturn(true);

        service.traiter(evenement(17L));

        verifyNoInteractions(contactClient, emailSender, smsSender);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void canalDejaTraite_neRenvoiePasLEmailMaisEnvoieLeSmsManquant() {
        when(repository.existsByEventIdAndDonneurIdAndCanal("evt-1", 17L, Canal.EMAIL)).thenReturn(true);
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", "+212600123456")));

        service.traiter(evenement(17L));

        verify(emailSender, never()).envoyer(anyString(), anyString(), anyString());
        verify(smsSender).envoyer(anyString(), eq(42L), anyString());
        assertThat(enregistrees(1).get(0).getCanal()).isEqualTo(Canal.SMS);
    }

    @Test
    void traitementConcurrent_uniciteViolee_estIgnoreSansException() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", "+212600123456")));
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("doublon"));

        service.traiter(evenement(17L));

        verify(repository, times(2)).saveAndFlush(any());
    }

    @Test
    void evenementIncomplet_estIgnore() {
        service.traiter(new DonneursTrouvesEvent(null, 42L, "O_NEGATIF", List.of(), null));
        service.traiter(new DonneursTrouvesEvent("evt-1", null, "O_NEGATIF", List.of(), null));
        service.traiter(new DonneursTrouvesEvent("evt-1", 42L, "O_NEGATIF", null, null));
        service.traiter(null);

        verifyNoInteractions(contactClient, emailSender, smsSender, repository);
    }

    @Test
    void listeVide_necreeRien() {
        service.traiter(evenement());
        verifyNoInteractions(contactClient, emailSender, smsSender);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void groupeAvecRetourALaLigne_nePeutPasInjecterDansLeSujet() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", null)));
        DonneursTrouvesEvent event = new DonneursTrouvesEvent("evt-1", 42L, "O_NEGATIF\r\nBcc: x@y.z",
                List.of(new DonneurTrouve(17L, null)), null);

        service.traiter(event);

        ArgumentCaptor<String> sujet = ArgumentCaptor.forClass(String.class);
        verify(emailSender).envoyer(eq("sara@example.com"), sujet.capture(), anyString());
        assertThat(sujet.getValue()).doesNotContain("\r").doesNotContain("\n");
    }
}
