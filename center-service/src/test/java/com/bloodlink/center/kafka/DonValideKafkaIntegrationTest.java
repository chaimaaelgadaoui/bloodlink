package com.bloodlink.center.kafka;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import com.bloodlink.center.event.DonValideEvent;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.DonComptabiliseRepository;
import com.bloodlink.center.repository.StockSangRepository;
import com.bloodlink.center.service.StockDonService;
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

/**
 * Bout en bout [SCRUM-80] : Kafka embarque -> consommateur -> service -> vrai PostgreSQL (Testcontainers).
 * Pas de @Transactional sur les tests : le consommateur tourne dans un autre thread et doit voir les donnees validees.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.consumer.auto-offset-reset=earliest"
})
@EmbeddedKafka(partitions = 1, topics = "don-valide", bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@Import(DonValideKafkaIntegrationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DonValideKafkaIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("center_don_valide_test")
                    .withReuse(false);
        }
    }

    private static final AtomicLong SEQUENCE = new AtomicLong(1000);

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private CentreRepository centreRepository;

    @Autowired
    private StockSangRepository stockRepository;

    @Autowired
    private DonComptabiliseRepository donRepository;

    @Autowired
    private StockDonService stockDonService;

    private Long nouveauCentre() {
        Centre centre = new Centre();
        centre.setUtilisateurId(SEQUENCE.incrementAndGet());
        centre.setNom("Centre test");
        centre.setAdresse("1 rue A");
        centre.setLatitude(33.5);
        centre.setLongitude(-7.5);
        return centreRepository.saveAndFlush(centre).getId();
    }

    /** L'evenement don-valide porte l'id du COMPTE du centre (auth-service), pas l'id de la fiche centre. */
    private Long compte(Long centreId) {
        return centreRepository.findById(centreId).orElseThrow().getUtilisateurId();
    }

    private void stock(Long centreId, GroupeSanguin groupe, int quantite, int seuil) {
        Centre centre = centreRepository.findById(centreId).orElseThrow();
        StockSang s = new StockSang();
        s.setCentre(centre);
        s.setGroupeSanguin(groupe);
        s.setQuantitePoches(quantite);
        s.setSeuilAlerte(seuil);
        s.setDateMAJ(java.time.Instant.now());
        stockRepository.saveAndFlush(s);
    }

    private Optional<StockSang> lire(Long centreId, GroupeSanguin groupe) {
        return stockRepository.findByCentreIdAndGroupeSanguin(centreId, groupe);
    }

    private static String json(String eventId, long donId, Long centreId, String groupe, int quantite) {
        return "{\"eventId\":\"" + eventId + "\",\"donId\":" + donId + ",\"demandeId\":42,\"donneurId\":17,\"centreId\":"
                + centreId + ",\"groupeSanguin\":\"" + groupe + "\",\"quantite\":" + quantite
                + ",\"dateDon\":\"2026-10-14T15:40:00\"}";
    }

    private void publier(String message) {
        kafkaTemplate.send("don-valide", "42", message);
    }

    /** Evenement "repere" publie apres les autres : quand il est traite, les precedents l'ont ete aussi (1 partition). */
    private void attendreTraitementDuRepere() {
        Long centreRepere = nouveauCentre();
        long donRepere = SEQUENCE.incrementAndGet();
        publier(json("evt-repere-" + donRepere, donRepere, compte(centreRepere), "A_POSITIF", 1));
        await().atMost(Duration.ofSeconds(30)).until(() -> donRepository.existsByDonId(donRepere));
    }

    @Test
    void donValide_augmenteLeStockDe1_criterAcceptation() {
        Long centreId = nouveauCentre();
        stock(centreId, GroupeSanguin.O_NEGATIF, 5, 10);
        long donId = SEQUENCE.incrementAndGet();

        publier(json("evt-" + donId, donId, compte(centreId), "O_NEGATIF", 1));

        await().atMost(Duration.ofSeconds(30))
                .until(() -> lire(centreId, GroupeSanguin.O_NEGATIF).orElseThrow().getQuantitePoches() == 6);
        StockSang apres = lire(centreId, GroupeSanguin.O_NEGATIF).orElseThrow();
        assertThat(apres.getSeuilAlerte()).isEqualTo(10);
        assertThat(apres.getDateMAJ()).isNotNull();
        assertThat(donRepository.existsByDonId(donId)).isTrue();
    }

    @Test
    void groupeSansStock_estCreeAvecSeuilZero() {
        Long centreId = nouveauCentre();
        long donId = SEQUENCE.incrementAndGet();

        publier(json("evt-" + donId, donId, compte(centreId), "AB_NEGATIF", 1));

        await().atMost(Duration.ofSeconds(30)).until(() -> lire(centreId, GroupeSanguin.AB_NEGATIF).isPresent());
        StockSang cree = lire(centreId, GroupeSanguin.AB_NEGATIF).orElseThrow();
        assertThat(cree.getQuantitePoches()).isEqualTo(1);
        assertThat(cree.getSeuilAlerte()).isZero();
    }

    @Test
    void memeEvenementRecuDeuxFois_oumemeDonAvecAutreEventId_ajouteUneSeulePoche() {
        Long centreId = nouveauCentre();
        stock(centreId, GroupeSanguin.B_POSITIF, 0, 3);
        long donId = SEQUENCE.incrementAndGet();
        String message = json("evt-" + donId, donId, compte(centreId), "B_POSITIF", 1);

        publier(message);
        publier(message);                                                        // rejeu a l'identique
        publier(json("autre-event-id", donId, compte(centreId), "B_POSITIF", 1));         // meme don republie, autre eventId
        attendreTraitementDuRepere();

        assertThat(lire(centreId, GroupeSanguin.B_POSITIF).orElseThrow().getQuantitePoches()).isEqualTo(1);
        assertThat(donRepository.findAll().stream().filter(d -> d.getDonId() == donId)).hasSize(1);
    }

    @Test
    void centreInconnuOuEvenementInvalide_nemodifieRien() {
        Long centreId = nouveauCentre();
        stock(centreId, GroupeSanguin.O_POSITIF, 2, 1);
        long donInconnu = SEQUENCE.incrementAndGet();
        long donGroupeInvalide = SEQUENCE.incrementAndGet();

        publier(json("evt-a", donInconnu, 987654L, "O_POSITIF", 1));              // centre inconnu
        publier(json("evt-b", donGroupeInvalide, compte(centreId), "O+", 1));             // groupe invalide
        publier("{message illisible");
        attendreTraitementDuRepere();

        assertThat(lire(centreId, GroupeSanguin.O_POSITIF).orElseThrow().getQuantitePoches()).isEqualTo(2);
        assertThat(donRepository.existsByDonId(donInconnu)).isFalse();
        assertThat(donRepository.existsByDonId(donGroupeInvalide)).isFalse();
    }

    @Test
    void vingtDonsSimultanes_ajoutentExactementVingtPoches() throws Exception {
        Long centreId = nouveauCentre();                      // aucun stock : la premiere ecriture le cree (course sur la creation)
        Long compteCentre = compte(centreId);
        int nombre = 20;
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<Boolean>> resultats = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            long donId = SEQUENCE.incrementAndGet();
            resultats.add(pool.submit(() -> {
                depart.await();
                return stockDonService.traiter(new DonValideEvent("evt-" + donId, donId, 42L, 17L, compteCentre,
                        "A_NEGATIF", 1, null));
            }));
        }
        depart.countDown();
        for (Future<Boolean> f : resultats) {
            assertThat(f.get(60, TimeUnit.SECONDS)).isTrue();
        }
        pool.shutdown();

        assertThat(lire(centreId, GroupeSanguin.A_NEGATIF).orElseThrow().getQuantitePoches()).isEqualTo(nombre);
        assertThat(stockRepository.findByCentreId(centreId)).hasSize(1);
    }

    @Test
    void memeDonTraiteParPlusieursThreads_neCompteQuUneFois() throws Exception {
        Long centreId = nouveauCentre();
        Long compteCentre = compte(centreId);
        long donId = SEQUENCE.incrementAndGet();
        int nombre = 8;
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<Boolean>> resultats = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            resultats.add(pool.submit(() -> {
                depart.await();
                return stockDonService.traiter(new DonValideEvent("evt-x", donId, 42L, 17L, compteCentre, "AB_POSITIF", 1, null));
            }));
        }
        depart.countDown();
        long comptabilises = 0;
        for (Future<Boolean> f : resultats) {
            if (f.get(60, TimeUnit.SECONDS)) {
                comptabilises++;
            }
        }
        pool.shutdown();

        assertThat(comptabilises).isEqualTo(1);
        assertThat(lire(centreId, GroupeSanguin.AB_POSITIF).orElseThrow().getQuantitePoches()).isEqualTo(1);
    }
}
