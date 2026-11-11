package com.bloodlink.center.dto;

import java.util.List;

/** Stocks saisis d'un centre + nombre de groupes en alerte. */
public record StockListeResponse(
        int nombreGroupesEnAlerte,
        List<StockResponse> stocks) {
}
