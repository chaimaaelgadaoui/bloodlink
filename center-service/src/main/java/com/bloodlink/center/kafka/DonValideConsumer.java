package com.bloodlink.center.kafka;

import com.bloodlink.center.event.DonValideEvent;
import com.bloodlink.center.service.StockDonService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consomme le topic don-valide (docs/kafka-events.md), group-id = nom du service [SCRUM-80]. */
@Component
public class DonValideConsumer {

    public static final String TOPIC = "don-valide";

    private static final Logger log = LoggerFactory.getLogger(DonValideConsumer.class);

    private final ObjectMapper objectMapper;
    private final StockDonService stockDonService;

    public DonValideConsumer(ObjectMapper objectMapper, StockDonService stockDonService) {
        this.objectMapper = objectMapper;
        this.stockDonService = stockDonService;
    }

    @KafkaListener(topics = TOPIC, groupId = "center-service")
    public void onDonValide(String message) {
        DonValideEvent event;
        try {
            event = objectMapper.readValue(message, DonValideEvent.class);
        } catch (Exception e) {
            // message illisible : inutile de le relire en boucle, on le saute (le contenu n'est pas journalise)
            log.error("Message {} illisible ignore ({})", TOPIC, e.getClass().getSimpleName());
            return;
        }
        stockDonService.traiter(event);
    }
}
