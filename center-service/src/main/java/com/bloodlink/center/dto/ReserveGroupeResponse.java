package com.bloodlink.center.dto;

import com.bloodlink.center.entity.GroupeSanguin;

/** Niveau d'un groupe dans un centre : aucune donnee personnelle. */
public record ReserveGroupeResponse(GroupeSanguin groupeSanguin, int quantitePoches, int seuilAlerte) {
}
