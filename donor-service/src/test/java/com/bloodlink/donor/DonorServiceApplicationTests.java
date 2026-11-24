package com.bloodlink.donor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Verifie que l'application demarre [SCRUM-89].
 * Autonome : base H2 en memoire, sans config-server, Eureka ni Kafka.
 * Il fonctionne donc dans le pipeline CI et ne touche jamais les vraies donnees.
 */
@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false", "server.port=8081",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:donor_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.listener.auto-startup=false",
        "bloodlink.documents.dossier=target/test-uploads"
})
class DonorServiceApplicationTests {

    @Test
    @DisplayName("L'application demarre sans aucun service externe (base H2 en memoire)")
    void contextLoads() {
    }
}