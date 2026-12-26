package com.bloodlink.gateway.filter;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * [SCRUM-263] X-Content-Type-Options: nosniff sur TOUTES les reponses de la gateway (alerte 10021 du scan DAST ZAP),
 * y compris celles qu'elle produit elle-meme : 401/403 du filtre JWT, 404 sans route, 429 du rate limiting.
 * Pose juste avant l'envoi (beforeCommit) : un filtre de route "apres la chaine" echouerait sur une reponse
 * 429 deja envoyee. Si un service a deja mis l'en-tete, il n'est pas double.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class NoSniffFilter implements WebFilter {

    static final String EN_TETE = "X-Content-Type-Options";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpResponse response = exchange.getResponse();
        response.beforeCommit(() -> {
            HttpHeaders headers = response.getHeaders();
            headers.set(EN_TETE, "nosniff");
            return Mono.empty();
        });
        return chain.filter(exchange);
    }
}
