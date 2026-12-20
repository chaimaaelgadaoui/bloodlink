package com.bloodlink.donor.audit;

import com.bloodlink.donor.repository.AuditAccesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Conservation des adresses IP du journal d'audit [SCRUM-109, SCRUM-252].
 * L'adresse IP est une donnee personnelle (loi 09-08) : elle est effacee apres
 * {@code bloodlink.audit.conservation-ip-jours} jours (365 par defaut). La ligne d'audit elle-meme
 * (qui, quoi, quand, resultat) est conservee : la tracabilite ne depend pas de l'adresse.
 * Passage chaque nuit et au demarrage, pour rattraper une nuit ou le service etait arrete.
 */
@Component
public class AuditConservation {

    private static final Logger log = LoggerFactory.getLogger(AuditConservation.class);
    static final int DUREE_PAR_DEFAUT_JOURS = 365;

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    private final AuditAccesRepository repository;
    private final int dureeJours;
    private final Clock horloge;

    @Autowired
    public AuditConservation(AuditAccesRepository repository,
                             @Value("${bloodlink.audit.conservation-ip-jours:" + DUREE_PAR_DEFAUT_JOURS + "}") int dureeJours) {
        this(repository, dureeJours, Clock.system(FUSEAU));
    }

    AuditConservation(AuditAccesRepository repository, int dureeJours, Clock horloge) {
        this.repository = repository;
        this.horloge = horloge;
        // Une valeur absurde (0 ou negative) effacerait toutes les adresses : on garde la duree par defaut.
        this.dureeJours = dureeJours > 0 ? dureeJours : DUREE_PAR_DEFAUT_JOURS;
    }

    @Scheduled(cron = "${bloodlink.audit.purge-cron:0 30 3 * * *}", zone = "Africa/Casablanca")
    public void passageQuotidien() {
        passer("passage quotidien");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void passageAuDemarrage() {
        passer("passage au demarrage");
    }

    /** Efface les adresses IP des lignes plus anciennes que la duree de conservation ; renvoie leur nombre. */
    public int anonymiserAdresses(LocalDateTime maintenant) {
        return repository.anonymiserAdressesAvant(maintenant.minusDays(dureeJours));
    }

    private void passer(String origine) {
        try {
            int nombre = anonymiserAdresses(LocalDateTime.now(horloge));
            log.info("Audit ({}) : {} adresse(s) IP effacee(s) apres {} jours", origine, nombre, dureeJours);
        } catch (RuntimeException e) {
            // Une erreur ne doit jamais arreter le service : on reessaiera au prochain passage
            log.error("Audit ({}) : echec de l'effacement des adresses IP", origine, e);
        }
    }
}
