package com.bloodlink.request.kafka;

import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.event.DonValideEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Component
public class DonValideProducer {

    private static final Logger log = LoggerFactory.getLogger(DonValideProducer.class);
    public static final String TOPIC = "don-valide";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    public DonValideProducer(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
    }

    public void publier(Don don) {
        DemandeDon demande = don.getDemande();
        DonValideEvent event = new DonValideEvent(
                UUID.randomUUID().toString(),
                don.getId(),
                demande.getId(),
                don.getDonneurId(),
                demande.getCentreId(),
                demande.getGroupeSanguin().name(),
                don.getQuantite(),
                don.getDateDon());
        String json = jsonMapper.writeValueAsString(event);
        kafkaTemplate.send(TOPIC, String.valueOf(demande.getId()), json);
        log.info("Événement publié sur {} : {}", TOPIC, json);
    }
}