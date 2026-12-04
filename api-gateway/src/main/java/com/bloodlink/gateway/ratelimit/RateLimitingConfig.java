package com.bloodlink.gateway.ratelimit;

import com.bloodlink.gateway.filter.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

/**
 * Rate limiting de la gateway [SCRUM-104].
 *
 * Deux limites, configurables par variables d'environnement (voir application.yaml) :
 * - routes sensibles (login, codes OTP / 2FA, activation, e-mails) : N essais par minute, par IP et par route ;
 * - toutes les routes : N requetes par minute par utilisateur connecte (ou par IP sans jeton).
 *
 * Les compteurs sont dans Redis. Au-dela de la limite, la gateway repond 429
 * sans appeler le service (RetryAfterFilter ajoute l'en-tete Retry-After).
 */
@Configuration
public class RateLimitingConfig {

    /** Limite stricte de la route auth-connexion (login, codes, activation, e-mails). */
    @Bean
    public RedisRateLimiter limiteurConnexion(
            @Value("${bloodlink.rate-limit.connexion-par-minute}") int parMinute) {
        return limiteParMinute(parMinute);
    }

    /** Limite generale (default-filters) : aussi le limiteur par defaut de Spring. */
    @Bean
    @Primary
    public RedisRateLimiter limiteurUtilisateur(
            @Value("${bloodlink.rate-limit.utilisateur-par-minute}") int parMinute) {
        return limiteParMinute(parMinute);
    }

    /**
     * Le RedisRateLimiter compte en jetons par seconde. Pour obtenir "N par minute" :
     * chaque requete coute 60 jetons, le seau contient 60 x N jetons (N requetes d'affilee)
     * et se remplit de N jetons par seconde (une requete de plus toutes les 60/N secondes).
     */
    static RedisRateLimiter limiteParMinute(int parMinute) {
        if (parMinute < 1) {
            throw new IllegalStateException(
                    "Rate limiting : la limite par minute doit etre au moins 1 (valeur recue : " + parMinute + ")");
        }
        return new RedisRateLimiter(parMinute, 60L * parMinute, 60);
    }

    /** Routes sensibles : un compteur par IP et par chemin (chaque route a ses propres essais). */
    @Bean
    public KeyResolver cleConnexion() {
        return exchange -> Mono.just(
                "connexion:" + exchange.getRequest().getPath().value() + ":" + adresseIp(exchange));
    }

    /**
     * Autres routes : un compteur par utilisateur connecte.
     * X-User-Id est fiable : JwtAuthenticationFilter efface celui envoye par le client
     * et ne le remet qu'apres avoir verifie le jeton. Sans jeton (routes publiques) : par IP.
     */
    @Bean
    @Primary
    public KeyResolver cleUtilisateur() {
        return exchange -> {
            String userId = exchange.getRequest().getHeaders().getFirst(JwtAuthenticationFilter.HEADER_USER_ID);
            return Mono.just(userId != null ? "utilisateur:" + userId : "ip:" + adresseIp(exchange));
        };
    }

    /**
     * Adresse IP reelle de la connexion. On n'utilise PAS X-Forwarded-For :
     * le client peut l'ecrire lui-meme et changer d'IP a chaque essai pour contourner la limite.
     */
    public static String adresseIp(ServerWebExchange exchange) {
        InetSocketAddress adresse = exchange.getRequest().getRemoteAddress();
        if (adresse == null || adresse.getAddress() == null) {
            return "inconnue";
        }
        return adresse.getAddress().getHostAddress();
    }
}
