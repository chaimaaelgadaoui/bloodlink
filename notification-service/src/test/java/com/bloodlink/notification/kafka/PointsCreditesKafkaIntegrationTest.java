package com.bloodlink.notification.kafka;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import com.bloodlink.notification.client.DonneurContact;
import com.bloodlink.notification.client.DonneurContactClient;
import com.bloodlink.notification.entity.Canal;
import com.bloodlink.notification.entity.MotifEchec;
import com.bloodlink.notification.entity.Notification;
import com.bloodlink.notification.entity.StatutNotification;
import com.bloodlink.notification.entity.TypeNotification;
import com.bloodlink.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Confirmation de don [SCRUM-83], bout en bout cote notification-service : Kafka embarque (sans Docker) -> consommateur
 * -> service -> H2. Email simule (JavaMailSender mocke) et donor-service simule (DonneurContactClient mocke).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notification_confirmation_test;DB_CLOSE_DELAY=-1",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.consumer.auto-offset-reset=earliest"
})
@EmbeddedKafka(partitions = 1, topics = {"donneurs-trouves", "points-credites"},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@DirtiesContext
class PointsCreditesKafkaIntegrationTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private NotificationRepository repository;

    @MockitoBean
    private JavaMailSender mailSender;

    @MockitoBean
    private DonneurContactClient contactClient;

    private static String evenement(String eventId, long donId, long donneurId, int gagnes, int actuels, boolean change) {
        return "{\"eventId\":\"" + eventId + "\",\"donId\":" + donId + ",\"demandeId\":42,\"donneurId\":" + donneurId
                + ",\"pointsGagnes\":" + gagnes + ",\"pointsActuels\":" + actuels + ",\"pointsCumules\":" + actuels
                + ",\"niveau\":\"" + (change ? "ARGENT" : "BRONZE") + "\",\"niveauPrecedent\":\"BRONZE\",\"niveauChange\":" + change
                + ",\"dateCredit\":\"2026-11-08T10:00:00\"}";
    }

    private List<Notification> confirmations(long... donIds) {
        return repository.findAll().stream()
                .filter(n -> n.getType() == TypeNotification.CONFIRMATION_DON)
                .filter(n -> java.util.Arrays.stream(donIds).anyMatch(id -> id == n.getDonId()))
                .toList();
    }

    @Test
    void pointsCredites_envoieLEmailDeConfirmation_etTraceLaNotification() {
        when(contactClient.trouverParProfil(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", "+212600123456")));

        kafkaTemplate.send("points-credites", "17", evenement("evt-a", 9001, 17, 100, 500, true));

        await().atMost(Duration.ofSeconds(30)).until(() -> confirmations(9001).size() == 1);
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mail.capture());
        assertThat(mail.getValue().getTo()).containsExactly("sara@example.com");
        assertThat(mail.getValue().getSubject()).contains("Votre don est valide");
        assertThat(mail.getValue().getText())
                .contains("Vous avez gagne 100 points")
                .contains("Votre solde est maintenant de 500 points")
                .contains("Felicitations ! Vous passez au niveau Argent !");
        Notification n = confirmations(9001).get(0);
        assertThat(n.getStatut()).isEqualTo(StatutNotification.ENVOYEE);
        assertThat(n.getCanal()).isEqualTo(Canal.EMAIL);
        assertThat(n.getDonneurId()).isEqualTo(17L);
        assertThat(n.getEventId()).isEqualTo("evt-a");
    }

    @Test
    void memeEvenementRejoue_ouMemeDonAvecUnAutreEventId_neRenvoieQuUnSeulEmail() {
        when(contactClient.trouverParProfil(18L)).thenReturn(Optional.of(new DonneurContact(18L, "Omar", "omar@example.com", null)));
        String message = evenement("evt-b", 9002, 18, 100, 200, false);

        kafkaTemplate.send("points-credites", "18", message);
        kafkaTemplate.send("points-credites", "18", message);                                         // rejeu a l'identique
        kafkaTemplate.send("points-credites", "18", evenement("autre-id", 9002, 18, 100, 200, false)); // meme don, autre eventId
        when(contactClient.trouverParProfil(19L)).thenReturn(Optional.of(new DonneurContact(19L, "Lina", "lina@example.com", null)));
        kafkaTemplate.send("points-credites", "19", evenement("evt-repere", 9003, 19, 100, 100, false)); // repere (meme partition)

        await().atMost(Duration.ofSeconds(30)).until(() -> confirmations(9003).size() == 1);
        assertThat(confirmations(9002)).hasSize(1);
        ArgumentCaptor<SimpleMailMessage> mails = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(mails.capture());          // un pour le don 9002, un pour le repere 9003
        assertThat(mails.getAllValues()).flatExtracting(m -> List.of(m.getTo()))
                .containsExactlyInAnyOrder("omar@example.com", "lina@example.com");
    }

    @Test
    void smtpEnPanne_donneUnEchecTrace_donneurInconnu_aussi_et_leConsommateurContinue() {
        when(contactClient.trouverParProfil(20L)).thenReturn(Optional.of(new DonneurContact(20L, "Karim", "karim@example.com", null)));
        when(contactClient.trouverParProfil(21L)).thenReturn(Optional.empty());
        doThrow(new org.springframework.mail.MailSendException("550 5.7.0 Too many emails per second"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        kafkaTemplate.send("points-credites", "20", "{message illisible");
        kafkaTemplate.send("points-credites", "20", evenement("evt-c", 9004, 20, 100, 100, false));
        kafkaTemplate.send("points-credites", "21", evenement("evt-d", 9005, 21, 100, 100, false));

        await().atMost(Duration.ofSeconds(30)).until(() -> confirmations(9004, 9005).size() == 2);
        assertThat(confirmations(9004).get(0).getMotifEchec()).isEqualTo(MotifEchec.ENVOI_IMPOSSIBLE);
        assertThat(confirmations(9005).get(0).getMotifEchec()).isEqualTo(MotifEchec.DONNEUR_INTROUVABLE);
        assertThat(confirmations(9004, 9005)).extracting(Notification::getStatut).containsOnly(StatutNotification.ECHEC);
        reset(mailSender);
    }
}
