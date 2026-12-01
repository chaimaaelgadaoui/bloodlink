package com.bloodlink.auth.config;

import com.bloodlink.auth.client.CentreClient;
import com.bloodlink.auth.client.RestCentreClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Scope;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Client vers le center-service (meme modele que center -> donor, SCRUM-248) [SCRUM-251]. */
@Configuration
public class CentreClientConfig {

    /** Builder ordinaire marque @Primary : utilise par le client Eureka pour inscrire auth-service.
        Sans lui, Eureka prendrait le builder charge-equilibre et chercherait un service nomme localhost. */
    @Bean
    @Primary
    @Scope("prototype")
    RestClient.Builder restClientBuilderParDefaut() {
        return RestClient.builder();
    }

    /** Builder charge-equilibre reserve au center-service : "http://center-service" est resolu via Eureka. */
    @Bean
    @LoadBalanced
    RestClient.Builder centreRestClientBuilder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    CentreClient centreClient(@LoadBalanced RestClient.Builder centreRestClientBuilder,
                              @Value("${bloodlink.center-service.url:http://center-service}") String url) {
        return new RestCentreClient(centreRestClientBuilder, url);
    }
}
