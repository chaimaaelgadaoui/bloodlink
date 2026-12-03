package com.bloodlink.donor.chiffrement;

import static org.assertj.core.api.Assertions.assertThat;

import com.bloodlink.donor.entity.DocumentDonneur;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DocumentDonneurRepository;
import com.bloodlink.donor.repository.DonneurRepository;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * [SCRUM-102] Critere du ticket : en lisant directement la table (comme avec psql), les champs sensibles
 * sont illisibles, mais l'application les relit normalement, et le matching (groupe sanguin, position) marche.
 * Base H2 en memoire : ne touche jamais les vraies donnees.
 */
@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false", "server.port=8081",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:donor_chiffrement;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.listener.auto-startup=false",
        "bloodlink.documents.dossier=target/test-uploads"
})
class ChiffrementEnBaseTest {

    @DynamicPropertySource
    static void cleDeChiffrement(DynamicPropertyRegistry registre) {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        registre.add("bloodlink.chiffrement.cle", () -> Base64.getEncoder().encodeToString(cle));
    }

    @Autowired
    private DonneurRepository donneurs;

    @Autowired
    private DocumentDonneurRepository documents;

    @Autowired
    private JdbcTemplate jdbc;

    private Donneur nouveauDonneur(String email) {
        Donneur d = new Donneur();
        d.setNom("Youssef Alaoui");
        d.setEmail(email);
        d.setTelephone("0612345678");
        d.setGroupeSanguin("O+");
        d.setDateNaissance(LocalDate.of(1995, 4, 17));
        d.setPoids(72.5);
        d.setLatitude(34.02);
        d.setLongitude(-6.84);
        d.setDateDernierDon(LocalDate.of(2026, 9, 1));
        d.setStatutEligibilite("ELIGIBLE");
        return donneurs.save(d);
    }

    @Test
    @DisplayName("Lue directement en base, la fiche du donneur est illisible")
    void champsSensiblesIllisiblesEnBase() {
        Donneur sauve = nouveauDonneur("youssef.illisible@bloodlink.ma");

        Map<String, Object> ligne = jdbc.queryForMap(
                "select nom, telephone, date_naissance, poids, date_dernier_don, groupe_sanguin, email "
                        + "from donneur where id = ?", sauve.getId());

        assertThat((String) ligne.get("nom")).startsWith("v1:").doesNotContain("Youssef");
        assertThat((String) ligne.get("telephone")).startsWith("v1:").doesNotContain("0612345678");
        assertThat((String) ligne.get("date_naissance")).startsWith("v1:").doesNotContain("1995");
        assertThat((String) ligne.get("poids")).startsWith("v1:").doesNotContain("72.5");
        assertThat((String) ligne.get("date_dernier_don")).startsWith("v1:").doesNotContain("2026");
        // Choix documente : restent en clair pour le matching et la verification des doublons
        assertThat(ligne)
                .containsEntry("groupe_sanguin", "O+")
                .containsEntry("email", "youssef.illisible@bloodlink.ma");
    }

    @Test
    @DisplayName("L'application relit la fiche normalement (dechiffrement transparent)")
    void lApplicationRelitEnClair() {
        Long id = nouveauDonneur("youssef.lecture@bloodlink.ma").getId();

        Donneur relu = donneurs.findById(id).orElseThrow();

        assertThat(relu.getNom()).isEqualTo("Youssef Alaoui");
        assertThat(relu.getTelephone()).isEqualTo("0612345678");
        assertThat(relu.getDateNaissance()).isEqualTo(LocalDate.of(1995, 4, 17));
        assertThat(relu.getPoids()).isEqualTo(72.5);
        assertThat(relu.getDateDernierDon()).isEqualTo(LocalDate.of(2026, 9, 1));
    }

    @Test
    @DisplayName("Les recherches du matching marchent toujours (groupe sanguin et position en clair)")
    void leMatchingNEstPasCasse() {
        Long id = nouveauDonneur("youssef.matching@bloodlink.ma").getId();

        List<Donneur> parGroupe = donneurs.findByGroupeSanguinIn(List.of("O+"));
        List<Donneur> parZone = donneurs.findByLatitudeBetweenAndLongitudeBetween(33.9, 34.1, -6.9, -6.8);

        assertThat(parGroupe).extracting(Donneur::getId).contains(id);
        assertThat(parZone).extracting(Donneur::getId).contains(id);
        assertThat(donneurs.existsByEmail("youssef.matching@bloodlink.ma")).isTrue();
    }

    @Test
    @DisplayName("Le nom d'origine d'un document est illisible en base")
    void nomDuDocumentIllisibleEnBase() {
        DocumentDonneur doc = new DocumentDonneur();
        doc.setDonneurId(1L);
        doc.setNomOriginal("analyse_sang.pdf");
        doc.setTypeMime("application/pdf");
        doc.setTaille(25L);
        doc.setNomStockage("00000000-0000-0000-0000-000000000001.pdf");
        Long id = documents.save(doc).getId();

        String enBase = jdbc.queryForObject("select nom_original from document_donneur where id = ?", String.class, id);

        assertThat(enBase).startsWith("v1:").doesNotContain("analyse");
        assertThat(documents.findById(id).orElseThrow().getNomOriginal()).isEqualTo("analyse_sang.pdf");
    }
}
