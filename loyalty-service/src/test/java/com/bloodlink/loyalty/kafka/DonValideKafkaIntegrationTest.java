package com.bloodlink.loyalty.kafka;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.bloodlink.loyalty.client.DonneurIdentiteClient;
import com.bloodlink.loyalty.client.DonneurServiceIndisponibleException;
import com.bloodlink.loyalty.config.KafkaConsumerConfig;
import com.bloodlink.loyalty.entity.NiveauFidelite;
import com.bloodlink.loyalty.entity.PointsDonneur;
import com.bloodlink.loyalty.event.DonValideEvent;
import com.bloodlink.loyalty.repository.DonCrediteRepository;
import com.bloodlink.loyalty.repository.PointsDonneurRepository;
import com.bloodlink.loyalty.service.PointsService;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * Bout en bout [SCRUM-81] : Kafka embarque -> consommateur -> service -> vrai PostgreSQL (Testcontainers, Docker requis).
 * Valeurs par defaut : 100 points par don, ARGENT a 500, OR a 1500.
 * Pas de @Transactional : le consommateur tourne dans un autre thread et doit voir les donnees validees.
 * Le donor-service est simule : par defaut le compte N correspond au profil donneur N.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "loyalty.kafka.reprise.intervalle-initial-ms=200",
        "loyalty.kafka.reprise.intervalle-max-ms=500",
        "loyalty.kafka.reprise.duree-max-ms=3000"
})
@EmbeddedKafka(partitions = 1, topics = {"don-valide", KafkaConsumerConfig.TOPIC_DLT}, bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@Import(DonValideKafkaIntegrationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DonValideKafkaIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("loyalty_don_valide_test");
        }
    }

    private static final AtomicLong DON = new AtomicLong(1000);
    private static final AtomicLong DONNEUR = new AtomicLong(5000);

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private PointsDonneurRepository pointsRepository;

    @Autowired
    private DonCrediteRepository donRepository;

    @Autowired
    private PointsService pointsService;

    @Autowired
    private EmbeddedKafkaBroker broker;

    @MockitoBean
    private DonneurIdentiteClient identite;

    @BeforeEach
    void compteEgalProfil() {
        when(identite.donneurIdPourCompte(anyLong())).thenAnswer(inv -> Optional.of(inv.getArgument(0, Long.class)));
    }

    private static String json(String eventId, long donId, long donneurId) {
        return "{\"eventId\":\"" + eventId + "\",\"donId\":" + donId + ",\"demandeId\":42,\"donneurId\":" + donneurId
                + ",\"centreId\":3,\"groupeSanguin\":\"O_NEGATIF\",\"quantite\":1,\"dateDon\":\"2026-10-14T15:40:00\"}";
    }

    /** Publie un don et attend qu'il soit traite. */
    private void donnerEtAttendre(long donneurId) {
        long donId = DON.incrementAndGet();
        kafkaTemplate.send("don-valide", "42", json("evt-" + donId, donId, donneurId));
        await().atMost(Duration.ofSeconds(30)).until(() -> donRepository.existsByDonId(donId));
    }

    private PointsDonneur lire(long donneurId) {
        return pointsRepository.findByDonneurId(donneurId).orElseThrow();
    }

    private boolean traiterDirect(long donneurId) {
        long donId = DON.incrementAndGet();
        return pointsService.traiter(new DonValideEvent("evt-" + donId, donId, 42L, donneurId, 3L, "O_NEGATIF", 1, null));
    }

    @Test
    void premierDon_creeLaLigne_etCredite100Points_Bronze() {
        long donneur = DONNEUR.incrementAndGet();
        assertThat(pointsRepository.findByDonneurId(donneur)).isEmpty();

        donnerEtAttendre(donneur);

        PointsDonneur p = lire(donneur);
        assertThat(p.getPointsActuels()).isEqualTo(100);
        assertThat(p.getPointsCumules()).isEqualTo(100);
        assertThat(p.getNombreDonsTotal()).isEqualTo(1);
        assertThat(p.getNiveau()).isEqualTo(NiveauFidelite.BRONZE);
    }

    @Test
    void niveauChangeExactementAuSeuil_argentAu5eDon_criterAcceptation() {
        long donneur = DONNEUR.incrementAndGet();

        for (int i = 1; i <= 4; i++) {
            donnerEtAttendre(donneur);
        }
        assertThat(lire(donneur).getPointsCumules()).isEqualTo(400);
        assertThat(lire(donneur).getNiveau()).isEqualTo(NiveauFidelite.BRONZE);

        donnerEtAttendre(donneur);                              // 5e don : 500 points exactement

        assertThat(lire(donneur).getPointsCumules()).isEqualTo(500);
        assertThat(lire(donneur).getPointsActuels()).isEqualTo(500);
        assertThat(lire(donneur).getNombreDonsTotal()).isEqualTo(5);
        assertThat(lire(donneur).getNiveau()).isEqualTo(NiveauFidelite.ARGENT);
    }

    @Test
    void niveauOrExactementAuSeuil_15eDon() {
        long donneur = DONNEUR.incrementAndGet();

        for (int i = 1; i <= 14; i++) {
            assertThat(traiterDirect(donneur)).isTrue();
        }
        assertThat(lire(donneur).getPointsCumules()).isEqualTo(1400);
        assertThat(lire(donneur).getNiveau()).isEqualTo(NiveauFidelite.ARGENT);

        assertThat(traiterDirect(donneur)).isTrue();            // 15e don : 1500 points exactement

        assertThat(lire(donneur).getPointsCumules()).isEqualTo(1500);
        assertThat(lire(donneur).getNiveau()).isEqualTo(NiveauFidelite.OR);
    }

    @Test
    void niveauNeBaissePasQuandLeSoldeDiminue() {
        long donneur = DONNEUR.incrementAndGet();
        for (int i = 1; i <= 5; i++) {
            traiterDirect(donneur);
        }
        // simule un echange de recompense (SCRUM-82) : le solde baisse, les points cumules non
        PointsDonneur p = lire(donneur);
        p.setPointsActuels(0);
        pointsRepository.saveAndFlush(p);

        traiterDirect(donneur);

        PointsDonneur apres = lire(donneur);
        assertThat(apres.getPointsActuels()).isEqualTo(100);
        assertThat(apres.getPointsCumules()).isEqualTo(600);
        assertThat(apres.getNiveau()).isEqualTo(NiveauFidelite.ARGENT);
    }

    @Test
    void memeEvenementRecuDeuxFois_ouMemeDonAvecAutreEventId_creditentUneSeuleFois() {
        long donneur = DONNEUR.incrementAndGet();
        long donId = DON.incrementAndGet();
        String message = json("evt-" + donId, donId, donneur);

        kafkaTemplate.send("don-valide", "42", message);
        kafkaTemplate.send("don-valide", "42", message);                                  // rejeu a l'identique
        kafkaTemplate.send("don-valide", "42", json("autre-event-id", donId, donneur));   // meme don, autre eventId
        donnerEtAttendre(DONNEUR.incrementAndGet());                                      // repere : les messages precedents sont traites

        PointsDonneur p = lire(donneur);
        assertThat(p.getPointsCumules()).isEqualTo(100);
        assertThat(p.getNombreDonsTotal()).isEqualTo(1);
        assertThat(donRepository.findAll().stream().filter(d -> d.getDonId() == donId)).hasSize(1);
    }

    @Test
    void evenementInvalideOuIllisible_neModifieRien() {
        long avant = pointsRepository.count();

        kafkaTemplate.send("don-valide", "42", "{message illisible");
        kafkaTemplate.send("don-valide", "42", "{\"eventId\":\"x\",\"donId\":" + DON.incrementAndGet() + "}");   // donneurId absent
        donnerEtAttendre(DONNEUR.incrementAndGet());                                                            // repere

        assertThat(pointsRepository.count()).isEqualTo(avant + 1);                                              // seulement la ligne du repere
    }

    @Test
    void vingtDonsSimultanesDuMemeDonneur_creditentExactementVingtFois() throws Exception {
        long donneur = DONNEUR.incrementAndGet();           // aucune ligne : la premiere ecriture la cree (course sur la creation)
        int nombre = 20;
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<Boolean>> resultats = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            resultats.add(pool.submit(() -> {
                depart.await();
                return traiterDirect(donneur);
            }));
        }
        depart.countDown();
        for (Future<Boolean> f : resultats) {
            assertThat(f.get(60, TimeUnit.SECONDS)).isTrue();
        }
        pool.shutdown();

        PointsDonneur p = lire(donneur);
        assertThat(p.getPointsActuels()).isEqualTo(2000);
        assertThat(p.getPointsCumules()).isEqualTo(2000);
        assertThat(p.getNombreDonsTotal()).isEqualTo(20);
        assertThat(p.getNiveau()).isEqualTo(NiveauFidelite.OR);
        assertThat(pointsRepository.findAll().stream().filter(x -> x.getDonneurId() == donneur)).hasSize(1);
    }

    @Test
    void memeDonTraiteParPlusieursThreads_neCompteQuUneFois() throws Exception {
        long donneur = DONNEUR.incrementAndGet();
        long donId = DON.incrementAndGet();
        int nombre = 8;
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<Boolean>> resultats = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            resultats.add(pool.submit(() -> {
                depart.await();
                return pointsService.traiter(new DonValideEvent("evt-x", donId, 42L, donneur, 3L, "O_NEGATIF", 1, null));
            }));
        }
        depart.countDown();
        long credites = 0;
        for (Future<Boolean> f : resultats) {
            if (f.get(60, TimeUnit.SECONDS)) {
                credites++;
            }
        }
        pool.shutdown();

        assertThat(credites).isEqualTo(1);
        assertThat(lire(donneur).getPointsCumules()).isEqualTo(100);
        assertThat(lire(donneur).getNombreDonsTotal()).isEqualTo(1);
    }

    @Test
    void donneursDifferentsEnParallele_ontChacunLeurPropreTotal() throws Exception {
        int donneurs = 6;
        int donsParDonneur = 5;
        long premier = DONNEUR.addAndGet(1);
        for (int i = 1; i < donneurs; i++) {
            DONNEUR.incrementAndGet();
        }
        ExecutorService pool = Executors.newFixedThreadPool(donneurs * donsParDonneur);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<Boolean>> resultats = new ArrayList<>();
        for (int d = 0; d < donneurs; d++) {
            long donneur = premier + d;
            for (int i = 0; i < donsParDonneur; i++) {
                resultats.add(pool.submit(() -> {
                    depart.await();
                    return traiterDirect(donneur);
                }));
            }
        }
        depart.countDown();
        for (Future<Boolean> f : resultats) {
            assertThat(f.get(90, TimeUnit.SECONDS)).isTrue();
        }
        pool.shutdown();

        for (int d = 0; d < donneurs; d++) {
            PointsDonneur p = lire(premier + d);
            assertThat(p.getPointsCumules()).isEqualTo(500);
            assertThat(p.getNiveau()).isEqualTo(NiveauFidelite.ARGENT);
        }
    }

    @Test
    void donorServiceIndisponiblePuisRevenu_lesPointsSontCreditesQuandMeme() {
        long donneur = DONNEUR.incrementAndGet();
        when(identite.donneurIdPourCompte(donneur))
                .thenThrow(new DonneurServiceIndisponibleException("donor-service indisponible", null))
                .thenThrow(new DonneurServiceIndisponibleException("donor-service indisponible", null))
                .thenReturn(Optional.of(donneur));

        donnerEtAttendre(donneur);

        assertThat(lire(donneur).getPointsCumules()).isEqualTo(100);
    }

    @Test
    void donorServiceIndisponibleTropLongtemps_leMessagePartDansLaDlt() {
        long donneur = DONNEUR.incrementAndGet();
        long donId = DON.incrementAndGet();
        when(identite.donneurIdPourCompte(donneur))
                .thenThrow(new DonneurServiceIndisponibleException("donor-service indisponible", null));

        Map<String, Object> config = KafkaTestUtils.consumerProps(broker, "test-dlt-" + donId, false);
        config.put("auto.offset.reset", "earliest");
        try (Consumer<String, String> dlt = new DefaultKafkaConsumerFactory<>(config,
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            broker.consumeFromAnEmbeddedTopic(dlt, KafkaConsumerConfig.TOPIC_DLT);
            kafkaTemplate.send("don-valide", "42", json("evt-" + donId, donId, donneur));

            await().atMost(Duration.ofSeconds(30)).until(() -> {
                for (ConsumerRecord<String, String> r : KafkaTestUtils.getRecords(dlt, Duration.ofSeconds(1))) {
                    if (r.value().contains("\"donId\":" + donId + ",")) {
                        return true;
                    }
                }
                return false;
            });
        }
        assertThat(donRepository.existsByDonId(donId)).isFalse();
        assertThat(pointsRepository.findByDonneurId(donneur)).isEmpty();
    }
}
