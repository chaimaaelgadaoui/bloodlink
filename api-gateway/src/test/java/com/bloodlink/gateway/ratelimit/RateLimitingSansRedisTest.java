package com.bloodlink.gateway.ratelimit;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * [SCRUM-104] Comportement documente quand Redis est indisponible : la gateway reste disponible
 * et laisse passer les requetes (pas de limitation pendant la panne), sans erreur 500 ni attente longue.
 * Choix : la disponibilite de BloodLink passe avant la limitation ; la double authentification
 * protege toujours la connexion pendant la panne. Voir le README (section rate limiting).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "bloodlink.rate-limit.connexion-par-minute=5",
        "spring.data.redis.host=localhost",
        "spring.data.redis.timeout=500ms",
        "spring.data.redis.connect-timeout=500ms"
})
class RateLimitingSansRedisTest {

    static final SecretKey CLE = Jwts.SIG.HS512.key().build();

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registry) throws IOException {
        // Un port libre ou personne n'ecoute : Redis est "en panne"
        int portSansRedis;
        try (ServerSocket socket = new ServerSocket(0)) {
            portSansRedis = socket.getLocalPort();
        }
        int port = portSansRedis;
        registry.add("spring.data.redis.port", () -> port);
        registry.add("jwt.secret", () -> Encoders.BASE64.encode(CLE.getEncoded()));
    }

    @Value("${local.server.port}")
    int port;

    @Test
    void redisIndisponibleLaGatewayLaissePasserSansErreur() {
        WebTestClient client = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();

        // 8 connexions rapides : avec Redis, la 6e serait bloquee (429)
        for (int i = 1; i <= 8; i++) {
            int statut = client.post().uri("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue("{}")
                    .exchange()
                    .returnResult(Void.class)
                    .getStatus().value();
            assertThat(statut)
                    .as("tentative %d : la gateway laisse passer (pas de 429) et ne plante pas (pas de 500)", i)
                    .isNotIn(429, 500);
        }
    }
}
