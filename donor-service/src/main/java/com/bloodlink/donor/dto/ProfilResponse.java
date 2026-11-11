package com.bloodlink.donor.dto;

import com.bloodlink.donor.entity.Donneur;

import java.time.LocalDate;

/** Profil renvoye au front : memes champs que l'interface Donneur du front (models.ts). */
public record ProfilResponse(
        Long id,
        String nom,
        String email,
        String telephone,
        String groupeSanguin,
        LocalDate dateNaissance,
        double poids,
        double latitude,
        double longitude,
        LocalDate dateDernierDon,
        String statutEligibilite
) {
    public static ProfilResponse from(Donneur d) {
        return new ProfilResponse(
                d.getId(),
                d.getNom(),
                d.getEmail(),
                d.getTelephone(),
                d.getGroupeSanguin(),
                d.getDateNaissance(),
                d.getPoids(),
                d.getLatitude(),
                d.getLongitude(),
                d.getDateDernierDon(),
                d.getStatutEligibilite());
    }
}