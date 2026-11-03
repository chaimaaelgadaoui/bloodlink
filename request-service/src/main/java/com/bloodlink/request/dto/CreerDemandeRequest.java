package com.bloodlink.request.dto;

import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record CreerDemandeRequest(
        @NotNull Long centreId,
        @NotNull GroupeSanguin groupeSanguin,
        @NotNull @Min(1) Integer quantiteRequise,
        @NotNull NiveauUrgence niveauUrgence,
        Double latitude,
        Double longitude,
        @Future LocalDateTime dateExpiration
) {}