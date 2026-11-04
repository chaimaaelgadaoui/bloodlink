package com.bloodlink.request.dto;

import com.bloodlink.request.enums.EtatReponse;

import java.time.LocalDateTime;

public record SuiviDonneurResponse(
        Long donneurId,
        Double distanceKm,
        LocalDateTime dateNotification,
        EtatReponse etat,
        LocalDateTime dateReponse
) {}