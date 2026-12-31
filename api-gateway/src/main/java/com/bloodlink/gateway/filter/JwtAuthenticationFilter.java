package com.bloodlink.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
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

import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;

/**
 * Filtre global de la gateway [SCRUM-61] :
 * - verifie le JWT de chaque requete, sinon 401 : signature RS256 avec la cle PUBLIQUE (JWT_CLE_PUBLIQUE),
 *   kid de cette cle, emetteur (iss) et expiration. Tout autre algorithme (HS256, none, RS512...) est refuse ;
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
            "/api/auth/.well-known/jwks.json", // [RS256] cle publique des jetons (aucun secret)
            "/api/public/reserves", // reserves de sang visibles sans connexion (page d'accueil)
            "/actuator/health");

    private static final String TOKEN_INVALIDE = "Token invalide ou expire";

    /** Seul algorithme accepte : celui de l'auth-service. */
    static final String ALGORITHME = "RS256";

    private final JwtParser parser;
    private final String kidAttendu;

    public JwtAuthenticationFilter(@Value("${jwt.cle-publique:}") String clePubliqueBase64,
                                   @Value("${jwt.emetteur:bloodlink-auth}") String emetteur) {
        RSAPublicKey clePublique = ClesRsa.lirePublique(clePubliqueBase64, "JWT_CLE_PUBLIQUE");
        this.kidAttendu = ClesRsa.kid(clePublique);
        this.parser = Jwts.parser().verifyWith(clePublique).requireIssuer(emetteur).build();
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

        // 4. Verification : signature (cle publique), algorithme RS256, kid, emetteur et expiration
        Claims claims;
        try {
            Jws<Claims> jws = parser.parseSignedClaims(token);
            if (!ALGORITHME.equals(jws.getHeader().getAlgorithm()) || !kidAttendu.equals(jws.getHeader().getKeyId())) {
                return refuser(echange, TOKEN_INVALIDE);
            }
            claims = jws.getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return refuser(echange, TOKEN_INVALIDE);
        }

        String userId = claims.getSubject();
        String role = claims.get("role", String.class);
        String email = claims.get("email", String.class);
        if (userId == null || role == null || claims.getExpiration() == null) {
            return refuser(echange, TOKEN_INVALIDE);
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
