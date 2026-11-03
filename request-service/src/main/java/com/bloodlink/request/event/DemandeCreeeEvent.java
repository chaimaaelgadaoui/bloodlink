package com.bloodlink.request.event;

import java.time.LocalDateTime;

public record DemandeCreeeEvent(
        String eventId,
        Long demandeId,
        Long centreId,
        String groupeSanguin,
        Integer quantiteRequise,
        String niveauUrgence,
        Double latitude,
        Double longitude,
        LocalDateTime dateCreation
) {}