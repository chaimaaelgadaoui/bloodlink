package com.bloodlink.auth.kafka;

import com.bloodlink.auth.event.CentreStatutChange;
import com.bloodlink.auth.event.CentreStatutEvent;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publie sur le topic centre-statut quand l'administrateur desactive ou reactive un centre.
 * - Seulement APRES le commit : si l'enregistrement echoue, aucun message n'est envoye.
 * - Envoi en arriere-plan : l'administrateur n'attend jamais Kafka, et une panne de Kafka ne fait pas
 *   echouer la desactivation (un nouveau clic renvoie le message ; le center-service ignore les doublons).
 */
@Component
public class CentreStatutProducer {

    public static final String TOPIC = "centre-statut";

    private static final Logger log = LoggerFactory.getLogger(CentreStatutProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final Executor executor;

    @Autowired
    public CentreStatutProducer(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper) {
        this(kafkaTemplate, jsonMapper, ForkJoinPool.commonPool());
    }

    CentreStatutProducer(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper, Executor executor) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.executor = executor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void apresChangement(CentreStatutChange changement) {
        executor.execute(() -> publier(changement));
    }

    void publier(CentreStatutChange changement) {
        String cle = String.valueOf(changement.utilisateurId());
        try {
            CentreStatutEvent event = new CentreStatutEvent(UUID.randomUUID().toString(),
                    changement.utilisateurId(), changement.actif(), changement.dateChangement().toString());
            String json = jsonMapper.writeValueAsString(event);
            kafkaTemplate.send(TOPIC, cle, json).whenComplete((resultat, erreur) -> {
                if (erreur != null) {
                    log.warn("centre-statut non publie pour le compte {} ({})", cle, erreur.getClass().getSimpleName());
                } else {
                    log.info("Evenement publie sur {} : compte {}, actif={}", TOPIC, cle, changement.actif());
                }
            });
        } catch (RuntimeException e) {
            log.warn("centre-statut non publie pour le compte {} ({})", cle, e.getClass().getSimpleName());
        }
    }
}
