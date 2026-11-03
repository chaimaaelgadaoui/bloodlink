package com.bloodlink.matching.service;

import com.bloodlink.matching.domain.CompatibiliteSanguine;
import com.bloodlink.matching.domain.GroupeSanguin;
import com.bloodlink.matching.event.DemandeCreeeEvent;
import com.bloodlink.matching.event.DonneursTrouvesEvent.DonneurTrouve;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);

    public List<DonneurTrouve> trouverDonneurs(DemandeCreeeEvent demande) {
        GroupeSanguin receveur = GroupeSanguin.valueOf(demande.groupeSanguin());
        Set<GroupeSanguin> groupesCompatibles = CompatibiliteSanguine.donneursCompatibles(receveur);
        log.info("Groupes donneurs compatibles pour {} : {}", receveur, groupesCompatibles);

        // TODO SCRUM-65 : récupérer les donneurs de ces groupes (donor-service),
        // puis filtrer par éligibilité et par distance
        return List.of();
    }
}