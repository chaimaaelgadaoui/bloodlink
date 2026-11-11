package com.bloodlink.request.dto;

import com.bloodlink.request.enums.StatutDemande;

import java.util.List;

public record SuiviDemandeResponse(
        Long demandeId,
        StatutDemande statut,
        int notifies,
        int confirmes,
        int declines,
        int enAttente,
        List<SuiviDonneurResponse> donneurs
) {}