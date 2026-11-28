package com.bloodlink.auth.dto;

import java.util.List;

/** Codes de secours, affiches UNE seule fois (seule leur empreinte est gardee en base). */
public record ActivationDeuxFacteursResponse(List<String> codesSecours) {
}
