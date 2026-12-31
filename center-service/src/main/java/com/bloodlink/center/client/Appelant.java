package com.bloodlink.center.client;

/**
 * Compte CENTRE a l'origine d'un appel au donor-service, transmis pour le journal d'audit [SCRUM-277].
 * {@code adresseIp} vient de X-Client-Ip, pose par la gateway ; null si absente.
 */
public record Appelant(Long utilisateurId, String adresseIp) {
}
