package com.bloodlink.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * Filtre global de la gateway [SCRUM-61] :
 * - verifie le JWT de chaque requete (signature + expiration), sinon 401 ;
 * - transmet l'identite aux services via X-User-Id, X-User-Role, X-User-Email.
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLE = "X-User-Role";
    public static final String HEADER_USER_EMAIL = "X-User-Email";

    /** Routes accessibles sans token. */
    private static final List<String> ROUTES_PUBLIQUES = List.of(
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/verify-otp",
            "/api/auth/resend-otp",
            "/api/auth/verify-email",
            "/api/auth/resend-verification",
            "/api/auth/2fa/setup-connexion",
            "/api/auth/activer-compte", // [SCRUM-251] le centre choisit son mot de passe (pas encore de jeton)
            "/api/public/reserves", // reserves de sang visibles sans connexion (page d'accueil)
            "/actuator/health");

    private final SecretKey key;

    public JwtAuthenticationFilter(@Value("${jwt.secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 1. Anti-usurpation : on efface toujours les en-tetes d'identite envoyes par le client
        ServerHttpRequest requeteNettoyee = exchange.getRequest().mutate()
                .headers(h -> {
                    h.remove(HEADER_USER_ID);
                    h.remove(HEADER_USER_ROLE);
                    h.remove(HEADER_USER_EMAIL);
                })
                .build();
        ServerWebExchange echange = exchange.mutate().request(requeteNettoyee).build();

        // 2. Routes publiques et requetes CORS (OPTIONS) : pas de token demande
        String chemin = requeteNettoyee.getPath().value();
        if (HttpMethod.OPTIONS.equals(requeteNettoyee.getMethod()) || ROUTES_PUBLIQUES.contains(chemin)) {
            return chain.filter(echange);
        }

        // 3. Le token doit etre present : "Authorization: Bearer <token>"
        String authorization = requeteNettoyee.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return refuser(echange, "Token manquant");
        }
        String token = authorization.substring(7).trim();

        // 4. Verification de la signature et de l'expiration
        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return refuser(echange, "Token invalide ou expire");
        }

        String userId = claims.getSubject();
        String role = claims.get("role", String.class);
        String email = claims.get("email", String.class);
        if (userId == null || role == null) {
            return refuser(echange, "Token invalide ou expire");
        }

        // [SCRUM-251] Espace administrateur : seul le role ADMIN passe (403 sinon).
        // L'auth-service verifie aussi le role : double protection (gateway ET service).
        if (estRouteAdmin(chemin) && !"ADMIN".equals(role)) {
            return interdire(echange, "Acces reserve a l'administrateur BloodLink");
        }

        // 5. Token valide : on transmet l'identite au service
        ServerHttpRequest.Builder builder = requeteNettoyee.mutate()
                .header(HEADER_USER_ID, userId)
                .header(HEADER_USER_ROLE, role);
        if (email != null) {
            builder.header(HEADER_USER_EMAIL, email);
        }
        return chain.filter(echange.mutate().request(builder.build()).build());
    }

    /** Reponse 401 en JSON, au meme format que les erreurs d'auth-service. */
    private Mono<Void> refuser(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set("X-Content-Type-Options", "nosniff");
        String corps = "{\"timestamp\":\"" + Instant.now()
                + "\",\"status\":401,\"erreur\":\"Unauthorized\",\"message\":\"" + message
                + "\",\"chemin\":\"" + exchange.getRequest().getPath().value() + "\"}";
        DataBuffer buffer = response.bufferFactory().wrap(corps.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    /** /api/admin et /api/admin/... : espace de l'administrateur [SCRUM-251]. */
    static boolean estRouteAdmin(String chemin) {
        return "/api/admin".equals(chemin) || chemin.startsWith("/api/admin/");
    }

    /** Reponse 403 en JSON : connecte, mais sans le bon role [SCRUM-251]. Meme format que la 401. */
    private Mono<Void> interdire(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.FORBIDDEN);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set("X-Content-Type-Options", "nosniff");
        String corps = "{\"timestamp\":\"" + Instant.now()
                + "\",\"status\":403,\"erreur\":\"Forbidden\",\"message\":\"" + message
                + "\",\"chemin\":\"" + exchange.getRequest().getPath().value() + "\"}";
        DataBuffer buffer = response.bufferFactory().wrap(corps.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    /** S'execute avant le routage vers les services. */
    @Override
    public int getOrder() {
        return -100;
    }
}