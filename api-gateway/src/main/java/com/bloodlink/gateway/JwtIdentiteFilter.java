package com.bloodlink.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;

/**
 * Point d'authentification unique : la gateway verifie le JWT et transmet l'identite aux services
 * dans les en-tetes X-User-Id, X-User-Role et X-User-Email (utilises par le center-service).
 * Les en-tetes X-User-* envoyes par le client sont toujours supprimes : impossible de se faire passer pour un autre.
 */
@Component
public class JwtIdentiteFilter implements GlobalFilter, Ordered {

    private final SecretKey key;

    public JwtIdentiteFilter(@Value("${jwt.secret:Ymxvb2RsaW5rLWRldi1zZWNyZXQta2V5LWNoYW5nZS1tZS1pbi1wcm9kdWN0aW9uIQ==}") String secret) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String auth = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        ServerHttpRequest.Builder requete = exchange.getRequest().mutate().headers(h -> {
            h.remove("X-User-Id");
            h.remove("X-User-Role");
            h.remove("X-User-Email");
        });
        if (auth != null && auth.startsWith("Bearer ")) {
            try {
                Claims claims = Jwts.parser().verifyWith(key).build()
                        .parseSignedClaims(auth.substring(7)).getPayload();
                requete.header("X-User-Id", claims.getSubject());
                String role = claims.get("role", String.class);
                if (role != null) requete.header("X-User-Role", role);
                String email = claims.get("email", String.class);
                if (email != null) requete.header("X-User-Email", email);
            } catch (JwtException | IllegalArgumentException e) {
                // jeton invalide ou expire : aucune identite transmise, le service repondra 401
            }
        }
        return chain.filter(exchange.mutate().request(requete.build()).build());
    }

    @Override
    public int getOrder() {
        return -1;
    }
}