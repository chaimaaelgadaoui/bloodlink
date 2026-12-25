package com.bloodlink.loyalty.kafka;

import com.bloodlink.loyalty.client.DonneurIdentiteClient;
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
    private final DonneurIdentiteClient donneurClient;

    public DonValideConsumer(JsonMapper jsonMapper, PointsService pointsService,
                             DonneurIdentiteClient donneurClient) {
        this.jsonMapper = jsonMapper;
        this.pointsService = pointsService;
        this.donneurClient = donneurClient;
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
        // Le request-service publie l'id du COMPTE du donneur ; les points sont portes par l'id du PROFIL donneur
        // (celui que retrouve GET /api/loyalty/mes-points). Si le donor-service est indisponible, l'exception
        // remonte au gestionnaire d'erreurs (KafkaConsumerConfig) : nouvelles tentatives espacees, puis don-valide.DLT.
        Long profilId = event.donneurId() == null ? null
                : donneurClient.donneurIdPourCompte(event.donneurId()).orElse(null);
        if (profilId == null) {
            log.warn("don-valide ignore : aucun profil donneur pour le compte (donId={})", event.donId());
            return;
        }
        pointsService.traiter(new DonValideEvent(event.eventId(), event.donId(), event.demandeId(), profilId,
                event.centreId(), event.groupeSanguin(), event.quantite(), event.dateDon()));
    }
}
