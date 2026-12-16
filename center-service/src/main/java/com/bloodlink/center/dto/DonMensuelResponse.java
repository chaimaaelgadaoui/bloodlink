package com.bloodlink.center.dto;

/** Nombre de dons comptabilises sur un mois (month : 1 a 12). */
public record DonMensuelResponse(int month, long dons) {
}
