package com.bloodlink.gateway.ratelimit;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * [SCRUM-104] Ajoute l'en-tete Retry-After aux reponses 429 du rate limiting :
 * le nombre de secondes a attendre avant de pouvoir refaire une requete.
 *
 * Le RequestRateLimiter de Spring renvoie 429 sans Retry-After ; on le calcule
 * a partir des en-tetes X-RateLimit-* qu'il ajoute (jetons demandes / jetons par seconde).
 */
@Component
public class RetryAfterFilter implements GlobalFilter, Ordered {

    static final long DELAI_PAR_DEFAUT_SECONDES = 60;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpResponse response = exchange.getResponse();
        response.beforeCommit(() -> {
            HttpStatusCode statut = response.getStatusCode();
            HttpHeaders headers = response.getHeaders();
            if (statut != null && statut.value() == 429 && headers.getFirst(HttpHeaders.RETRY_AFTER) == null) {
                headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(secondesAvantNouvelEssai(headers)));
            }
            return Mono.empty();
        });
        return chain.filter(exchange);
    }

    /** Ex. 5 par minute : 60 jetons demandes / 5 jetons par seconde = 12 secondes. */
    static long secondesAvantNouvelEssai(HttpHeaders headers) {
        try {
            double jetonsDemandes = Double.parseDouble(headers.getFirst("X-RateLimit-Requested-Tokens"));
            double jetonsParSeconde = Double.parseDouble(headers.getFirst("X-RateLimit-Replenish-Rate"));
            if (jetonsParSeconde > 0) {
                return Math.max(1, (long) Math.ceil(jetonsDemandes / jetonsParSeconde));
            }
        } catch (RuntimeException e) {
            // En-tetes absents ou illisibles : on garde le delai par defaut
        }
        return DELAI_PAR_DEFAUT_SECONDES;
    }

    /** Avant tous les autres filtres, pour etre sur de voir passer la reponse 429. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
