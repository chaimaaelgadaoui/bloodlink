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

/** La gateway reserve /api/admin/** au role ADMIN (403 sinon) et laisse l'activation publique [SCRUM-251]. */
class JwtAuthenticationFilterAdminTest {

    /** Cle generee pour le test : aucun secret ecrit dans le code. */
    private static final SecretKey CLE = Jwts.SIG.HS256.key().build();
    private final JwtAuthenticationFilter filtre = new JwtAuthenticationFilter(Encoders.BASE64.encode(CLE.getEncoded()));

    /** Chaine factice : retient la requete transmise au service (null = bloquee par la gateway). */
    private final AtomicReference<ServerWebExchange> transmis = new AtomicReference<>();
    private final GatewayFilterChain chaine = exchange -> {
        transmis.set(exchange);
        return Mono.empty();
    };

    private static String jeton(String role) {
        return "Bearer " + Jwts.builder().subject("17").claim("role", role).claim("email", "test@bloodlink.ma")
                .signWith(CLE).compact();
    }

    private MockServerWebExchange appeler(MockServerHttpRequest requete) {
        MockServerWebExchange exchange = MockServerWebExchange.from(requete);
        filtre.filter(exchange, chaine).block();
        return exchange;
    }

    @Test
    void unCentreConnecteRecoit403SurLEspaceAdmin() {
        MockServerWebExchange exchange = appeler(MockServerHttpRequest.get("/api/admin/centres")
                .header("Authorization", jeton("CENTRE")).build());

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(transmis.get()).isNull(); // le service ne recoit meme pas la requete
    }

    @Test
    void unDonneurConnecteRecoit403SurLEspaceAdmin() {
        MockServerWebExchange exchange = appeler(MockServerHttpRequest.patch("/api/admin/centres/5/desactiver")
                .header("Authorization", jeton("DONNEUR")).build());

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(transmis.get()).isNull();
    }

    @Test
    void lAdminPasseAvecSonRole() {
        appeler(MockServerHttpRequest.get("/api/admin/centres").header("Authorization", jeton("ADMIN")).build());

        assertThat(transmis.get()).isNotNull();
        assertThat(transmis.get().getRequest().getHeaders().getFirst(JwtAuthenticationFilter.HEADER_USER_ROLE))
                .isEqualTo("ADMIN");
    }

    @Test
    void sansJetonOnRecoit401() {
        MockServerWebExchange exchange = appeler(MockServerHttpRequest.get("/api/admin/centres").build());

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(transmis.get()).isNull();
    }

    @Test
    void unFauxEnTeteXUserRoleNeSertARien() {
        // Un donneur ajoute lui-meme "X-User-Role: ADMIN" : la gateway l'efface et lit le vrai role du jeton
        MockServerWebExchange exchange = appeler(MockServerHttpRequest.get("/api/admin/centres")
                .header("Authorization", jeton("DONNEUR")).header("X-User-Role", "ADMIN").build());

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(transmis.get()).isNull();
    }

    @Test
    void lActivationDuCompteEstPubliqueSansJeton() {
        appeler(MockServerHttpRequest.post("/api/auth/activer-compte").build());

        assertThat(transmis.get()).isNotNull();
    }

    @Test
    void seulesLesRoutesAdminSontConcernees() {
        assertThat(JwtAuthenticationFilter.estRouteAdmin("/api/admin/centres")).isTrue();
        assertThat(JwtAuthenticationFilter.estRouteAdmin("/api/admin")).isTrue();
        assertThat(JwtAuthenticationFilter.estRouteAdmin("/api/administration")).isFalse();
        assertThat(JwtAuthenticationFilter.estRouteAdmin("/api/centers/me")).isFalse();
    }
}
