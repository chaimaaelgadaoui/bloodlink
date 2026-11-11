package com.bloodlink.request.scheduler;

import com.bloodlink.request.service.ExpirationService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class ExpirationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpirationScheduler.class);

    private final ExpirationService expirationService;

    /** Toutes les 30 secondes (réglable avec bloodlink.expiration.intervalle-ms). */
    @Scheduled(fixedRateString = "${bloodlink.expiration.intervalle-ms:30000}")
    public void expirerDemandes() {
        int nb = expirationService.expirer(LocalDateTime.now());
        if (nb > 0) {
            log.info("Tâche planifiée : {} demande(s) passée(s) en EXPIREE", nb);
        }
    }
}