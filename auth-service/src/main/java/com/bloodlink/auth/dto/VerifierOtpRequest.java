package com.bloodlink.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifierOtpRequest(

        @NotBlank(message = "Le defi est obligatoire")
        String defiId,

        @NotBlank(message = "Le code est obligatoire")
        @Pattern(regexp = "\\d{6}", message = "Le code contient 6 chiffres")
        String code
) {
}
