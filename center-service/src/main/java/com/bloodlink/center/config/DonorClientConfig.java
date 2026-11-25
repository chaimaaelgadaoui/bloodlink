package com.bloodlink.center.config;

import com.bloodlink.center.client.DonneursProchesClient;
import com.bloodlink.center.client.RestDonneursProchesClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Client HTTP vers le donor-service [SCRUM-248]. */
@Configuration
public class DonorClientConfig {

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
    DonneursProchesClient donneursProchesClient(@LoadBalanced RestClient.Builder donorRestClientBuilder,
                                                @Value("${center.donor-service.url:http://donor-service}") String url) {
        return new RestDonneursProchesClient(donorRestClientBuilder, url);
    }
}
