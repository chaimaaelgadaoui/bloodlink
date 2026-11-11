package com.bloodlink.center.repository;

import java.sql.Connection;
import java.time.Instant;

import javax.sql.DataSource;

import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(RepositoryPersistenceTest.ContainerConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RepositoryPersistenceTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ContainerConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("center_repository_test")
                    .withReuse(false);
        }
    }

    @Autowired
    private PostgreSQLContainer<?> postgres;

    @Autowired
    private CentreRepository centreRepository;

    @Autowired
    private StockSangRepository stockSangRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void verifierConnexionAuConteneurTemporaire() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getURL()).isEqualTo(postgres.getJdbcUrl());
            assertThat(connection.getCatalog()).isEqualTo("center_repository_test");
        }
    }

    @Test
    void enregistrerEtRelireCentre() {
        Centre centre = nouveauCentre();
        assertThat(centre.getId()).isNull();

        Centre saved = centreRepository.saveAndFlush(centre);
        Long id = saved.getId();
        assertThat(id).isNotNull();
        entityManager.clear();

        Centre reloaded = centreRepository.findById(id).orElseThrow();
        assertThat(reloaded).isNotSameAs(saved);
        assertThat(reloaded.getId()).isEqualTo(id);
        verifierAttributsCentre(reloaded);
    }

    @Test
    void enregistrerEtRelireStockAvecSonCentre() {
        Centre centre = centreRepository.saveAndFlush(nouveauCentre());
        Long centreId = centre.getId();
        Instant dateMAJ = Instant.parse("2026-11-04T10:15:30.123456Z");
        StockSang stock = new StockSang();
        stock.setCentre(centre);
        stock.setGroupeSanguin(GroupeSanguin.O_POSITIF);
        stock.setQuantitePoches(12);
        stock.setSeuilAlerte(4);
        stock.setDateMAJ(dateMAJ);
        assertThat(stock.getId()).isNull();

        StockSang saved = stockSangRepository.saveAndFlush(stock);
        Long stockId = saved.getId();
        assertThat(stockId).isNotNull();
        entityManager.clear();

        StockSang reloaded = stockSangRepository.findById(stockId).orElseThrow();
        assertThat(reloaded).isNotSameAs(saved);
        assertThat(reloaded.getId()).isEqualTo(stockId);
        assertThat(reloaded.getGroupeSanguin()).isEqualTo(GroupeSanguin.O_POSITIF);
        assertThat(reloaded.getQuantitePoches()).isEqualTo(12);
        assertThat(reloaded.getSeuilAlerte()).isEqualTo(4);
        assertThat(reloaded.getDateMAJ()).isEqualTo(dateMAJ);
        assertThat(reloaded.getCentre().getId()).isEqualTo(centreId);
        verifierAttributsCentre(reloaded.getCentre());
    }

    private Centre nouveauCentre() {
        Centre centre = new Centre();
        centre.setNom("Centre de test");
        centre.setAdresse("10 rue du Test");
        centre.setLatitude(48.8566);
        centre.setLongitude(2.3522);
        centre.setTelephone("+33100000000");
        return centre;
    }

    private void verifierAttributsCentre(Centre centre) {
        assertThat(centre.getNom()).isEqualTo("Centre de test");
        assertThat(centre.getAdresse()).isEqualTo("10 rue du Test");
        assertThat(centre.getLatitude()).isEqualTo(48.8566);
        assertThat(centre.getLongitude()).isEqualTo(2.3522);
        assertThat(centre.getTelephone()).isEqualTo("+33100000000");
    }
}
