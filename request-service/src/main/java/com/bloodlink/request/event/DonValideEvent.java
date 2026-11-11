package com.bloodlink.request.event;

import java.time.LocalDateTime;

public record DonValideEvent(
        String eventId,
        Long donId,
        Long demandeId,
        Long donneurId,
        Long centreId,
        String groupeSanguin,
        Integer quantite,
        LocalDateTime dateDon
) {}