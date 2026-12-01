package com.bloodlink.donor.chiffrement;

import static org.assertj.core.api.Assertions.assertThat;

import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DonneurRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** [SCRUM-102] Critere du ticket : les donnees deja presentes (en clair) sont chiffrees par la migration. */
@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false", "server.port=8081",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:donor_migration;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.listener.auto-startup=false",
        "bloodlink.documents.dossier=target/test-uploads-migration"
})
class MigrationChiffrementTest {

    @DynamicPropertySource
    static void cleDeChiffrement(DynamicPropertyRegistry registre) {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        registre.add("bloodlink.chiffrement.cle", () -> Base64.getEncoder().encodeToString(cle));
    }

    @Autowired
    private MigrationChiffrement migration;

    @Autowired
    private ChiffrementDonnees chiffrement;

    @Autowired
    private DonneurRepository donneurs;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Un ancien donneur enregistre en clair est chiffre, puis relu normalement")
    void ancienDonneurEnClairEstChiffre() {
        // Comme avant SCRUM-102 : la ligne est ecrite directement en clair, sans passer par l'application
        jdbc.update("insert into donneur (nom, email, telephone, groupe_sanguin, date_naissance, poids, "
                        + "latitude, longitude, date_dernier_don, statut_eligibilite) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "Ancien Donneur", "ancien@bloodlink.ma", "0611111111", "A+", "1990-01-15", "68.0",
                34.0, -6.8, "2026-06-01", "ELIGIBLE");
        Long id = jdbc.queryForObject("select id from donneur where email = ?", Long.class, "ancien@bloodlink.ma");

        int chiffrees = migration.chiffrerDonneesEnClair();

        assertThat(chiffrees).isEqualTo(5); // nom, telephone, date de naissance, poids, date du dernier don
        Map<String, Object> ligne = jdbc.queryForMap(
                "select nom, telephone, date_naissance, poids, date_dernier_don, groupe_sanguin from donneur where id = ?", id);
        assertThat((String) ligne.get("nom")).startsWith("v1:").doesNotContain("Ancien");
        assertThat((String) ligne.get("telephone")).startsWith("v1:").doesNotContain("0611111111");
        assertThat((String) ligne.get("date_naissance")).startsWith("v1:");
        assertThat((String) ligne.get("poids")).startsWith("v1:");
        assertThat((String) ligne.get("date_dernier_don")).startsWith("v1:");
        assertThat(ligne.get("groupe_sanguin")).isEqualTo("A+");

        Donneur relu = donneurs.findById(id).orElseThrow();
        assertThat(relu.getNom()).isEqualTo("Ancien Donneur");
        assertThat(relu.getTelephone()).isEqualTo("0611111111");
        assertThat(relu.getDateNaissance()).isEqualTo(LocalDate.of(1990, 1, 15));
        assertThat(relu.getPoids()).isEqualTo(68.0);
        assertThat(relu.getDateDernierDon()).isEqualTo(LocalDate.of(2026, 6, 1));

        // Relancer la migration ne rechiffre rien : elle est sans danger
        assertThat(migration.chiffrerDonneesEnClair()).isZero();
    }

    @Test
    @DisplayName("Un ancien document en clair sur le disque est chiffre, et reste lisible par l'application")
    void ancienDocumentEnClairEstChiffre() throws IOException {
        Path dossier = Paths.get("target/test-uploads-migration").toAbsolutePath();
        Files.createDirectories(dossier);
        Path ancien = dossier.resolve("ancien-document-test.pdf");
        byte[] pdf = "%PDF-1.7 ancienne analyse".getBytes(StandardCharsets.US_ASCII);
        Files.write(ancien, pdf);
        try {
            migration.chiffrerFichiersEnClair();

            byte[] surLeDisque = Files.readAllBytes(ancien);
            assertThat(ChiffrementDonnees.estFichierChiffre(surLeDisque)).isTrue();
            assertThat(chiffrement.dechiffrerFichier(surLeDisque)).isEqualTo(pdf);
            assertThat(migration.chiffrerFichiersEnClair()).isZero(); // deja chiffre : rien a refaire
        } finally {
            Files.deleteIfExists(ancien);
        }
    }
}
