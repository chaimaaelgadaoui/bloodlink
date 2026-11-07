package com.bloodlink.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** SMS simule : aucun fournisseur SMS, le "envoi" est un simple log avec le numero masque. */
@Component
public class SmsSimuleSender {

    private static final Logger log = LoggerFactory.getLogger(SmsSimuleSender.class);

    public void envoyer(String telephone, Long demandeId, String texte) {
        log.info("SMS simule vers {} (demande {}) : {}", masquer(telephone), demandeId, texte);
    }

    /** Garde uniquement les 4 derniers chiffres : "+212 600-123456" -> "***3456". */
    static String masquer(String telephone) {
        String chiffres = telephone == null ? "" : telephone.replaceAll("\\D", "");
        if (chiffres.length() <= 4) {
            return "***";
        }
        return "***" + chiffres.substring(chiffres.length() - 4);
    }
}
