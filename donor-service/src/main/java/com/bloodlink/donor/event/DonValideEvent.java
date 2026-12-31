package com.bloodlink.donor.event;

import java.time.LocalDateTime;

/**
 * Evenement publie par request-service sur le topic "don-valide" (SCRUM-78) et lu ici [SCRUM-73].
 * Copie exacte de request-service/event/DonValideEvent : memes noms et memes types.
 * donneurId = id du COMPTE (auth-service, X-User-Id), pas l'id du profil : voir DonValideService.
 */
public record DonValideEvent(
        String eventId,
        Long donId,
        Long demandeId,
        Long donneurId,
        Long centreId,
        String groupeSanguin,
        Integer quantite,
        LocalDateTime dateDon
) {
}
