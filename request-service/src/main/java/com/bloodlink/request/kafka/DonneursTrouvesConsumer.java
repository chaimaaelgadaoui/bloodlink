package com.bloodlink.request.kafka;

import com.bloodlink.request.event.DonneursTrouvesEvent;
import com.bloodlink.request.service.SuiviService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class DonneursTrouvesConsumer {

    private static final Logger log = LoggerFactory.getLogger(DonneursTrouvesConsumer.class);

    private final JsonMapper jsonMapper;
    private final SuiviService suiviService;

    public DonneursTrouvesConsumer(JsonMapper jsonMapper, SuiviService suiviService) {
        this.jsonMapper = jsonMapper;
        this.suiviService = suiviService;
    }

    @KafkaListener(topics = "donneurs-trouves", groupId = "request-service")
    public void onDonneursTrouves(String message) {
        try {
            DonneursTrouvesEvent event = jsonMapper.readValue(message, DonneursTrouvesEvent.class);
            log.info("donneurs-trouves reçu : demande {}, {} donneur(s)", event.demandeId(),
                    event.donneurs() == null ? 0 : event.donneurs().size());
            suiviService.enregistrerNotifications(event);
        } catch (RuntimeException e) {
            log.error("Message donneurs-trouves illisible ignoré : {}", e.getMessage());
        }
    }
}