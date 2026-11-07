package com.bloodlink.notification.config;

import com.bloodlink.notification.client.DonneurContactClient;
import com.bloodlink.notification.client.RestDonneurContactClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class DonorClientConfig {

    /**
     * Builder "normal", marque @Primary : c'est celui que recoit tout code qui demande un RestClient.Builder
     * sans qualificatif, en particulier le client Eureka lui-meme. Sans lui, Eureka utiliserait le builder
     * charge-equilibre ci-dessous et chercherait "host.docker.internal" comme un nom de service.
     */
    @Bean
    @Primary
    RestClient.Builder plainRestClientBuilder() {
        return RestClient.builder();
    }

    /** Builder charge-equilibre reserve au donor-service : "http://donor-service" est resolu via Eureka. */
    @Bean
    @LoadBalanced
    RestClient.Builder donorRestClientBuilder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    DonneurContactClient donneurContactClient(@LoadBalanced RestClient.Builder donorRestClientBuilder,
                                              @Value("${notification.donor-service.url:http://donor-service}") String url) {
        return new RestDonneurContactClient(donorRestClientBuilder, url);
    }
}
