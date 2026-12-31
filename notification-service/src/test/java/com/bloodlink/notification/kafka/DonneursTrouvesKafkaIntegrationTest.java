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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Bout en bout cote notification-service : Kafka embarque (sans Docker) -> consommateur -> service -> H2.
 * Email simule (JavaMailSender mocke) et donor-service simule (DonneurContactClient mocke).
 */
@SpringBootTest(properties = {
        // base H2 propre a ce test : @DirtiesContext + create-drop ne doivent pas supprimer les tables des autres contextes
        "spring.datasource.url=jdbc:h2:mem:notification_kafka_test;DB_CLOSE_DELAY=-1",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.consumer.auto-offset-reset=earliest"
})
@EmbeddedKafka(partitions = 1, topics = "donneurs-trouves", bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@DirtiesContext
class DonneursTrouvesKafkaIntegrationTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private NotificationRepository repository;

    @MockitoBean
    private JavaMailSender mailSender;

    @MockitoBean
    private DonneurContactClient contactClient;

    private List<Notification> traces(String... eventIds) {
        List<String> ids = List.of(eventIds);
        return repository.findAll().stream().filter(n -> ids.contains(n.getEventId())).toList();
    }

    private static String evenement(String eventId, long... donneurs) {
        StringBuilder liste = new StringBuilder();
        for (long id : donneurs) {
            if (liste.length() > 0) {
                liste.append(',');
            }
            liste.append("{\"donneurId\":").append(id).append(",\"distanceKm\":2.4}");
        }
        return "{\"eventId\":\"" + eventId + "\",\"demandeId\":42,\"groupeSanguin\":\"O_NEGATIF\",\"donneurs\":["
                + liste + "],\"dateMatching\":\"2026-10-14T10:15:03\"}";
    }

    @Test
    void chaqueDonneurTrouveRecoitUnEmail_laNotificationEstTracee_et_unDoublonEstIgnore() {
        when(contactClient.trouverParCompte(17L)).thenReturn(Optional.of(new DonneurContact(17L, "Sara", "sara@example.com", "+212600123456")));
        when(contactClient.trouverParCompte(25L)).thenReturn(Optional.of(new DonneurContact(25L, "Omar", "omar@example.com", "+212611987654")));
        when(contactClient.trouverParCompte(31L)).thenReturn(Optional.empty());
        String message = evenement("evt-kafka-1", 17, 25, 31);

        kafkaTemplate.send("donneurs-trouves", "42", message);

        await().atMost(Duration.ofSeconds(30)).until(() -> traces("evt-kafka-1").size() == 6);
        List<Notification> traces = traces("evt-kafka-1");
        // donneurs 17 et 25 : email + SMS envoyes ; donneur 31 : echec sur les deux canaux
        assertThat(traces).filteredOn(n -> n.getDonneurId() != 31L)
                .allSatisfy(n -> assertThat(n.getStatut()).isEqualTo(StatutNotification.ENVOYEE))
                .extracting(Notification::getCanal).containsExactlyInAnyOrder(Canal.EMAIL, Canal.EMAIL, Canal.SMS, Canal.SMS);
        assertThat(traces).filteredOn(n -> n.getDonneurId() == 31L).hasSize(2)
                .allSatisfy(n -> {
                    assertThat(n.getStatut()).isEqualTo(StatutNotification.ECHEC);
                    assertThat(n.getMotifEchec()).isEqualTo(MotifEchec.DONNEUR_INTROUVABLE);
                });
        assertThat(traces).allSatisfy(n -> {
            assertThat(n.getEventId()).isEqualTo("evt-kafka-1");
            assertThat(n.getDemandeId()).isEqualTo(42L);
            assertThat(n.getDateEnvoi()).isNotNull();
        });
        ArgumentCaptor<SimpleMailMessage> mails = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(mails.capture());
        assertThat(mails.getAllValues()).flatExtracting(m -> List.of(m.getTo()))
                .containsExactlyInAnyOrder("sara@example.com", "omar@example.com");

        // meme evenement recu une 2e fois : aucun nouvel email, aucune nouvelle ligne
        kafkaTemplate.send("donneurs-trouves", "42", message);
        // puis un evenement different, qui sert de repere : quand il est traite, le doublon l'a ete aussi
        when(contactClient.trouverParCompte(40L)).thenReturn(Optional.of(new DonneurContact(40L, "Lina", "lina@example.com", null)));
        kafkaTemplate.send("donneurs-trouves", "43", evenement("evt-kafka-2", 40));
        await().atMost(Duration.ofSeconds(30)).until(() -> traces("evt-kafka-2").size() == 2);
        verify(mailSender, times(3)).send(any(SimpleMailMessage.class));
        assertThat(traces("evt-kafka-1")).hasSize(6);
    }

    @Test
    void smtpEnPanne_donneUnEchecTrace_et_leConsommateurContinue() {
        when(contactClient.trouverParCompte(50L)).thenReturn(Optional.of(new DonneurContact(50L, "Karim", "karim@example.com", "+212622000000")));
        when(contactClient.trouverParCompte(51L)).thenReturn(Optional.of(new DonneurContact(51L, "Nora", "nora@example.com", "+212633000000")));
        doThrow(new org.springframework.mail.MailSendException("SMTP en panne")).when(mailSender)
                .send(any(SimpleMailMessage.class));

        kafkaTemplate.send("donneurs-trouves", "44", "{message illisible");
        kafkaTemplate.send("donneurs-trouves", "44", evenement("evt-kafka-3", 50, 51));

        await().atMost(Duration.ofSeconds(30)).until(() -> traces("evt-kafka-3").size() == 4);
        List<Notification> traces = traces("evt-kafka-3");
        assertThat(traces).filteredOn(n -> n.getCanal() == Canal.EMAIL)
                .allSatisfy(n -> {
                    assertThat(n.getStatut()).isEqualTo(StatutNotification.ECHEC);
                    assertThat(n.getMotifEchec()).isEqualTo(MotifEchec.ENVOI_IMPOSSIBLE);
                });
        assertThat(traces).filteredOn(n -> n.getCanal() == Canal.SMS)
                .allSatisfy(n -> assertThat(n.getStatut()).isEqualTo(StatutNotification.ENVOYEE));
        verify(mailSender, atLeast(2)).send(any(SimpleMailMessage.class));
    }
}
