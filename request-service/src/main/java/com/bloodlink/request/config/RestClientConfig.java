package com.bloodlink.request.config;

import java.time.Duration;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Clients HTTP du request-service [SCRUM-245]. */
@Configuration
public class RestClientConfig {

    /**
     * Builder par defaut (@Primary) : utilise par Spring Cloud lui-meme, notamment
     * le client Eureka pour s'inscrire. Il ne doit PAS etre @LoadBalanced, sinon
     * l'adresse d'Eureka (localhost:8761) serait prise pour un nom de service.
     */
    @Bean
    @Primary
    RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    /**
     * Builder @LoadBalanced : "http://center-service" est resolu par Eureka.
     * Delais courts : la creation d'une demande ne reste jamais bloquee sur un autre service.
     */
    @Bean
    @LoadBalanced
    RestClient.Builder restClientLoadBalance() {
        SimpleClientHttpRequestFactory delais = new SimpleClientHttpRequestFactory();
        delais.setConnectTimeout(Duration.ofSeconds(2));
        delais.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder().requestFactory(delais);
    }
}