package com.bloodlink.center.kafka;

import com.bloodlink.center.event.CentreStatutEvent;
import com.bloodlink.center.service.CentreStatutService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Consomme le topic centre-statut (docs/kafka-events.md) : desactivation et reactivation des centres. */
@Component
public class CentreStatutConsumer {

    public static final String TOPIC = "centre-statut";

    private static final Logger log = LoggerFactory.getLogger(CentreStatutConsumer.class);

    private final JsonMapper jsonMapper;
    private final CentreStatutService service;

    public CentreStatutConsumer(JsonMapper jsonMapper, CentreStatutService service) {
        this.jsonMapper = jsonMapper;
        this.service = service;
    }

    @KafkaListener(topics = TOPIC, groupId = "center-service")
    public void onCentreStatut(String message) {
        CentreStatutEvent event;
        try {
            event = jsonMapper.readValue(message, CentreStatutEvent.class);
        } catch (Exception e) {
            log.error("Message {} illisible ignore ({})", TOPIC, e.getClass().getSimpleName());
            return;
        }
        service.appliquer(event);
    }
}
