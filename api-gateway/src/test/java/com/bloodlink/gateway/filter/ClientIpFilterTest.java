package com.bloodlink.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** [SCRUM-104] La gateway transmet l'IP reelle du client dans X-Client-Ip, sans faux en-tete possible. */
class ClientIpFilterTest {

    private final ClientIpFilter filtre = new ClientIpFilter();

    /** Chaine factice : retient la requete transmise au service. */
    private final AtomicReference<ServerWebExchange> transmis = new AtomicReference<>();
    private final GatewayFilterChain chaine = exchange -> {
        transmis.set(exchange);
        return Mono.empty();
    };

    private String ipTransmise(MockServerHttpRequest.BaseBuilder<?> requete) {
        filtre.filter(MockServerWebExchange.from(requete), chaine).block();
        return transmis.get().getRequest().getHeaders().getFirst(ClientIpFilter.HEADER_CLIENT_IP);
    }

    @Test
    void lIpReelleDuClientEstTransmise() {
        assertThat(ipTransmise(MockServerHttpRequest.get("/api/donors/moi")
                .remoteAddress(new InetSocketAddress("10.1.2.3", 50000)))).isEqualTo("10.1.2.3");
    }

    @Test
    void unFauxXClientIpEnvoyeParLeClientEstRemplace() {
        assertThat(ipTransmise(MockServerHttpRequest.get("/api/admin/audit")
                .remoteAddress(new InetSocketAddress("10.1.2.3", 50000))
                .header(ClientIpFilter.HEADER_CLIENT_IP, "6.6.6.6")
                .header("X-Forwarded-For", "7.7.7.7"))).isEqualTo("10.1.2.3");
        assertThat(transmis.get().getRequest().getHeaders().get(ClientIpFilter.HEADER_CLIENT_IP)).hasSize(1);
    }

    @Test
    void sansAdresseDistanteLIpVautInconnue() {
        assertThat(ipTransmise(MockServerHttpRequest.get("/api/donors/moi"))).isEqualTo("inconnue");
    }

    @Test
    void leFiltrePasseAvantLeFiltreJwt() {
        assertThat(filtre.getOrder()).isLessThan(-100);
    }
}
