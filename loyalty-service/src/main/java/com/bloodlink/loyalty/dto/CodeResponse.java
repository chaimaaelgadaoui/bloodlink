package com.bloodlink.loyalty.dto;

import java.time.LocalDateTime;

import com.bloodlink.loyalty.entity.EchangeRecompense;
import com.bloodlink.loyalty.entity.StatutEchange;

/** Vue d'un code pour l'ADMIN (verification et utilisation). */
public record CodeResponse(
        String code,
        StatutEchange statut,
        Long donneurId,
        String recompenseNom,
        String partenaireNom,
        int pointsDepenses,
        LocalDateTime dateEchange,
        LocalDateTime dateUtilisation) {

    public static CodeResponse from(EchangeRecompense e) {
        return new CodeResponse(e.getCodeUtilisation(), e.getStatut(), e.getDonneurId(), e.getRecompense().getNom(),
                e.getRecompense().getPartenaire().getNom(), e.getPointsDepenses(), e.getDateEchange(),
                e.getDateUtilisation());
    }
}
