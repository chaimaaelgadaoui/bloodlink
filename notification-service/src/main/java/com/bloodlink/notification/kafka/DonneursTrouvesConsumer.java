package com.bloodlink.notification.kafka;

import com.bloodlink.notification.event.DonneursTrouvesEvent;
import com.bloodlink.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Consomme le topic donneurs-trouves (docs/kafka-events.md), group-id = nom du service. */
@Component
public class DonneursTrouvesConsumer {

    public static final String TOPIC = "donneurs-trouves";

    private static final Logger log = LoggerFactory.getLogger(DonneursTrouvesConsumer.class);

    private final JsonMapper jsonMapper;
    private final NotificationService notificationService;

    public DonneursTrouvesConsumer(JsonMapper jsonMapper, NotificationService notificationService) {
        this.jsonMapper = jsonMapper;
        this.notificationService = notificationService;
    }

    @KafkaListener(topics = TOPIC, groupId = "notification-service")
    public void onDonneursTrouves(String message) {
        DonneursTrouvesEvent event;
        try {
            event = jsonMapper.readValue(message, DonneursTrouvesEvent.class);
        } catch (RuntimeException e) {
            // message illisible : inutile de le relire en boucle, on le saute (le contenu n'est pas journalise)
            log.error("Message {} illisible ignore ({})", TOPIC, e.getClass().getSimpleName());
            return;
        }
        notificationService.traiter(event);
    }
}
