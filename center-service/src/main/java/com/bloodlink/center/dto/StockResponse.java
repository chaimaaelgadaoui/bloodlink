package com.bloodlink.center.dto;

import java.time.Instant;

import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;

/** Stock d'un groupe. enAlerte est calcule a la lecture : quantitePoches &lt; seuilAlerte. */
public record StockResponse(
        GroupeSanguin groupeSanguin,
        int quantitePoches,
        int seuilAlerte,
        boolean enAlerte,
        Instant dateMAJ) {

    public static StockResponse from(StockSang stock) {
        return new StockResponse(stock.getGroupeSanguin(), stock.getQuantitePoches(), stock.getSeuilAlerte(),
                stock.getQuantitePoches() < stock.getSeuilAlerte(), stock.getDateMAJ());
    }
}
