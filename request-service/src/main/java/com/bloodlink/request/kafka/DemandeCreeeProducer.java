package com.bloodlink.request.kafka;

import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.event.DemandeCreeeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Component
public class DemandeCreeeProducer {

    private static final Logger log = LoggerFactory.getLogger(DemandeCreeeProducer.class);
    public static final String TOPIC = "demande-creee";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    public DemandeCreeeProducer(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
    }

    public void publier(DemandeDon d) {
        DemandeCreeeEvent event = new DemandeCreeeEvent(
                UUID.randomUUID().toString(),
                d.getId(),
                d.getCentreId(),
                d.getGroupeSanguin().name(),
                d.getQuantiteRequise(),
                d.getNiveauUrgence().name(),
                d.getLatitude(),
                d.getLongitude(),
                d.getDateCreation());
        String json = jsonMapper.writeValueAsString(event);
        kafkaTemplate.send(TOPIC, String.valueOf(d.getId()), json);
        log.info("Événement publié sur {} : {}", TOPIC, json);
    }
}