package com.bloodlink.donor.kafka;

import com.bloodlink.donor.event.DonValideEvent;
import com.bloodlink.donor.service.DonValideService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Ecoute le topic "don-valide" publie par request-service (SCRUM-78) [SCRUM-73].
 * Meme facon de faire que matching-service : message JSON en texte, lu avec JsonMapper.
 */
@Component
public class DonValideConsumer {

    private static final Logger log = LoggerFactory.getLogger(DonValideConsumer.class);
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    public static final String TOPIC = "don-valide";

    private final JsonMapper jsonMapper;
    private final DonValideService donValideService;

    public DonValideConsumer(JsonMapper jsonMapper, DonValideService donValideService) {
        this.jsonMapper = jsonMapper;
        this.donValideService = donValideService;
    }

    @KafkaListener(topics = TOPIC, groupId = "donor-service")
    public void onDonValide(String message) {
        DonValideEvent event;
        try {
            event = jsonMapper.readValue(message, DonValideEvent.class);
        } catch (JacksonException e) {
            // Message illisible : on le signale et on passe au suivant (sinon il bloquerait le topic)
            log.error("don-valide illisible, ignore : {}", message, e);
            return;
        }

        log.info("don-valide recu : don={}, donneur={}, date={}",
                event.donId(), event.donneurId(), event.dateDon());
        try {
            DonValideService.Resultat resultat = donValideService.traiter(event, LocalDate.now(FUSEAU));
            log.info("don-valide {} : {}", event.donId(), resultat);
        } catch (DataIntegrityViolationException e) {
            // Deux copies du meme message traitees en meme temps : la contrainte unique a bloque la 2e
            log.info("don-valide {} ignore : deja enregistre (doublon simultane)", event.donId());
        }
    }
}