package com.bloodlink.loyalty.dto;

import com.bloodlink.loyalty.entity.NiveauFidelite;
import com.bloodlink.loyalty.entity.PointsDonneur;

/** pointsActuels = solde depensable ; pointsCumules = total gagne (determine le niveau, ne baisse jamais). */
public record MesPointsResponse(int pointsActuels, int pointsCumules, NiveauFidelite niveau, int nombreDonsTotal) {

    public static MesPointsResponse from(PointsDonneur p) {
        return new MesPointsResponse(p.getPointsActuels(), p.getPointsCumules(), p.getNiveau(), p.getNombreDonsTotal());
    }

    /** Donneur qui n'a encore aucun don credite. */
    public static MesPointsResponse vide() {
        return new MesPointsResponse(0, 0, NiveauFidelite.BRONZE, 0);
    }
}
