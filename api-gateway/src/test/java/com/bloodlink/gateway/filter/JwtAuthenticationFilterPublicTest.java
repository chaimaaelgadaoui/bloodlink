package com.bloodlink.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.bloodlink.gateway.FabriqueJetons;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Les reserves publiques passent sans jeton ; le reste de /api/public/** reste protege. */
class JwtAuthenticationFilterPublicTest {

    private final JwtAuthenticationFilter filtre =
            new JwtAuthenticationFilter(FabriqueJetons.clePubliqueBase64(), FabriqueJetons.EMETTEUR);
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
    void jwksPublic_passeSansJeton() {
        // [RS256] la cle publique des jetons est publiee sans connexion (comme un fournisseur OIDC)
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/auth/.well-known/jwks.json").build());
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
