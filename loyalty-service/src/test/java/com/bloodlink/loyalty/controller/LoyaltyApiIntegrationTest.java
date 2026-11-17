package com.bloodlink.loyalty.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.bloodlink.loyalty.client.DonneurIdentiteClient;
import com.bloodlink.loyalty.client.DonneurServiceIndisponibleException;
import com.bloodlink.loyalty.entity.NiveauFidelite;
import com.bloodlink.loyalty.entity.PointsDonneur;
import com.bloodlink.loyalty.entity.StatutEchange;
import com.bloodlink.loyalty.repository.EchangeRecompenseRepository;
import com.bloodlink.loyalty.repository.PointsDonneurRepository;
import com.bloodlink.loyalty.repository.RecompenseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API de recompenses [SCRUM-82] contre un vrai PostgreSQL (Testcontainers, Docker requis), donor-service simule.
 * Pas de @Transactional : les scenarios concurrents ont besoin de vraies transactions.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
@Import(LoyaltyApiIntegrationTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class LoyaltyApiIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("loyalty_api_test");
        }
    }

    private static final AtomicLong COMPTE = new AtomicLong(7000);
    private static final AtomicLong PROFIL = new AtomicLong(300);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PointsDonneurRepository pointsRepository;

    @Autowired
    private RecompenseRepository recompenseRepository;

    @Autowired
    private EchangeRecompenseRepository echangeRepository;

    @MockitoBean
    private DonneurIdentiteClient identiteClient;

    /** Un donneur : compte, profil (via le donor-service simule) et ligne de points. */
    private record Donneur(long compte, long profil) {
    }

    private Donneur donneur(int pointsActuels, int pointsCumules, NiveauFidelite niveau) {
        Donneur d = new Donneur(COMPTE.incrementAndGet(), PROFIL.incrementAndGet());
        when(identiteClient.donneurIdPourCompte(d.compte())).thenReturn(Optional.of(d.profil()));
        PointsDonneur p = new PointsDonneur();
        p.setDonneurId(d.profil());
        p.setPointsActuels(pointsActuels);
        p.setPointsCumules(pointsCumules);
        p.setNiveau(niveau);
        p.setNombreDonsTotal(pointsCumules / 100);
        pointsRepository.saveAndFlush(p);
        return d;
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder b) {
        return b.header("X-User-Id", "1").header("X-User-Role", "ADMIN");
    }

    private MockHttpServletRequestBuilder donneur(MockHttpServletRequestBuilder b, Donneur d) {
        return b.header("X-User-Id", String.valueOf(d.compte())).header("X-User-Role", "DONNEUR");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String corps) {
        return b.contentType(MediaType.APPLICATION_JSON).content(corps);
    }

    private JsonNode lire(MvcResult r) throws Exception {
        return JSON.readTree(r.getResponse().getContentAsString());
    }

    private long creerPartenaire() throws Exception {
        MvcResult r = mockMvc.perform(admin(json(post("/api/loyalty/partenaires"),
                        "{\"nom\":\"Cafe Test\",\"type\":\"RESTAURATION\",\"adresse\":\"1 rue A\"}")))
                .andExpect(status().isCreated()).andReturn();
        return lire(r).get("id").asLong();
    }

    private long creerRecompense(long partenaireId, int cout, int stock) throws Exception {
        MvcResult r = mockMvc.perform(admin(json(post("/api/loyalty/recompenses"),
                        "{\"nom\":\"Cafe offert\",\"description\":\"Un cafe\",\"type\":\"BON\",\"coutPoints\":" + cout
                                + ",\"stockDisponible\":" + stock + ",\"partenaireId\":" + partenaireId + "}")))
                .andExpect(status().isCreated()).andReturn();
        return lire(r).get("id").asLong();
    }

    private long recompense(int cout, int stock) throws Exception {
        return creerRecompense(creerPartenaire(), cout, stock);
    }

    private MvcResult echanger(Donneur d, long recompenseId) throws Exception {
        return mockMvc.perform(donneur(json(post("/api/loyalty/echanges"), "{\"recompenseId\":" + recompenseId + "}"), d))
                .andReturn();
    }

    private int statutHttp(MockHttpServletRequestBuilder requete) throws Exception {
        return mockMvc.perform(requete).andReturn().getResponse().getStatus();
    }

    @Test
    void parcoursComplet_catalogue_echange_code_utilisation() throws Exception {
        Donneur d = donneur(500, 500, NiveauFidelite.ARGENT);
        long recompenseId = recompense(300, 3);

        mockMvc.perform(donneur(get("/api/loyalty/recompenses/" + recompenseId), d))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coutPoints").value(300))
                .andExpect(jsonPath("$.stockDisponible").value(3))
                .andExpect(jsonPath("$.disponible").value(true))
                .andExpect(jsonPath("$.partenaire.nom").value("Cafe Test"));

        MvcResult r = echanger(d, recompenseId);
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        JsonNode corps = lire(r);
        String code = corps.get("echange").get("code").asText();
        assertThat(code).matches("^BL-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$");
        assertThat(corps.get("echange").get("statut").asText()).isEqualTo("GENERE");
        assertThat(corps.get("echange").get("pointsDepenses").asInt()).isEqualTo(300);
        assertThat(corps.get("pointsRestants").asInt()).isEqualTo(200);

        // points actuels baisses, points cumules et niveau intacts, stock baisse
        mockMvc.perform(donneur(get("/api/loyalty/mes-points"), d))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsActuels").value(200))
                .andExpect(jsonPath("$.pointsCumules").value(500))
                .andExpect(jsonPath("$.niveau").value("ARGENT"));
        assertThat(recompenseRepository.findById(recompenseId).orElseThrow().getStockDisponible()).isEqualTo(2);
        mockMvc.perform(donneur(get("/api/loyalty/mes-echanges"), d))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value(code));

        // l'ADMIN verifie puis utilise le code : une seule fois
        mockMvc.perform(admin(get("/api/loyalty/codes/" + code)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("GENERE"));
        mockMvc.perform(admin(post("/api/loyalty/codes/" + code + "/utiliser")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("UTILISE"))
                .andExpect(jsonPath("$.dateUtilisation").exists());
        mockMvc.perform(admin(post("/api/loyalty/codes/" + code + "/utiliser")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CODE_DEJA_UTILISE"));
        mockMvc.perform(admin(get("/api/loyalty/codes/" + code)))
                .andExpect(jsonPath("$.statut").value("UTILISE"));
    }

    @Test
    void unCodeNePeutEtreUtiliseQuUneFois_etCodeInconnuOuMalForme_404() throws Exception {
        Donneur d = donneur(300, 300, NiveauFidelite.BRONZE);
        String code = lire(echanger(d, recompense(300, 1))).get("echange").get("code").asText();

        mockMvc.perform(admin(post("/api/loyalty/codes/" + code.toLowerCase() + "/utiliser"))).andExpect(status().isOk());
        mockMvc.perform(admin(post("/api/loyalty/codes/" + code + "/utiliser"))).andExpect(status().isConflict());
        mockMvc.perform(admin(post("/api/loyalty/codes/BL-ZZZZ-ZZZZ-ZZZZ/utiliser")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CODE_INCONNU"));
        mockMvc.perform(admin(post("/api/loyalty/codes/nimporte-quoi/utiliser"))).andExpect(status().isNotFound());
        assertThat(echangeRepository.existsByCodeUtilisation(code)).isTrue();
    }

    @Test
    void dixUtilisationsSimultanees_dUnMemeCode_exactementUneReussit() throws Exception {
        Donneur d = donneur(300, 300, NiveauFidelite.BRONZE);
        String code = lire(echanger(d, recompense(300, 1))).get("echange").get("code").asText();
        int nombre = 10;
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<Integer>> resultats = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            resultats.add(pool.submit(() -> {
                depart.await();
                return statutHttp(admin(post("/api/loyalty/codes/" + code + "/utiliser")));
            }));
        }
        depart.countDown();
        List<Integer> statuts = new ArrayList<>();
        for (Future<Integer> f : resultats) {
            statuts.add(f.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(statuts.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(statuts.stream().filter(s -> s == 409).count()).isEqualTo(nombre - 1);
        var echange = echangeRepository.trouverParCode(code).orElseThrow();
        assertThat(echange.getStatut()).isEqualTo(StatutEchange.UTILISE);
    }

    @Test
    void deuxEchangesSimultanes_avecUnSoldePourUnSeul_unReussitUnEstRefuse() throws Exception {
        Donneur d = donneur(300, 600, NiveauFidelite.ARGENT);
        long recompenseId = recompense(300, 5);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<MvcResult>> resultats = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            resultats.add(pool.submit(() -> {
                depart.await();
                return echanger(d, recompenseId);
            }));
        }
        depart.countDown();
        List<MvcResult> r = new ArrayList<>();
        for (Future<MvcResult> f : resultats) {
            r.add(f.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        List<Integer> statuts = r.stream().map(x -> x.getResponse().getStatus()).sorted().toList();
        assertThat(statuts).containsExactly(201, 409);
        MvcResult refuse = r.stream().filter(x -> x.getResponse().getStatus() == 409).findFirst().orElseThrow();
        assertThat(lire(refuse).get("code").asText()).isEqualTo("SOLDE_INSUFFISANT");
        PointsDonneur p = pointsRepository.findByDonneurId(d.profil()).orElseThrow();
        assertThat(p.getPointsActuels()).isZero();
        assertThat(p.getPointsCumules()).isEqualTo(600);
        assertThat(recompenseRepository.findById(recompenseId).orElseThrow().getStockDisponible()).isEqualTo(4);
        assertThat(echangeRepository.findByDonneurId(d.profil())).hasSize(1);
    }

    @Test
    void cinqDonneursPourUneRecompenseEnStock1_unSeulReussit_stockJamaisNegatif() throws Exception {
        long recompenseId = recompense(300, 1);
        int nombre = 5;
        List<Donneur> donneurs = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            donneurs.add(donneur(300, 300, NiveauFidelite.BRONZE));
        }
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<MvcResult>> resultats = new ArrayList<>();
        for (Donneur d : donneurs) {
            resultats.add(pool.submit(() -> {
                depart.await();
                return echanger(d, recompenseId);
            }));
        }
        depart.countDown();
        List<MvcResult> r = new ArrayList<>();
        for (Future<MvcResult> f : resultats) {
            r.add(f.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(r.stream().filter(x -> x.getResponse().getStatus() == 201).count()).isEqualTo(1);
        List<MvcResult> refuses = r.stream().filter(x -> x.getResponse().getStatus() == 409).toList();
        assertThat(refuses).hasSize(nombre - 1);
        for (MvcResult refus : refuses) {
            assertThat(lire(refus).get("code").asText()).isEqualTo("STOCK_EPUISE");
        }
        assertThat(recompenseRepository.findById(recompenseId).orElseThrow().getStockDisponible()).isZero();
        // seuls les donneurs refuses ont conserve leurs 300 points
        long intacts = donneurs.stream()
                .filter(d -> pointsRepository.findByDonneurId(d.profil()).orElseThrow().getPointsActuels() == 300).count();
        assertThat(intacts).isEqualTo(nombre - 1);
    }

    @Test
    void erreursMetier_soldeInsuffisant_stockEpuise_recompenseInconnue() throws Exception {
        Donneur pauvre = donneur(100, 100, NiveauFidelite.BRONZE);
        long chere = recompense(300, 5);
        long epuisee = recompense(50, 0);

        mockMvc.perform(donneur(json(post("/api/loyalty/echanges"), "{\"recompenseId\":" + chere + "}"), pauvre))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SOLDE_INSUFFISANT"));
        mockMvc.perform(donneur(json(post("/api/loyalty/echanges"), "{\"recompenseId\":" + epuisee + "}"), pauvre))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STOCK_EPUISE"));
        mockMvc.perform(donneur(json(post("/api/loyalty/echanges"), "{\"recompenseId\":987654}"), pauvre))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("RECOMPENSE_INCONNUE"));

        PointsDonneur p = pointsRepository.findByDonneurId(pauvre.profil()).orElseThrow();
        assertThat(p.getPointsActuels()).isEqualTo(100);
        assertThat(echangeRepository.findByDonneurId(pauvre.profil())).isEmpty();
        assertThat(recompenseRepository.findById(chere).orElseThrow().getStockDisponible()).isEqualTo(5);
    }

    @Test
    void donneurSansLigneDePoints_voitZero_etNePeutPasEchanger() throws Exception {
        Donneur d = new Donneur(COMPTE.incrementAndGet(), PROFIL.incrementAndGet());
        when(identiteClient.donneurIdPourCompte(d.compte())).thenReturn(Optional.of(d.profil()));
        long recompenseId = recompense(100, 5);

        mockMvc.perform(donneur(get("/api/loyalty/mes-points"), d))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsActuels").value(0))
                .andExpect(jsonPath("$.niveau").value("BRONZE"));
        mockMvc.perform(donneur(json(post("/api/loyalty/echanges"), "{\"recompenseId\":" + recompenseId + "}"), d))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SOLDE_INSUFFISANT"));
        mockMvc.perform(donneur(get("/api/loyalty/mes-echanges"), d))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void profilDonneurAbsent_404_donorServiceIndisponible_503() throws Exception {
        long compteSansProfil = COMPTE.incrementAndGet();
        when(identiteClient.donneurIdPourCompte(compteSansProfil)).thenReturn(Optional.empty());
        long compteEnPanne = COMPTE.incrementAndGet();
        when(identiteClient.donneurIdPourCompte(compteEnPanne))
                .thenThrow(new DonneurServiceIndisponibleException("donor-service indisponible", null));

        mockMvc.perform(get("/api/loyalty/mes-points").header("X-User-Id", String.valueOf(compteSansProfil))
                        .header("X-User-Role", "DONNEUR"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROFIL_DONNEUR_ABSENT"));
        mockMvc.perform(get("/api/loyalty/mes-points").header("X-User-Id", String.valueOf(compteEnPanne))
                        .header("X-User-Role", "DONNEUR"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("DONOR_SERVICE_INDISPONIBLE"));
        mockMvc.perform(json(post("/api/loyalty/echanges"), "{\"recompenseId\":1}")
                        .header("X-User-Id", String.valueOf(compteEnPanne)).header("X-User-Role", "DONNEUR"))
                .andExpect(status().isServiceUnavailable());
        // le catalogue et l'administration n'ont pas besoin du donor-service
        mockMvc.perform(get("/api/loyalty/recompenses").header("X-User-Id", String.valueOf(compteEnPanne)))
                .andExpect(status().isOk());
    }

    @Test
    void authentification_et_roles() throws Exception {
        Donneur d = donneur(500, 500, NiveauFidelite.ARGENT);
        String corpsPartenaire = "{\"nom\":\"X\"}";

        mockMvc.perform(get("/api/loyalty/recompenses")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/loyalty/recompenses").header("X-User-Id", "abc")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/loyalty/mes-points")).andExpect(status().isUnauthorized());
        mockMvc.perform(donneur(json(post("/api/loyalty/partenaires"), corpsPartenaire), d)).andExpect(status().isForbidden());
        mockMvc.perform(donneur(post("/api/loyalty/codes/BL-ABCD-EFGH-JKMN/utiliser"), d)).andExpect(status().isForbidden());
        mockMvc.perform(donneur(get("/api/loyalty/codes/BL-ABCD-EFGH-JKMN"), d)).andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/loyalty/partenaires"), corpsPartenaire).header("X-User-Id", "5")
                .header("X-User-Role", "CENTRE")).andExpect(status().isForbidden());
        // un ADMIN n'est pas un donneur
        mockMvc.perform(admin(get("/api/loyalty/mes-points"))).andExpect(status().isForbidden());
        mockMvc.perform(admin(json(post("/api/loyalty/echanges"), "{\"recompenseId\":1}"))).andExpect(status().isForbidden());
    }

    @Test
    void validation_400() throws Exception {
        long partenaireId = creerPartenaire();
        Donneur d = donneur(500, 500, NiveauFidelite.ARGENT);

        mockMvc.perform(admin(json(post("/api/loyalty/partenaires"), "{\"nom\":\" \"}"))).andExpect(status().isBadRequest());
        mockMvc.perform(admin(json(post("/api/loyalty/recompenses"),
                "{\"nom\":\"R\",\"coutPoints\":0,\"stockDisponible\":1,\"partenaireId\":" + partenaireId + "}")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(admin(json(post("/api/loyalty/recompenses"),
                "{\"nom\":\"R\",\"coutPoints\":10,\"stockDisponible\":-1,\"partenaireId\":" + partenaireId + "}")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(admin(json(post("/api/loyalty/recompenses"), "{\"nom\":\"R\",\"coutPoints\":10,\"stockDisponible\":1}")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(admin(json(post("/api/loyalty/recompenses"),
                "{\"nom\":\"R\",\"coutPoints\":10,\"stockDisponible\":1,\"partenaireId\":987654}")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PARTENAIRE_INCONNU"));
        mockMvc.perform(donneur(json(post("/api/loyalty/echanges"), "{}"), d)).andExpect(status().isBadRequest());
        mockMvc.perform(donneur(json(post("/api/loyalty/echanges"), "{pas du json"), d)).andExpect(status().isBadRequest());
        mockMvc.perform(donneur(get("/api/loyalty/recompenses/abc"), d)).andExpect(status().isBadRequest());
        mockMvc.perform(donneur(get("/api/loyalty/recompenses/987654"), d)).andExpect(status().isNotFound());
    }

    @Test
    void gestionDuCatalogue_parLAdmin_filtreDisponibles_sansSuppression() throws Exception {
        long partenaireId = creerPartenaire();
        long dispo = creerRecompense(partenaireId, 100, 2);
        long epuisee = creerRecompense(partenaireId, 200, 0);
        Donneur d = donneur(0, 0, NiveauFidelite.BRONZE);

        MvcResult tous = mockMvc.perform(donneur(get("/api/loyalty/recompenses"), d)).andExpect(status().isOk()).andReturn();
        MvcResult disponibles = mockMvc.perform(donneur(get("/api/loyalty/recompenses?disponibles=true"), d))
                .andExpect(status().isOk()).andReturn();
        assertThat(ids(lire(tous))).contains(dispo, epuisee);
        assertThat(ids(lire(disponibles))).contains(dispo).doesNotContain(epuisee);

        // reapprovisionnement et changement de cout par l'ADMIN
        mockMvc.perform(admin(json(put("/api/loyalty/recompenses/" + epuisee),
                "{\"nom\":\"Cafe offert\",\"description\":\"Reapprovisionne\",\"type\":\"BON\",\"coutPoints\":250,\"stockDisponible\":7}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockDisponible").value(7))
                .andExpect(jsonPath("$.coutPoints").value(250))
                .andExpect(jsonPath("$.partenaire.id").value(partenaireId));
        mockMvc.perform(donneur(json(put("/api/loyalty/recompenses/" + epuisee),
                "{\"nom\":\"X\",\"coutPoints\":1,\"stockDisponible\":1}"), d)).andExpect(status().isForbidden());
        mockMvc.perform(admin(json(put("/api/loyalty/recompenses/987654"),
                "{\"nom\":\"X\",\"coutPoints\":1,\"stockDisponible\":1}"))).andExpect(status().isNotFound());
        mockMvc.perform(donneur(get("/api/loyalty/partenaires"), d)).andExpect(status().isOk());
        // pas de suppression
        mockMvc.perform(admin(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/loyalty/recompenses/" + dispo))).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void leCoutFigeNeChangePasLesEchangesDejaFaits() throws Exception {
        Donneur d = donneur(500, 500, NiveauFidelite.ARGENT);
        long recompenseId = recompense(200, 5);
        echanger(d, recompenseId);

        mockMvc.perform(admin(json(put("/api/loyalty/recompenses/" + recompenseId),
                "{\"nom\":\"Cafe offert\",\"coutPoints\":400,\"stockDisponible\":4}"))).andExpect(status().isOk());

        mockMvc.perform(donneur(get("/api/loyalty/mes-echanges"), d))
                .andExpect(jsonPath("$[0].pointsDepenses").value(200));
    }

    private static List<Long> ids(JsonNode tableau) {
        List<Long> ids = new ArrayList<>();
        tableau.forEach(n -> ids.add(n.get("id").asLong()));
        return ids;
    }
}
