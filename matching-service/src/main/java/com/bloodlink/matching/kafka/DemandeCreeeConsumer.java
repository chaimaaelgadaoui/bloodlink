package com.bloodlink.matching.kafka;

import com.bloodlink.matching.event.DemandeCreeeEvent;
import com.bloodlink.matching.event.DonneursTrouvesEvent;
import com.bloodlink.matching.service.MatchingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class DemandeCreeeConsumer {

    private static final Logger log = LoggerFactory.getLogger(DemandeCreeeConsumer.class);

    private final JsonMapper jsonMapper;
    private final MatchingService matchingService;
    private final DonneursTrouvesProducer producer;

    public DemandeCreeeConsumer(JsonMapper jsonMapper, MatchingService matchingService, DonneursTrouvesProducer producer) {
        this.jsonMapper = jsonMapper;
        this.matchingService = matchingService;
        this.producer = producer;
    }

    @KafkaListener(topics = "demande-creee", groupId = "matching-service")
    public void onDemandeCreee(String message) {
        DemandeCreeeEvent demande = jsonMapper.readValue(message, DemandeCreeeEvent.class);
        log.info("Demande reçue : id={}, groupe={}, urgence={}",
                demande.demandeId(), demande.groupeSanguin(), demande.niveauUrgence());

        var donneurs = matchingService.trouverDonneurs(demande);

        producer.publier(new DonneursTrouvesEvent(
                UUID.randomUUID().toString(),
                demande.demandeId(),
                demande.groupeSanguin(),
                donneurs,
                LocalDateTime.now()));
    }
}