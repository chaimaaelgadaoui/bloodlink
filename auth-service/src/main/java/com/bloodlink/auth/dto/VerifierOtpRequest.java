package com.bloodlink.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifierOtpRequest(

        @NotBlank(message = "Le defi est obligatoire")
        String defiId,

        @NotBlank(message = "Le code est obligatoire")
        // 6 chiffres (e-mail ou appli) ou code de secours XXXXX-XXXXX
        @Pattern(regexp = "\\s*(\\d{6}|[A-Za-z0-9]{5}-?[A-Za-z0-9]{5})\\s*",
                 message = "Code a 6 chiffres ou code de secours")
        String code
) {
}
