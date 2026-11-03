package com.bloodlink.matching.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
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