package com.bloodlink.matching.kafka;

import com.bloodlink.matching.event.DonneursTrouvesEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class DonneursTrouvesProducer {

    private static final Logger log = LoggerFactory.getLogger(DonneursTrouvesProducer.class);
    public static final String TOPIC = "donneurs-trouves";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    public DonneursTrouvesProducer(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
    }

    public void publier(DonneursTrouvesEvent event) {
        String json = jsonMapper.writeValueAsString(event);
        kafkaTemplate.send(TOPIC, String.valueOf(event.demandeId()), json);
        log.info("Événement publié sur {} : {}", TOPIC, json);
    }
}