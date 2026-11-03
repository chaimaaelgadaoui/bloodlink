package com.bloodlink.matching.event;

import java.time.LocalDateTime;
import java.util.List;

public record DonneursTrouvesEvent(
        String eventId,
        Long demandeId,
        String groupeSanguin,
        List<DonneurTrouve> donneurs,
        LocalDateTime dateMatching
) {
    public record DonneurTrouve(Long donneurId, Double distanceKm) {}
}