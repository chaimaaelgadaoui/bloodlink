package com.bloodlink.center.dto;

import java.util.List;

/** Reserves d'un centre, pour la page publique (les 8 groupes, 0 poche si jamais saisi). */
public record ReserveCentreResponse(CentreResponse centre, List<ReserveGroupeResponse> stock) {
}
