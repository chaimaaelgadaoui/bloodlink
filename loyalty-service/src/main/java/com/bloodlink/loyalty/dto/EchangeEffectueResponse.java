package com.bloodlink.loyalty.dto;

/** Resultat d'un echange : l'echange (avec son code) et le solde de points restant. */
public record EchangeEffectueResponse(EchangeResponse echange, int pointsRestants) {
}
