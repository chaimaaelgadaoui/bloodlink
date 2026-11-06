package com.bloodlink.donor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Recalcule statutEligibilite de tous les donneurs [SCRUM-72] :
 * l'eligibilite change avec le temps (fin du delai depuis le dernier don, anniversaire).
 * - chaque nuit (par defaut a 2h, heure du Maroc) ;
 * - au demarrage, pour rattraper une nuit ou le service etait arrete.
 */
@Component
public class EligibiliteScheduler {

    private static final Logger log = LoggerFactory.getLogger(EligibiliteScheduler.class);
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    private final ProfilService profilService;

    public EligibiliteScheduler(ProfilService profilService) {
        this.profilService = profilService;
    }

    @Scheduled(cron = "${bloodlink.eligibilite.recalcul-cron:0 0 2 * * *}", zone = "Africa/Casablanca")
    public void recalculQuotidien() {
        recalculer("recalcul quotidien");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recalculAuDemarrage() {
        recalculer("recalcul au demarrage");
    }

    private void recalculer(String origine) {
        try {
            int changes = profilService.recalculerTous(LocalDate.now(FUSEAU));
            log.info("Eligibilite ({}) : {} donneur(s) mis a jour", origine, changes);
        } catch (RuntimeException e) {
            // Une erreur ne doit jamais arreter le service : on reessaiera au prochain passage
            log.error("Eligibilite ({}) : echec du recalcul", origine, e);
        }
    }
}