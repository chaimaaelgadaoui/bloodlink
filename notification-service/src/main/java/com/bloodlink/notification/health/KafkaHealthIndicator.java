package com.bloodlink.notification.health;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

/**
 * Etat de sante de la connexion a Kafka [SCRUM-95] : /actuator/health passe a DOWN si le broker ne repond pas.
 * Spring Boot ne fournit pas d'indicateur Kafka : on interroge le cluster (describeCluster) avec un delai court.
 */
@Component
public class KafkaHealthIndicator extends AbstractHealthIndicator {

    static final int DELAI_MS = 2000;

    private final ObjectProvider<KafkaAdmin> kafkaAdmin;

    public KafkaHealthIndicator(ObjectProvider<KafkaAdmin> kafkaAdmin) {
        super("Kafka health check failed");
        this.kafkaAdmin = kafkaAdmin;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) throws Exception {
        KafkaAdmin admin = kafkaAdmin.getIfAvailable();
        if (admin == null) {
            builder.down().withDetail("raison", "KafkaAdmin absent");
            return;
        }
        Map<String, Object> config = new HashMap<>(admin.getConfigurationProperties());
        config.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, DELAI_MS);
        config.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, DELAI_MS);
        Admin client = Admin.create(config);
        try {
            int noeuds = client.describeCluster().nodes().get(DELAI_MS, TimeUnit.MILLISECONDS).size();
            builder.up().withDetail("noeuds", noeuds);
        } finally {
            // pas de try-with-resources : close() sans delai peut bloquer tant qu'une requete est en attente
            client.close(Duration.ofSeconds(1));
        }
    }
}
