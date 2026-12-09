package com.bloodlink.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Les reserves publiques passent sans jeton ; le reste de /api/public/** reste protege. */
class JwtAuthenticationFilterPublicTest {

    private static final SecretKey CLE = Jwts.SIG.HS256.key().build();
    private final JwtAuthenticationFilter filtre = new JwtAuthenticationFilter(Encoders.BASE64.encode(CLE.getEncoded()));
    private final AtomicReference<ServerWebExchange> transmis = new AtomicReference<>();
    private final GatewayFilterChain chaine = exchange -> {
        transmis.set(exchange);
        return Mono.empty();
    };

    @Test
    void reservesPubliques_passentSansJeton() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/public/reserves").build());
        filtre.filter(exchange, chaine).block();

        assertThat(transmis.get()).isNotNull();
    }

    @Test
    void autreCheminPublic_exigeUnJeton() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/public/autre").build());
        filtre.filter(exchange, chaine).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(transmis.get()).isNull();
    }
}
