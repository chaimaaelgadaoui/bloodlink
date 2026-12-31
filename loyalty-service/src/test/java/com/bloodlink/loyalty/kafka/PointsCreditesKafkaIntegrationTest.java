package com.bloodlink.loyalty.kafka;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import com.bloodlink.loyalty.client.DonneurIdentiteClient;
import com.bloodlink.loyalty.entity.EvenementSortant;
import com.bloodlink.loyalty.event.DonValideEvent;
import com.bloodlink.loyalty.repository.EvenementSortantRepository;
import com.bloodlink.loyalty.service.PointsService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * Publication de points-credites [SCRUM-83] : don-valide -> credit -> boite d'envoi -> topic points-credites.
 * Kafka embarque + vrai PostgreSQL (Testcontainers, Docker requis), publieur de la boite d'envoi actif.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "loyalty.outbox.actif=true",
        "loyalty.outbox.intervalle-ms=200"
})
@EmbeddedKafka(partitions = 1, topics = {"don-valide", "points-credites"},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@Import(PointsCreditesKafkaIntegrationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PointsCreditesKafkaIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("loyalty_points_credites_test");
        }
    }

    private static final AtomicLong DON = new AtomicLong(2000);
    private static final AtomicLong DONNEUR = new AtomicLong(7000);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** donor-service simule : le compte N correspond au profil donneur N. */
    @MockitoBean
    private DonneurIdentiteClient identite;

    @BeforeEach
    void compteEgalProfil() {
        when(identite.donneurIdPourCompte(anyLong())).thenAnswer(inv -> Optional.of(inv.getArgument(0, Long.class)));
    }

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private PointsService pointsService;

    @Autowired
    private EvenementSortantRepository outboxRepository;

    private static KafkaConsumer<String, String> consommateur;
    private final List<ConsumerRecord<String, String>> recus = new ArrayList<>();

    @BeforeAll
    static void creerConsommateur(@Autowired EmbeddedKafkaBroker broker) {
        Map<String, Object> props = KafkaTestUtils.consumerProps("test-points-credites", "true", broker);
        props.put("auto.offset.reset", "earliest");
        consommateur = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer());
        consommateur.subscribe(List.of("points-credites"));
    }

    @AfterAll
    static void fermer() {
        if (consommateur != null) {
            consommateur.close();
        }
    }

    private static String json(long donId, long donneurId) {
        return "{\"eventId\":\"evt-" + donId + "\",\"donId\":" + donId + ",\"demandeId\":42,\"donneurId\":" + donneurId
                + ",\"centreId\":3,\"groupeSanguin\":\"O_NEGATIF\",\"quantite\":1,\"dateDon\":\"2026-11-08T10:00:00\"}";
    }

    /** Lit les evenements points-credites jusqu'a en trouver un pour ce don (ou echoue apres 30 s). */
    private JsonNode attendreEvenementDuDon(long donId) {
        JsonNode[] trouve = new JsonNode[1];
        await().atMost(Duration.ofSeconds(30)).until(() -> {
            consommateur.poll(Duration.ofMillis(300)).forEach(recus::add);
            for (ConsumerRecord<String, String> r : recus) {
                JsonNode n = JSON.readTree(r.value());
                if (n.get("donId").asLong() == donId) {
                    trouve[0] = n;
                    return true;
                }
            }
            return false;
        });
        return trouve[0];
    }

    private long nombreEvenementsDuDon(long donId) {
        return recus.stream().filter(r -> JSON.readTree(r.value()).get("donId").asLong() == donId).count();
    }

    @Test
    void donValide_publieUnEvenementPointsCredites_avecLaCleDonneurId() {
        long donneur = DONNEUR.incrementAndGet();
        long donId = DON.incrementAndGet();

        kafkaTemplate.send("don-valide", "42", json(donId, donneur));

        JsonNode e = attendreEvenementDuDon(donId);
        assertThat(e.get("donneurId").asLong()).isEqualTo(donneur);
        assertThat(e.get("demandeId").asLong()).isEqualTo(42L);
        assertThat(e.get("pointsGagnes").asInt()).isEqualTo(100);
        assertThat(e.get("pointsActuels").asInt()).isEqualTo(100);
        assertThat(e.get("pointsCumules").asInt()).isEqualTo(100);
        assertThat(e.get("niveau").asText()).isEqualTo("BRONZE");
        assertThat(e.get("niveauChange").asBoolean()).isFalse();
        assertThat(recus.stream().filter(r -> JSON.readTree(r.value()).get("donId").asLong() == donId)
                .findFirst().orElseThrow().key()).isEqualTo(String.valueOf(donneur));
    }

    @Test
    void cinquiemeDon_publieNiveauChangeBronzeVersArgent() {
        long donneur = DONNEUR.incrementAndGet();
        long dernier = 0;
        for (int i = 1; i <= 5; i++) {
            dernier = DON.incrementAndGet();
            pointsService.traiter(new DonValideEvent("evt-" + dernier, dernier, 42L, donneur, 3L, "O_NEGATIF", 1, null));
        }

        JsonNode e = attendreEvenementDuDon(dernier);

        assertThat(e.get("pointsGagnes").asInt()).isEqualTo(100);
        assertThat(e.get("pointsActuels").asInt()).isEqualTo(500);
        assertThat(e.get("niveau").asText()).isEqualTo("ARGENT");
        assertThat(e.get("niveauPrecedent").asText()).isEqualTo("BRONZE");
        assertThat(e.get("niveauChange").asBoolean()).isTrue();
    }

    @Test
    void donRejoue_neProduitQuUnSeulEvenement() {
        long donneur = DONNEUR.incrementAndGet();
        long donId = DON.incrementAndGet();
        String message = json(donId, donneur);

        kafkaTemplate.send("don-valide", "42", message);
        kafkaTemplate.send("don-valide", "42", message);                                     // rejeu a l'identique
        kafkaTemplate.send("don-valide", "42", message.replace("evt-" + donId, "autre-id")); // meme don, autre eventId
        long repere = DON.incrementAndGet();
        kafkaTemplate.send("don-valide", "42", json(repere, DONNEUR.incrementAndGet()));     // repere : les precedents sont traites

        attendreEvenementDuDon(repere);
        attendreEvenementDuDon(donId);
        assertThat(nombreEvenementsDuDon(donId)).isEqualTo(1);
    }

    @Test
    void evenementResteEnAttenteDansLaBoite_puisEstPublie() {
        long donId = DON.incrementAndGet();
        long donneur = DONNEUR.incrementAndGet();
        String payload = "{\"eventId\":\"manuel-" + donId + "\",\"donId\":" + donId + ",\"demandeId\":42,\"donneurId\":" + donneur
                + ",\"pointsGagnes\":100,\"pointsActuels\":100,\"pointsCumules\":100,\"niveau\":\"BRONZE\","
                + "\"niveauPrecedent\":\"BRONZE\",\"niveauChange\":false,\"dateCredit\":\"2026-11-08T10:00:00\"}";
        EvenementSortant ligne = outboxRepository.saveAndFlush(
                new EvenementSortant("points-credites", String.valueOf(donneur), payload, Instant.now()));

        attendreEvenementDuDon(donId);

        await().atMost(Duration.ofSeconds(10)).until(() ->
                outboxRepository.findById(ligne.getId()).orElseThrow().getPublieLe() != null);
        assertThat(outboxRepository.findById(ligne.getId()).orElseThrow().getTentatives()).isZero();
    }
}
