package com.bloodlink.loyalty.dto;

import com.bloodlink.loyalty.entity.Recompense;

public record RecompenseResponse(
        Long id,
        String nom,
        String description,
        String type,
        int coutPoints,
        int stockDisponible,
        boolean disponible,
        PartenaireResponse partenaire) {

    public static RecompenseResponse from(Recompense r) {
        return new RecompenseResponse(r.getId(), r.getNom(), r.getDescription(), r.getType(), r.getCoutPoints(),
                r.getStockDisponible(), r.getStockDisponible() > 0, PartenaireResponse.from(r.getPartenaire()));
    }
}
