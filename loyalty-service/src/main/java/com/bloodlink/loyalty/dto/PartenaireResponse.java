package com.bloodlink.loyalty.dto;

import com.bloodlink.loyalty.entity.Partenaire;

public record PartenaireResponse(Long id, String nom, String type, String adresse) {

    public static PartenaireResponse from(Partenaire p) {
        return new PartenaireResponse(p.getId(), p.getNom(), p.getType(), p.getAdresse());
    }
}
