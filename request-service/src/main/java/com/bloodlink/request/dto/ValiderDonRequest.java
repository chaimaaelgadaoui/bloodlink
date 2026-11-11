package com.bloodlink.request.dto;

import jakarta.validation.constraints.NotBlank;

public record ValiderDonRequest(
        @NotBlank String validePar
) {}