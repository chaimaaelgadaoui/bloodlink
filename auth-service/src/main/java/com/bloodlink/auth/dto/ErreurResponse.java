package com.bloodlink.auth.dto;

import java.time.Instant;
import java.util.Map;

/** Format unique de toutes les erreurs renvoyees par auth-service. */
public record ErreurResponse(
        Instant timestamp,
        int status,
        String erreur,
        String message,
        String chemin,
        Map<String, String> details
) {
}