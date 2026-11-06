package com.bloodlink.donor.dto;

import java.time.Instant;
import java.util.Map;

/** Format unique des erreurs (le meme qu'auth-service). */
public record ErreurResponse(
        Instant timestamp,
        int status,
        String erreur,
        String message,
        String chemin,
        Map<String, String> details
) {
}