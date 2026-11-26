package com.bloodlink.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Code a 6 chiffres tape par l'utilisateur [verification email]. */
public record VerificationCodeRequest(
        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "Format d'email invalide")
        String email,

        @NotBlank(message = "Le code est obligatoire")
        @Pattern(regexp = "^\\d{6}$", message = "Le code contient exactement 6 chiffres")
        String code
) {
}