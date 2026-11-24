package com.bloodlink.loyalty.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Creation d'une recompense (ADMIN). Le partenaire est obligatoire. */
public record RecompenseRequest(
        @NotBlank(message = "le nom est obligatoire")
        @Size(max = 150, message = "le nom ne doit pas depasser 150 caracteres")
        String nom,

        @Size(max = 500, message = "la description ne doit pas depasser 500 caracteres")
        String description,

        @Size(max = 100, message = "le type ne doit pas depasser 100 caracteres")
        String type,

        @NotNull(message = "le cout en points est obligatoire")
        @Min(value = 1, message = "le cout en points doit etre superieur ou egal a 1")
        @Max(value = 1000000, message = "le cout en points ne doit pas depasser 1000000")
        Integer coutPoints,

        @NotNull(message = "le stock est obligatoire")
        @Min(value = 0, message = "le stock doit etre superieur ou egal a 0")
        @Max(value = 1000000, message = "le stock ne doit pas depasser 1000000")
        Integer stockDisponible,

        @NotNull(message = "le partenaire est obligatoire")
        Long partenaireId) {
}
