package com.bloodlink.donor.audit;

import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.AuditAccesRepository;
import com.bloodlink.donor.repository.DonneurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Journal d'audit de bout en bout [SCRUM-109] : de la vraie requete HTTP jusqu'a la base H2 en memoire.
 * Autonome comme DonorServiceApplicationTests : ni config-server, ni Eureka, ni Kafka.
 */
@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false", "server.port=8082",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:donor_audit_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.listener.auto-startup=false",
        "bloodlink.documents.dossier=target/test-uploads"
})
@AutoConfigureMockMvc
class AuditApiIntegrationTest {

    /** [SCRUM-102] Cle de chiffrement aleatoire : sans elle, le donor-service refuse de demarrer. */
    @DynamicPropertySource
    static void cleDeChiffrement(DynamicPropertyRegistry registre) {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        registre.add("bloodlink.chiffrement.cle", () -> Base64.getEncoder().encodeToString(cle));
    }

    @Autowired
    MockMvc mockMvc;
    @Autowired
    DonneurRepository donneurRepository;
    @Autowired
    AuditAccesRepository auditRepository;

    private Long donneurId;

    @BeforeEach
    void preparer() {
        auditRepository.deleteAll();
        donneurRepository.deleteAll();
        Donneur donneur = new Donneur();
        donneur.setUtilisateurId(5L);
        donneur.setNom("Test Donneur");
        donneur.setEmail("audit@test.ma");
        donneur.setTelephone("0600000000");
        donneur.setGroupeSanguin("O+");
        donneur.setDateNaissance(LocalDate.of(1995, 1, 1));
        donneur.setPoids(70);
        donneur.setLatitude(33.57);
        donneur.setLongitude(-7.59);
        donneur.setStatutEligibilite("ELIGIBLE");
        donneurId = donneurRepository.save(donneur).getId();
    }

    @Test
    @DisplayName("Le donneur consulte son profil : la ligne d'audit apparait pour l'admin, sans donnee du donneur")
    void profilConsulteEstTrace() throws Exception {
        mockMvc.perform(get("/api/donors/me")
                        .header("X-User-Id", "5").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/audit/donneurs")
                        .header("X-User-Id", "1").header("X-User-Role", "ADMIN")
                        .param("donneurId", String.valueOf(donneurId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.contenu[0].action").value("PROFIL_CONSULTE"))
                .andExpect(jsonPath("$.contenu[0].acteurId").value(5))
                .andExpect(jsonPath("$.contenu[0].acteurRole").value("DONNEUR"))
                .andExpect(jsonPath("$.contenu[0].donneurId").value(donneurId))
                .andExpect(jsonPath("$.contenu[0].dateAcces").exists())
                // jamais de donnee du donneur dans l'audit
                .andExpect(jsonPath("$.contenu[0].nom").doesNotExist())
                .andExpect(jsonPath("$.contenu[0].email").doesNotExist())
                .andExpect(jsonPath("$.contenu[0].telephone").doesNotExist());
    }

    @Test
    @DisplayName("Le centre (via center-service, sans en-tetes) liste les donneurs proches : acteur SERVICE")
    void donneursProchesTraces() throws Exception {
        mockMvc.perform(get("/internal/donors/nearby")
                        .param("latitude", "33.57").param("longitude", "-7.59").param("rayonKm", "10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/audit/donneurs")
                        .header("X-User-Id", "1").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenu[0].action").value("DONNEURS_PROCHES_CONSULTES"))
                .andExpect(jsonPath("$.contenu[0].acteurRole").value("SERVICE"))
                .andExpect(jsonPath("$.contenu[0].acteurId").doesNotExist())
                .andExpect(jsonPath("$.contenu[0].donneurId").value(donneurId));
    }

    @Test
    @DisplayName("Un compte sans profil : 404 et aucune ligne d'audit (rien n'a ete lu)")
    void profilAbsentNonTrace() throws Exception {
        mockMvc.perform(get("/api/donors/me")
                        .header("X-User-Id", "999").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/admin/audit/donneurs")
                        .header("X-User-Id", "1").header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    @DisplayName("Une modification du profil est tracee, avec le type et le resultat")
    void modificationTracee() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/donors/me")
                        .header("X-User-Id", "5").header("X-User-Role", "DONNEUR")
                        .contentType("application/json")
                        .content("""
                                {"nom":"Test Donneur","email":"audit@test.ma","telephone":"0600000000",
                                 "groupeSanguin":"O+","dateNaissance":"1995-01-01","poids":70,
                                 "latitude":33.57,"longitude":-7.59}"""))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/audit/donneurs")
                        .header("X-User-Id", "1").header("X-User-Role", "ADMIN"))
                .andExpect(jsonPath("$.contenu[0].action").value("PROFIL_MODIFIE"))
                .andExpect(jsonPath("$.contenu[0].typeDonnee").value("PROFIL"))
                .andExpect(jsonPath("$.contenu[0].resultat").value("AUTORISE"));
    }

    @Test
    @DisplayName("Un acces refuse (403) est trace avec le resultat REFUSE")
    void refusTrace() throws Exception {
        mockMvc.perform(get("/api/donors/me").header("X-User-Id", "7").header("X-User-Role", "CENTRE"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/audit/donneurs")
                        .header("X-User-Id", "1").header("X-User-Role", "ADMIN"))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.contenu[0].action").value("ACCES_REFUSE"))
                .andExpect(jsonPath("$.contenu[0].resultat").value("REFUSE"))
                .andExpect(jsonPath("$.contenu[0].acteurRole").value("CENTRE"))
                .andExpect(jsonPath("$.contenu[0].acteurId").value(7));
    }

    @Test
    @DisplayName("Le donneur voit les acces a SES donnees ; un autre role est refuse")
    void donneurVoitSesAcces() throws Exception {
        mockMvc.perform(get("/internal/donors/nearby")
                        .param("latitude", "33.57").param("longitude", "-7.59").param("rayonKm", "10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/donors/me/audit").header("X-User-Id", "5").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.contenu[0].acteurRole").value("SERVICE"))
                .andExpect(jsonPath("$.contenu[0].adresseIp").doesNotExist());
        mockMvc.perform(get("/api/donors/me/audit").header("X-User-Id", "7").header("X-User-Role", "CENTRE"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Consulter l'audit : refuse (403) aux non-admin, 401 sans identite")
    void consultationReserveeAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/audit/donneurs")
                        .header("X-User-Id", "5").header("X-User-Role", "DONNEUR"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit/donneurs")
                        .header("X-User-Id", "7").header("X-User-Role", "CENTRE"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit/donneurs"))
                .andExpect(status().isUnauthorized());
    }
}
