package com.bloodlink.auth;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Verifie que l'auth-service demarre [SCRUM-88].
 * Test autonome : il ne depend ni du config-server ni d'Eureka (absents dans la CI).
 * Il a seulement besoin du PostgreSQL local (docker compose en dev, conteneur de service dans la CI).
 */
@SpringBootTest(properties = {
        // Pas d'enregistrement dans Eureka pendant le test
        "eureka.client.enabled=false",
        // Base auth_db (memes valeurs de dev que infra/docker-compose.yml et la CI)
        "spring.datasource.url=jdbc:postgresql://localhost:5432/auth_db",
        "spring.datasource.username=bloodlink",
        "spring.datasource.password=bloodlink",
        "spring.jpa.hibernate.ddl-auto=update",
        // Envoi d'e-mails : un serveur est declare pour creer le bean, mais aucun mail n'est envoye au demarrage
        "spring.mail.host=localhost",
        "jwt.expiration-ms=3600000"
})
class AuthServiceApplicationTests {

    // Cle JWT de test, generee ici : ce n'est la cle d'aucun environnement reel
    // (et aucune valeur secrete n'est ecrite en dur dans le code).
    @DynamicPropertySource
    static void cleJwtDeTest(DynamicPropertyRegistry registry) {
        String cle = Base64.getEncoder().encodeToString(
                "bloodlink-cle-de-test-uniquement-pour-la-ci-123!".getBytes(StandardCharsets.UTF_8));
        registry.add("jwt.secret", () -> cle);
    }

    @Test
    void contextLoads() {
    }

}
