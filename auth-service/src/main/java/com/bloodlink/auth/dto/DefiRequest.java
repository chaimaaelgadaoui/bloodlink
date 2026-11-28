package com.bloodlink.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record DefiRequest(@NotBlank(message = "Le defi est obligatoire") String defiId) {
}
