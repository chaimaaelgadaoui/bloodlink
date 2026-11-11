package com.bloodlink.loyalty.event;

import java.time.LocalDateTime;

import com.bloodlink.loyalty.entity.NiveauFidelite;

/**
 * Evenement du topic points-credites (docs/kafka-events.md), publie par le loyalty-service apres le credit des
 * points d'un don valide [SCRUM-83]. Il ne contient AUCUNE donnee personnelle, seulement des identifiants :
 * donneurId = id du PROFIL donneur (Donneur.id du donor-service).
 * pointsActuels = solde depensable apres le credit ; pointsCumules = total gagne (determine le niveau).
 */
public record PointsCreditesEvent(
        String eventId,
        Long donId,
        Long demandeId,
        Long donneurId,
        int pointsGagnes,
        int pointsActuels,
        int pointsCumules,
        NiveauFidelite niveau,
        NiveauFidelite niveauPrecedent,
        boolean niveauChange,
        LocalDateTime dateCredit) {

    public static final String TOPIC = "points-credites";
}
