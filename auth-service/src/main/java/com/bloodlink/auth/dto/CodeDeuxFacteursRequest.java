package com.bloodlink.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Code de l'appli (6 chiffres) ou code de secours (XXXXX-XXXXX). */
public record CodeDeuxFacteursRequest(
        @NotBlank(message = "Le code est obligatoire")
        @Pattern(regexp = "\\s*(\\d{6}|[A-Za-z0-9]{5}-?[A-Za-z0-9]{5})\\s*",
                 message = "Code a 6 chiffres ou code de secours")
        String code
) {
}
