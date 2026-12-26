package com.bloodlink.loyalty.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Reprise des messages don-valide en echec (donor-service ou base indisponible).
 * Sans cette configuration, Spring Kafka fait 10 tentatives immediates puis passe au message suivant :
 * les points du don seraient perdus. Ici les tentatives sont espacees (1 s, 2 s, 4 s ... jusqu'a 60 s)
 * pendant au plus 30 minutes, puis le message part dans don-valide.DLT pour etre rejoue a la main.
 * Le traitement est idempotent (DonCredite par donId) : une reprise ne credite jamais deux fois.
 */
@Configuration
public class KafkaConsumerConfig {

    public static final String TOPIC_DLT = "don-valide.DLT";

    @Bean
    NewTopic donValideDlt() {
        return TopicBuilder.name(TOPIC_DLT).partitions(1).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate,
                                          @Value("${loyalty.kafka.reprise.intervalle-initial-ms:1000}") long initial,
                                          @Value("${loyalty.kafka.reprise.intervalle-max-ms:60000}") long max,
                                          @Value("${loyalty.kafka.reprise.duree-max-ms:1800000}") long dureeMax) {
        ExponentialBackOff backOff = new ExponentialBackOff(initial, 2.0);
        backOff.setMaxInterval(max);
        backOff.setMaxElapsedTime(dureeMax);
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, e) -> new TopicPartition(TOPIC_DLT, 0));
        return new DefaultErrorHandler(recoverer, backOff);
    }
}
