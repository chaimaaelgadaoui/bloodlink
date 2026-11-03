package com.bloodlink.matching.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;

/** Champs utiles de l'entité Donneur du donor-service (nom, email... sont ignorés). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DonneurDto(
        Long id,
        String groupeSanguin,
        Double latitude,
        Double longitude,
        LocalDate dateDernierDon,
        String statutEligibilite,
        LocalDate dateNaissance,
        Double poids
) {}