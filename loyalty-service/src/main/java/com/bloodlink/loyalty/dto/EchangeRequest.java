package com.bloodlink.loyalty.dto;

import jakarta.validation.constraints.NotNull;

/** Corps de POST /api/loyalty/echanges. Le donneur ne vient jamais du body : il est deduit de X-User-Id. */
public record EchangeRequest(
        @NotNull(message = "la recompense est obligatoire")
        Long recompenseId) {
}
