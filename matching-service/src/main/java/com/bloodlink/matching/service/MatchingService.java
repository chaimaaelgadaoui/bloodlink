package com.bloodlink.matching.service;

import com.bloodlink.matching.event.DemandeCreeeEvent;
import com.bloodlink.matching.event.DonneursTrouvesEvent.DonneurTrouve;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MatchingService {

    /**
     * Squelette : la logique (compatibilité sanguine, éligibilité, distance)
     * sera implémentée au prochain sprint.
     */
    public List<DonneurTrouve> trouverDonneurs(DemandeCreeeEvent demande) {
        // TODO : appeler donor-service, filtrer par compatibilité et distance
        return List.of();
    }
}