package com.bloodlink.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record RenvoyerOtpRequest(
        @NotBlank(message = "Le defi est obligatoire")
        String defiId
) {
}
