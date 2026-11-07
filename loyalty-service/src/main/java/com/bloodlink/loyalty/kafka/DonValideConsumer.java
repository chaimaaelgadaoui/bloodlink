package com.bloodlink.loyalty.kafka;

import com.bloodlink.loyalty.event.DonValideEvent;
import com.bloodlink.loyalty.service.PointsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Consomme le topic don-valide (docs/kafka-events.md), group-id = nom du service [SCRUM-81]. */
@Component
public class DonValideConsumer {

    public static final String TOPIC = "don-valide";

    private static final Logger log = LoggerFactory.getLogger(DonValideConsumer.class);

    private final JsonMapper jsonMapper;
    private final PointsService pointsService;

    public DonValideConsumer(JsonMapper jsonMapper, PointsService pointsService) {
        this.jsonMapper = jsonMapper;
        this.pointsService = pointsService;
    }

    @KafkaListener(topics = TOPIC, groupId = "loyalty-service")
    public void onDonValide(String message) {
        DonValideEvent event;
        try {
            event = jsonMapper.readValue(message, DonValideEvent.class);
        } catch (RuntimeException e) {
            // message illisible : inutile de le relire en boucle, on le saute (le contenu n'est pas journalise)
            log.error("Message {} illisible ignore ({})", TOPIC, e.getClass().getSimpleName());
            return;
        }
        pointsService.traiter(event);
    }
}
