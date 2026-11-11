package com.bloodlink.notification.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Garde-fou : le client Eureka (et tout code qui demande un RestClient.Builder sans qualificatif) ne doit
 * JAMAIS recevoir le builder charge-equilibre, sinon il resout son propre serveur Eureka comme un service.
 * (Eureka est desactive en test : ce defaut n'est visible qu'au demarrage reel.)
 */
@SpringBootTest
class DonorClientConfigTest {

    @Autowired
    private RestClient.Builder builderParDefaut;

    @Autowired
    @LoadBalanced
    private RestClient.Builder builderChargeEquilibre;

    @Test
    void lebuilderParDefautN_estPasCelUiDuDonorService() {
        assertThat(builderParDefaut).isNotSameAs(builderChargeEquilibre);
    }
}
