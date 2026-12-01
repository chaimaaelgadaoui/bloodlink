package com.bloodlink.center.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Fiche d'un centre creee par l'administrateur, via l'auth-service [SCRUM-251]. */
public record CentreInterneRequest(
        @NotNull(message = "l'id du compte est obligatoire")
        Long utilisateurId,
        @NotBlank(message = "le nom est obligatoire")
        @Size(max = 150, message = "le nom ne doit pas depasser 150 caracteres")
        String nom,
        @NotBlank(message = "l'adresse est obligatoire")
        @Size(max = 255, message = "l'adresse ne doit pas depasser 255 caracteres")
        String adresse,
        @NotBlank(message = "la ville est obligatoire")
        @Size(max = 100, message = "la ville ne doit pas depasser 100 caracteres")
        String ville,
        @NotNull(message = "la latitude est obligatoire")
        @DecimalMin(value = "-90.0", message = "la latitude doit etre comprise entre -90 et 90")
        @DecimalMax(value = "90.0", message = "la latitude doit etre comprise entre -90 et 90")
        Double latitude,
        @NotNull(message = "la longitude est obligatoire")
        @DecimalMin(value = "-180.0", message = "la longitude doit etre comprise entre -180 et 180")
        @DecimalMax(value = "180.0", message = "la longitude doit etre comprise entre -180 et 180")
        Double longitude,
        @Pattern(regexp = "^[0-9+ ()-]{6,20}$", message = "telephone invalide")
        String telephone) {
}
