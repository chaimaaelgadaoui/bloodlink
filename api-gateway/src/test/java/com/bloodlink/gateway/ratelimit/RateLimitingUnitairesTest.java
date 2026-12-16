package com.bloodlink.gateway.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * [SCRUM-104] Tests unitaires (sans Redis ni Spring) des petites regles du rate limiting :
 * validation de la limite, calcul de Retry-After, adresse IP utilisee comme cle.
 */
class RateLimitingUnitairesTest {

    @Test
    void uneLimiteInferieureAUnEstRefusee() {
        assertThatThrownBy(() -> RateLimitingConfig.limiteParMinute(0))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("au moins 1");
    }

    @Test
    void retryAfterEstCalculeAPartirDesEnTetesDuRateLimiter() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-RateLimit-Requested-Tokens", "60");
        headers.set("X-RateLimit-Replenish-Rate", "5");
        // 5 par minute : un nouvel essai toutes les 60 / 5 = 12 secondes
        assertThat(RetryAfterFilter.secondesAvantNouvelEssai(headers)).isEqualTo(12);
    }

    @Test
    void retryAfterVautAuMoinsUneSeconde() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-RateLimit-Requested-Tokens", "60");
        headers.set("X-RateLimit-Replenish-Rate", "100");
        assertThat(RetryAfterFilter.secondesAvantNouvelEssai(headers)).isEqualTo(1);
    }

    @Test
    void sansEnTetesRetryAfterUtiliseLeDelaiParDefaut() {
        assertThat(RetryAfterFilter.secondesAvantNouvelEssai(new HttpHeaders()))
                .isEqualTo(RetryAfterFilter.DELAI_PAR_DEFAUT_SECONDES);
    }

    @Test
    void laCleUtiliseLIpDeLaConnexionEtIgnoreXForwardedFor() {
        MockServerWebExchange echange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .remoteAddress(new InetSocketAddress("10.1.2.3", 50000))
                        .header("X-Forwarded-For", "6.6.6.6"));
        assertThat(RateLimitingConfig.adresseIp(echange)).isEqualTo("10.1.2.3");
    }

    @Test
    void sansAdresseDistanteLaCleVautInconnue() {
        MockServerWebExchange echange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/donors/moi"));
        assertThat(RateLimitingConfig.adresseIp(echange)).isEqualTo("inconnue");
    }
}
