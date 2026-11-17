package com.bloodlink.loyalty.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PartenaireRequest(
        @NotBlank(message = "le nom est obligatoire")
        @Size(max = 150, message = "le nom ne doit pas depasser 150 caracteres")
        String nom,

        @Size(max = 100, message = "le type ne doit pas depasser 100 caracteres")
        String type,

        @Size(max = 255, message = "l'adresse ne doit pas depasser 255 caracteres")
        String adresse) {
}
