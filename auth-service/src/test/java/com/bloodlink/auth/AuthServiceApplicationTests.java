package com.bloodlink.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Verifie que l'auth-service demarre [SCRUM-88].
 * Test autonome : il ne depend ni du config-server ni d'Eureka (absents dans la CI).
 * Il a seulement besoin du PostgreSQL local (docker compose en dev, conteneur de service dans la CI).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // Pas d'enregistrement dans Eureka pendant le test
        "eureka.client.enabled=false",
        // Base auth_db (memes valeurs de dev que infra/docker-compose.yml et la CI)
        "spring.datasource.url=jdbc:postgresql://localhost:5432/auth_db",
        "spring.datasource.username=bloodlink",
        "spring.datasource.password=${DB_PASSWORD:bloodlink}",
        "spring.jpa.hibernate.ddl-auto=update",
        // Envoi d'e-mails : un serveur est declare pour creer le bean, mais aucun mail n'est envoye au demarrage
        "spring.mail.host=localhost",
        "jwt.expiration-ms=3600000"
})
class AuthServiceApplicationTests {

    // Cles de test, generees ici : ce ne sont les cles d'aucun environnement reel
    // (et aucune valeur secrete n'est ecrite en dur dans le code).
    // [RS256] cle privee RSA des jetons + cle AES des secrets 2FA (desormais obligatoire).
    @DynamicPropertySource
    static void clesDeTest(DynamicPropertyRegistry registry) throws NoSuchAlgorithmException {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
        generateur.initialize(2048);
        String clePrivee = Base64.getEncoder().encodeToString(generateur.generateKeyPair().getPrivate().getEncoded());
        byte[] cleTotp = new byte[32];
        new SecureRandom().nextBytes(cleTotp);
        registry.add("jwt.cle-privee", () -> clePrivee);
        registry.add("totp.cle-chiffrement", () -> Base64.getEncoder().encodeToString(cleTotp));
    }

    @Value("${local.server.port}")
    int port;

    @Test
    void contextLoads() {
    }

    @Test
    void jwksAccessibleSansConnexionEtSansCleprivee() throws Exception {
        // [RS256] Vraie securite Spring (SecurityConfig) : l'endpoint est public et ne montre que la cle publique
        HttpResponse<String> reponse = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/.well-known/jwks.json")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(reponse.statusCode()).isEqualTo(200);
        assertThat(reponse.body()).contains("\"kty\":\"RSA\"", "\"alg\":\"RS256\"", "\"kid\"")
                .doesNotContain("\"d\"", "\"p\"", "\"q\"");
    }

}
