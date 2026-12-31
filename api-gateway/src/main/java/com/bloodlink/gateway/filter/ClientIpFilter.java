package com.bloodlink.gateway.filter;

import com.bloodlink.gateway.ratelimit.RateLimitingConfig;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Transmet aux services l'adresse IP reelle du client dans l'en-tete X-Client-Ip
 * (journal d'audit, par exemple) [SCRUM-104].
 *
 * L'en-tete est fiable : la valeur envoyee par le client est toujours remplacee par l'IP
 * de la connexion. On n'utilise pas X-Forwarded-For, que le client peut ecrire lui-meme.
 * Meme IP que celle du rate limiting (RateLimitingConfig.adresseIp), "inconnue" si absente.
 */
@Component
public class ClientIpFilter implements GlobalFilter, Ordered {

    public static final String HEADER_CLIENT_IP = "X-Client-Ip";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String ip = RateLimitingConfig.adresseIp(exchange);
        // set() remplace toutes les valeurs : un faux X-Client-Ip du client disparait
        ServerHttpRequest requete = exchange.getRequest().mutate()
                .headers(h -> h.set(HEADER_CLIENT_IP, ip))
                .build();
        return chain.filter(exchange.mutate().request(requete).build());
    }

    /** Avant JwtAuthenticationFilter (-100) : l'en-tete est pose sur toutes les requetes transmises. */
    @Override
    public int getOrder() {
        return -200;
    }
}
