package com.bloodlink.center.kafka;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.service.ReserveService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Bout en bout : Kafka embarque -> CentreStatutConsumer -> vrai PostgreSQL -> reserves publiques. */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.consumer.auto-offset-reset=earliest"
})
@EmbeddedKafka(partitions = 1, topics = "centre-statut", bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@Import(CentreStatutKafkaIntegrationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CentreStatutKafkaIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("center_centre_statut_test")
                    .withReuse(false);
        }
    }

    private static final AtomicLong COMPTE = new AtomicLong(7000);

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private CentreRepository centreRepository;

    @Autowired
    private ReserveService reserveService;

    private Centre nouveauCentre(String nom) {
        Centre centre = new Centre();
        centre.setUtilisateurId(COMPTE.incrementAndGet());
        centre.setNom(nom);
        centre.setAdresse("1 rue A");
        centre.setLatitude(33.5);
        centre.setLongitude(-7.5);
        return centreRepository.saveAndFlush(centre);
    }

    private void publier(Long compte, boolean actif, String date) {
        kafkaTemplate.send("centre-statut", String.valueOf(compte),
                "{\"eventId\":\"evt-" + compte + "-" + date + "\",\"utilisateurId\":" + compte + ",\"actif\":" + actif
                        + ",\"dateChangement\":\"" + date + "\"}");
    }

    private boolean actif(Long id) {
        return centreRepository.findById(id).orElseThrow().isActif();
    }

    private boolean visibleDansLesReserves(String nom) {
        return reserveService.reservesPubliques().stream().anyMatch(r -> r.centre().nom().equals(nom));
    }

    @Test
    void nouveauCentre_estActifParDefaut() {
        Centre c = nouveauCentre("Centre neuf " + COMPTE.get());

        assertThat(actif(c.getId())).isTrue();
        assertThat(visibleDansLesReserves(c.getNom())).isTrue();
    }

    @Test
    void desactivation_retireLeCentreDesReserves_reactivation_leRemet() {
        Centre c = nouveauCentre("Centre statut " + COMPTE.get());

        publier(c.getUtilisateurId(), false, "2026-12-16T10:00:00Z");
        await().atMost(Duration.ofSeconds(30)).until(() -> !actif(c.getId()));
        assertThat(visibleDansLesReserves(c.getNom())).isFalse();
        assertThat(centreRepository.findById(c.getId()).orElseThrow().getStatutModifieLe())
                .isEqualTo(Instant.parse("2026-12-16T10:00:00Z"));

        publier(c.getUtilisateurId(), true, "2026-12-16T11:00:00Z");
        await().atMost(Duration.ofSeconds(30)).until(() -> actif(c.getId()));
        assertThat(visibleDansLesReserves(c.getNom())).isTrue();
    }

    @Test
    void evenementAncienRecuApresUnRecent_estIgnore() {
        Centre c = nouveauCentre("Centre ordre " + COMPTE.get());
        Centre repere = nouveauCentre("Centre repere " + COMPTE.get());

        publier(c.getUtilisateurId(), false, "2026-12-16T12:00:00Z");
        publier(c.getUtilisateurId(), true, "2026-12-16T09:00:00Z");      // plus ancien : ignore
        publier(repere.getUtilisateurId(), false, "2026-12-16T12:00:00Z");  // traite apres les deux precedents
        await().atMost(Duration.ofSeconds(30)).until(() -> !actif(repere.getId()));

        assertThat(actif(c.getId())).isFalse();
    }
}
