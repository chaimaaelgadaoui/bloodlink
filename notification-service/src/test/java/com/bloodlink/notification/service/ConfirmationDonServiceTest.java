package com.bloodlink.notification.service;

import java.util.Optional;

import com.bloodlink.notification.client.DonneurContact;
import com.bloodlink.notification.client.DonneurContactClient;
import com.bloodlink.notification.client.DonneurServiceIndisponibleException;
import com.bloodlink.notification.entity.Canal;
import com.bloodlink.notification.entity.MotifEchec;
import com.bloodlink.notification.entity.Notification;
import com.bloodlink.notification.entity.StatutNotification;
import com.bloodlink.notification.entity.TypeNotification;
import com.bloodlink.notification.event.PointsCreditesEvent;
import com.bloodlink.notification.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailSendException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ConfirmationDonServiceTest {

    private DonneurContactClient contactClient;
    private EmailSender emailSender;
    private NotificationRepository repository;
    private ConfirmationDonService service;

    @BeforeEach
    void init() {
        contactClient = mock(DonneurContactClient.class);
        emailSender = mock(EmailSender.class);
        repository = mock(NotificationRepository.class);
        service = new ConfirmationDonService(contactClient, emailSender, repository);
        when(contactClient.trouverParProfil(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", "+212600123456")));
    }

    private PointsCreditesEvent evenement(boolean niveauChange, String niveau, String precedent, int gagnes, int actuels) {
        return new PointsCreditesEvent("evt-1", 108L, 42L, 17L, gagnes, actuels, actuels, niveau, precedent, niveauChange, null);
    }

    private PointsCreditesEvent simple() {
        return evenement(false, "BRONZE", "BRONZE", 100, 200);
    }

    private Notification trace() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    @Test
    void confirmation_envoyeeEtTracee() {
        assertThat(service.traiter(simple())).isTrue();

        ArgumentCaptor<String> texte = ArgumentCaptor.forClass(String.class);
        verify(emailSender).envoyer(eq("sara@example.com"), eq("BloodLink - Merci ! Votre don est valide"), texte.capture());
        Notification n = trace();
        assertThat(n.getType()).isEqualTo(TypeNotification.CONFIRMATION_DON);
        assertThat(n.getDonId()).isEqualTo(108L);
        assertThat(n.getDonneurId()).isEqualTo(17L);
        assertThat(n.getDemandeId()).isEqualTo(42L);
        assertThat(n.getEventId()).isEqualTo("evt-1");
        assertThat(n.getCanal()).isEqualTo(Canal.EMAIL);
        assertThat(n.getStatut()).isEqualTo(StatutNotification.ENVOYEE);
        assertThat(n.getMotifEchec()).isNull();
        assertThat(n.getDateEnvoi()).isNotNull();
    }

    @Test
    void contenuDeLEmail_confirmation_pointsGagnes_total_niveau() {
        service.traiter(evenement(false, "ARGENT", "ARGENT", 100, 700));

        ArgumentCaptor<String> texte = ArgumentCaptor.forClass(String.class);
        verify(emailSender).envoyer(anyString(), anyString(), texte.capture());
        assertThat(texte.getValue())
                .contains("Bonjour Sara")
                .contains("Votre don a bien ete valide")
                .contains("Vous avez gagne 100 points")
                .contains("Votre solde est maintenant de 700 points")
                .contains("Votre niveau : Argent")
                .doesNotContain("Felicitations");
    }

    @Test
    void changementDeNiveau_ajouteUnMessageSpecial() {
        service.traiter(evenement(true, "ARGENT", "BRONZE", 100, 500));

        ArgumentCaptor<String> texte = ArgumentCaptor.forClass(String.class);
        verify(emailSender).envoyer(anyString(), anyString(), texte.capture());
        assertThat(texte.getValue())
                .contains("Votre niveau : Argent")
                .contains("Felicitations ! Vous passez au niveau Argent !");
    }

    @Test
    void pointsCredites_chercheLeContactParProfil_jamaisParCompte() {
        service.traiter(simple());

        verify(contactClient).trouverParProfil(17L);
        verify(contactClient, never()).trouverParCompte(any());
    }

    @Test
    void libellesDeNiveau() {
        assertThat(ConfirmationDonService.libelleNiveau("BRONZE")).isEqualTo("Bronze");
        assertThat(ConfirmationDonService.libelleNiveau("ARGENT")).isEqualTo("Argent");
        assertThat(ConfirmationDonService.libelleNiveau("OR")).isEqualTo("Or");
        assertThat(ConfirmationDonService.libelleNiveau(null)).isEqualTo("Bronze");
    }

    @Test
    void donDejaConfirme_neRenvoieRien() {
        when(repository.existsByDonIdAndCanal(108L, Canal.EMAIL)).thenReturn(true);

        assertThat(service.traiter(simple())).isFalse();

        verifyNoInteractions(contactClient, emailSender);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void emailEnEchec_estTraceEnEchecSansException() {
        doThrow(new MailSendException("550 Too many emails per second sara@example.com")).when(emailSender)
                .envoyer(anyString(), anyString(), anyString());

        assertThat(service.traiter(simple())).isFalse();

        Notification n = trace();
        assertThat(n.getStatut()).isEqualTo(StatutNotification.ECHEC);
        assertThat(n.getMotifEchec()).isEqualTo(MotifEchec.ENVOI_IMPOSSIBLE);
    }

    @Test
    void donneurIntrouvable_ouDonorServiceIndisponible_ouEmailAbsent_sontTraces() {
        when(contactClient.trouverParProfil(18L)).thenReturn(Optional.empty());
        when(contactClient.trouverParProfil(19L)).thenThrow(new DonneurServiceIndisponibleException("indisponible", null));
        when(contactClient.trouverParProfil(20L)).thenThrow(new IllegalStateException("No instances available"));
        when(contactClient.trouverParProfil(21L)).thenReturn(Optional.of(new DonneurContact(21L, "Omar", " ", null)));

        for (long id : new long[] {18L, 19L, 20L, 21L}) {
            service.traiter(new PointsCreditesEvent("evt-" + id, 200L + id, 42L, id, 100, 100, 100, "BRONZE", "BRONZE", false, null));
        }

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository, org.mockito.Mockito.times(4)).saveAndFlush(captor.capture());
        assertThat(captor.getAllValues()).extracting(Notification::getMotifEchec).containsExactly(
                MotifEchec.DONNEUR_INTROUVABLE, MotifEchec.CONTACT_INDISPONIBLE, MotifEchec.CONTACT_INDISPONIBLE,
                MotifEchec.EMAIL_ABSENT);
        assertThat(captor.getAllValues()).extracting(Notification::getStatut).containsOnly(StatutNotification.ECHEC);
        verifyNoInteractions(emailSender);
    }

    @Test
    void traitementConcurrent_uniciteViolee_estIgnoreSansException() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("doublon"));

        assertThat(service.traiter(simple())).isTrue();
    }

    @Test
    void evenementIncomplet_estIgnore() {
        assertThat(service.traiter(null)).isFalse();
        assertThat(service.traiter(new PointsCreditesEvent(null, 108L, 42L, 17L, 100, 100, 100, "BRONZE", "BRONZE", false, null))).isFalse();
        assertThat(service.traiter(new PointsCreditesEvent("e", null, 42L, 17L, 100, 100, 100, "BRONZE", "BRONZE", false, null))).isFalse();
        assertThat(service.traiter(new PointsCreditesEvent("e", 108L, 42L, null, 100, 100, 100, "BRONZE", "BRONZE", false, null))).isFalse();
        assertThat(service.traiter(new PointsCreditesEvent("e", 108L, null, 17L, 100, 100, 100, "BRONZE", "BRONZE", false, null))).isFalse();

        verifyNoInteractions(contactClient, emailSender);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void nomAvecRetourALaLigne_neCasseNiLeSujetNiLeCorps() {
        when(contactClient.trouverParProfil(22L)).thenReturn(Optional.of(new DonneurContact(22L, "Eve\r\nBcc: x@y.z", "eve@example.com", null)));

        service.traiter(new PointsCreditesEvent("e", 300L, 42L, 22L, 100, 100, 100, "BRONZE", "BRONZE", false, null));

        ArgumentCaptor<String> sujet = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> texte = ArgumentCaptor.forClass(String.class);
        verify(emailSender).envoyer(eq("eve@example.com"), sujet.capture(), texte.capture());
        assertThat(sujet.getValue()).doesNotContain("\n");
        assertThat(texte.getValue().lines().findFirst().orElse("")).isEqualTo("Bonjour Eve Bcc: x@y.z,");
    }
}
