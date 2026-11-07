package com.bloodlink.request.dto;

import com.bloodlink.request.enums.TypeReponse;
import jakarta.validation.constraints.NotNull;

public record RepondreRequest(
        @NotNull Long donneurId,
        @NotNull TypeReponse reponse
) {}