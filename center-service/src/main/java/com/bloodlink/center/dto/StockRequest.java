package com.bloodlink.center.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Corps de PUT /api/stocks/me/{groupe}. Le centre et le groupe ne viennent jamais du body. */
public record StockRequest(
        @NotNull(message = "la quantite de poches est obligatoire")
        @Min(value = 0, message = "la quantite de poches doit etre superieure ou egale a 0")
        @Max(value = 100000, message = "la quantite de poches ne doit pas depasser 100000")
        Integer quantitePoches,

        @NotNull(message = "le seuil d'alerte est obligatoire")
        @Min(value = 0, message = "le seuil d'alerte doit etre superieur ou egal a 0")
        @Max(value = 100000, message = "le seuil d'alerte ne doit pas depasser 100000")
        Integer seuilAlerte) {
}
