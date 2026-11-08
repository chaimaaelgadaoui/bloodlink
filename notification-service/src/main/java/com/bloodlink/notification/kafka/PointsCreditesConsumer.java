package com.bloodlink.notification.kafka;

import com.bloodlink.notification.event.PointsCreditesEvent;
import com.bloodlink.notification.service.ConfirmationDonService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Consomme le topic points-credites (docs/kafka-events.md), group-id = nom du service [SCRUM-83]. */
@Component
public class PointsCreditesConsumer {

    public static final String TOPIC = "points-credites";

    private static final Logger log = LoggerFactory.getLogger(PointsCreditesConsumer.class);

    private final JsonMapper jsonMapper;
    private final ConfirmationDonService confirmationService;

    public PointsCreditesConsumer(JsonMapper jsonMapper, ConfirmationDonService confirmationService) {
        this.jsonMapper = jsonMapper;
        this.confirmationService = confirmationService;
    }

    @KafkaListener(topics = TOPIC, groupId = "notification-service")
    public void onPointsCredites(String message) {
        PointsCreditesEvent event;
        try {
            event = jsonMapper.readValue(message, PointsCreditesEvent.class);
        } catch (RuntimeException e) {
            // message illisible : inutile de le relire en boucle, on le saute (le contenu n'est pas journalise)
            log.error("Message {} illisible ignore ({})", TOPIC, e.getClass().getSimpleName());
            return;
        }
        confirmationService.traiter(event);
    }
}
