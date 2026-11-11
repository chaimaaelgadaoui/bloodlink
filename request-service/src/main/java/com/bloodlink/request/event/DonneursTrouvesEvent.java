package com.bloodlink.request.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DonneursTrouvesEvent(
        String eventId,
        Long demandeId,
        String groupeSanguin,
        List<DonneurTrouve> donneurs,
        LocalDateTime dateMatching
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DonneurTrouve(Long donneurId, Double distanceKm) {}
}