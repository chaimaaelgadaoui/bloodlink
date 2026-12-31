package com.bloodlink.donor.audit;

import com.bloodlink.donor.entity.AuditAccesDonneur;
import com.bloodlink.donor.repository.AuditAccesRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Effacement des adresses IP anciennes du journal d'audit [SCRUM-109]. Base H2 en memoire, comme AuditApiIntegrationTest. */
@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false", "server.port=8082",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:donor_audit_conservation;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.listener.auto-startup=false",
        "bloodlink.documents.dossier=target/test-uploads",
        "bloodlink.audit.conservation-ip-jours=30"
})
class AuditConservationIntegrationTest {

    @DynamicPropertySource
    static void cleDeChiffrement(DynamicPropertyRegistry registre) {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        registre.add("bloodlink.chiffrement.cle", () -> Base64.getEncoder().encodeToString(cle));
    }

    @Autowired
    AuditAccesRepository repository;
    @Autowired
    AuditConservation conservation;

    private static final LocalDateTime MAINTENANT = LocalDateTime.of(2026, 12, 18, 12, 0);

    @BeforeEach
    void vider() {
        repository.deleteAll();
    }

    private AuditAccesDonneur ligne(LocalDateTime date, String ip) {
        return repository.save(new AuditAccesDonneur(5L, "CENTRE", "PROFIL_CONSULTE", "PROFIL", 17L, ip, "AUTORISE", date));
    }

    @Test
    @DisplayName("Une adresse plus ancienne que la duree est effacee, la ligne d'audit reste")
    void adresseAncienneEffacee() {
        Long id = ligne(MAINTENANT.minusDays(31), "203.0.113.10").getId();

        int effacees = conservation.anonymiserAdresses(MAINTENANT);

        assertEquals(1, effacees);
        AuditAccesDonneur apres = repository.findById(id).orElseThrow();
        assertNull(apres.getAdresseIp());
        assertEquals("PROFIL_CONSULTE", apres.getAction());
        assertEquals(5L, apres.getActeurId());
        assertEquals(17L, apres.getDonneurId());
    }

    @Test
    @DisplayName("Une adresse recente est conservee")
    void adresseRecenteConservee() {
        Long id = ligne(MAINTENANT.minusDays(29), "203.0.113.10").getId();

        assertEquals(0, conservation.anonymiserAdresses(MAINTENANT));
        assertNotNull(repository.findById(id).orElseThrow().getAdresseIp());
    }

    @Test
    @DisplayName("Une ligne sans adresse n'est pas comptee")
    void ligneSansAdresseIgnoree() {
        ligne(MAINTENANT.minusDays(400), null);

        assertEquals(0, conservation.anonymiserAdresses(MAINTENANT));
    }
}
