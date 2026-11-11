package com.bloodlink.loyalty.kafka;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.bloodlink.loyalty.entity.EvenementSortant;
import com.bloodlink.loyalty.repository.EvenementSortantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Publie sur Kafka les evenements de la boite d'envoi [SCRUM-83].
 * Livraison "au moins une fois" : une ligne n'est marquee publiee qu'apres l'accuse de reception de Kafka. Si l'envoi
 * echoue (Kafka indisponible, delai depasse), la ligne reste en attente et sera reessayee au passage suivant ;
 * on s'arrete a la premiere erreur pour conserver l'ordre et ne pas marteler un broker en panne.
 * Un accuse perdu peut produire un doublon : les consommateurs dedoublonnent (par donId).
 */
@Component
@ConditionalOnProperty(name = "loyalty.outbox.actif", havingValue = "true", matchIfMissing = true)
public class PublicationOutbox {

    private static final Logger log = LoggerFactory.getLogger(PublicationOutbox.class);

    static final long DELAI_ACCUSE_SECONDES = 10;

    private final EvenementSortantRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public PublicationOutbox(EvenementSortantRepository repository, KafkaTemplate<String, String> kafkaTemplate) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelayString = "${loyalty.outbox.intervalle-ms:2000}", initialDelayString = "${loyalty.outbox.intervalle-ms:2000}")
    public void publierEnAttente() {
        List<EvenementSortant> enAttente = repository.findTop50ByPublieLeIsNullOrderByIdAsc();
        for (EvenementSortant evenement : enAttente) {
            try {
                kafkaTemplate.send(evenement.getTopic(), evenement.getCle(), evenement.getPayload())
                        .get(DELAI_ACCUSE_SECONDES, TimeUnit.SECONDS);
                evenement.setPublieLe(Instant.now());
                repository.save(evenement);
                log.info("Evenement publie sur {} (id={})", evenement.getTopic(), evenement.getId());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                // le contenu n'est pas journalise ; la ligne reste en attente
                evenement.setTentatives(evenement.getTentatives() + 1);
                repository.save(evenement);
                log.warn("Publication de l'evenement id={} sur {} impossible ({}), nouvel essai plus tard (tentative {})",
                        evenement.getId(), evenement.getTopic(), e.getClass().getSimpleName(), evenement.getTentatives());
                return;
            }
        }
    }
}
