package com.bloodlink.auth.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Creation d'un compte centre par l'administrateur [SCRUM-251]. Pas de mot de passe : le centre le choisit. */
public record CreationCentreRequest(
        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 150, message = "Le nom ne doit pas depasser 150 caracteres")
        String nom,
        @NotBlank(message = "L'email professionnel est obligatoire")
        @Size(max = 254, message = "L'email ne doit pas depasser 254 caracteres")
        @Email(message = "Format d'email invalide")
        String email,
        @NotBlank(message = "L'adresse est obligatoire")
        @Size(max = 255, message = "L'adresse ne doit pas depasser 255 caracteres")
        String adresse,
        @NotBlank(message = "La ville est obligatoire")
        @Size(max = 100, message = "La ville ne doit pas depasser 100 caracteres")
        String ville,
        @NotNull(message = "La latitude est obligatoire")
        @DecimalMin(value = "-90.0", message = "La latitude doit etre comprise entre -90 et 90")
        @DecimalMax(value = "90.0", message = "La latitude doit etre comprise entre -90 et 90")
        Double latitude,
        @NotNull(message = "La longitude est obligatoire")
        @DecimalMin(value = "-180.0", message = "La longitude doit etre comprise entre -180 et 180")
        @DecimalMax(value = "180.0", message = "La longitude doit etre comprise entre -180 et 180")
        Double longitude,
        @Pattern(regexp = "^[0-9+ ()-]{6,20}$", message = "Telephone invalide")
        String telephone) {
}
