package com.bloodlink.auth.event;

import java.time.Instant;

/**
 * Evenement interne : l'administrateur a desactive (actif = false) ou reactive (actif = true) le compte d'un centre.
 * Il n'est envoye sur Kafka (topic centre-statut) qu'APRES l'enregistrement en base (CentreStatutProducer).
 */
public record CentreStatutChange(Long utilisateurId, boolean actif, Instant dateChangement) {
}
