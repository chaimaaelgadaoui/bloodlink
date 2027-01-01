package com.bloodlink.center.service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.bloodlink.center.dto.CentreResponse;
import com.bloodlink.center.dto.ReserveCentreResponse;
import com.bloodlink.center.dto.ReserveGroupeResponse;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.StockSangRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reserves publiques de tous les centres (page d'accueil et page Reserves, sans connexion). */
@Service
public class ReserveService {

    private final CentreRepository centreRepository;
    private final StockSangRepository stockRepository;

    public ReserveService(CentreRepository centreRepository, StockSangRepository stockRepository) {
        this.centreRepository = centreRepository;
        this.stockRepository = stockRepository;
    }

    @Transactional(readOnly = true)
    public List<ReserveCentreResponse> reservesPubliques() {
        Map<Long, Map<GroupeSanguin, StockSang>> parCentre = new java.util.HashMap<>();
        for (StockSang s : stockRepository.findAll()) {
            parCentre.computeIfAbsent(s.getCentre().getId(), k -> new EnumMap<>(GroupeSanguin.class))
                    .put(s.getGroupeSanguin(), s);
        }
        return centreRepository.findAll().stream()
                .filter(c -> c.isActif())                 // un centre desactive par l'administrateur n'est plus affiche
                .sorted(Comparator.comparing(c -> c.getNom().toLowerCase()))
                .map(c -> {
                    Map<GroupeSanguin, StockSang> stocks = parCentre.getOrDefault(c.getId(), Map.of());
                    List<ReserveGroupeResponse> groupes = Arrays.stream(GroupeSanguin.values())
                            .map(g -> {
                                StockSang s = stocks.get(g);
                                return new ReserveGroupeResponse(g, s == null ? 0 : s.getQuantitePoches(),
                                        s == null ? 0 : s.getSeuilAlerte());
                            })
                            .toList();
                    return new ReserveCentreResponse(CentreResponse.from(c), groupes);
                })
                .toList();
    }
}
