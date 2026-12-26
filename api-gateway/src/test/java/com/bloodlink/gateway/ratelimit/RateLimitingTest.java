package com.bloodlink.gateway.ratelimit;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * [SCRUM-104] Rate limiting de bout en bout : vraie gateway + vrai Redis (conteneur Docker temporaire).
 * Le Redis du test a EXACTEMENT les memes regles que celui du Compose : utilisateur "default" desactive,
 * utilisateur ACL "gateway" limite aux commandes du rate limiting, sans persistance.
 * Si une commande manquait dans l'ACL, la limitation ne marcherait pas et ces tests echoueraient.
 * Les services ne sont pas lances : une requete qui passe recoit 503, une requete bloquee recoit 429.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "bloodlink.rate-limit.connexion-par-minute=5",
        "bloodlink.rate-limit.utilisateur-par-minute=10"
})
class RateLimitingTest {

    /** Mot de passe aleatoire, propre au test (aucun secret dans le code). */
    static final String MOT_DE_PASSE_REDIS = UUID.randomUUID().toString();

    /** Memes regles que infra/docker-compose.full.yml (service redis). */
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine")
            .withExposedPorts(6379)
            .withCommand("redis-server", "--save", "", "--appendonly", "no",
                    "--user", "default", "off",
                    "--user", "gateway", "on", ">" + MOT_DE_PASSE_REDIS, "~request_rate_limiter.*", "resetchannels",
                    "-@all", "+@connection", "+eval", "+evalsha", "+get", "+setex", "+time");

    /** Cle JWT aleatoire, propre au test (aucun secret dans le code). */
    static final SecretKey CLE = Jwts.SIG.HS512.key().build();

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.username", () -> "gateway");
        registry.add("spring.data.redis.password", () -> MOT_DE_PASSE_REDIS);
        registry.add("jwt.secret", () -> Encoders.BASE64.encode(CLE.getEncoded()));
    }

    @Value("${local.server.port}")
    int port;

    private WebTestClient client() {
        return WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
    }

    private int statutConnexion(WebTestClient client) {
        return client.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .returnResult(Void.class)
                .getStatus().value();
    }

    private int statutAvecJeton(WebTestClient client, String jeton) {
        return client.get().uri("/api/donors/moi")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
                .exchange()
                .returnResult(Void.class)
                .getStatus().value();
    }

    private static String jeton(String userId) {
        return Jwts.builder()
                .subject(userId)
                .claim("role", "DONNEUR")
                .claim("email", "donneur" + userId + "@test.local")
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(CLE)
                .compact();
    }

    @Test
    void sixiemeConnexionRapideDepuisLaMemeIpRecoit429AvecRetryAfter() {
        WebTestClient client = client();
        for (int i = 1; i <= 5; i++) {
            assertNotEquals(429, statutConnexion(client), "la tentative " + i + " ne doit pas etre bloquee");
        }

        client.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
                // 5 par minute : un nouvel essai toutes les 60 / 5 = 12 secondes
                .expectHeader().valueEquals(HttpHeaders.RETRY_AFTER, "12");
    }

    @Test
    void utilisateurConnecteBloqueAuDelaDeSaLimiteSansBloquerLesAutres() {
        WebTestClient client = client();
        // Echauffement (premier appel plus lent) avec un autre utilisateur
        statutAvecJeton(client, jeton("99"));

        String jetonUtilisateur = jeton("42");
        for (int i = 1; i <= 10; i++) {
            assertNotEquals(429, statutAvecJeton(client, jetonUtilisateur), "la requete " + i + " ne doit pas etre bloquee");
        }

        client.get().uri("/api/donors/moi")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonUtilisateur)
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
                // 10 par minute : un nouvel essai toutes les 60 / 10 = 6 secondes
                .expectHeader().valueEquals(HttpHeaders.RETRY_AFTER, "6")
                // [SCRUM-263] l'en-tete nosniff est aussi present sur une reponse 429
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff");

        // Un autre utilisateur n'est pas penalise
        assertNotEquals(429, statutAvecJeton(client, jeton("43")), "un autre utilisateur ne doit pas etre bloque");
    }
}
