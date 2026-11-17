package com.bloodlink.loyalty.dto;

import java.time.LocalDateTime;

import com.bloodlink.loyalty.entity.EchangeRecompense;
import com.bloodlink.loyalty.entity.StatutEchange;

public record EchangeResponse(
        Long id,
        Long recompenseId,
        String recompenseNom,
        String partenaireNom,
        int pointsDepenses,
        String code,
        StatutEchange statut,
        LocalDateTime dateEchange,
        LocalDateTime dateUtilisation) {

    public static EchangeResponse from(EchangeRecompense e) {
        return new EchangeResponse(e.getId(), e.getRecompense().getId(), e.getRecompense().getNom(),
                e.getRecompense().getPartenaire().getNom(), e.getPointsDepenses(), e.getCodeUtilisation(),
                e.getStatut(), e.getDateEchange(), e.getDateUtilisation());
    }
}
