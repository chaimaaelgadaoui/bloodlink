package com.bloodlink.matching.service;

import com.bloodlink.matching.client.DonneurDto;
import com.bloodlink.matching.client.DonorClient;
import com.bloodlink.matching.domain.CompatibiliteSanguine;
import com.bloodlink.matching.domain.Distance;
import com.bloodlink.matching.domain.GroupeSanguin;
import com.bloodlink.matching.event.DemandeCreeeEvent;
import com.bloodlink.matching.event.DonneursTrouvesEvent.DonneurTrouve;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);
    private static final Set<String> STATUTS_INELIGIBLES =
            Set.of("NON_ELIGIBLE", "INELIGIBLE", "SUSPENDU", "TEMPORAIREMENT_INELIGIBLE");

    private final DonorClient donorClient;
    private final double rayonKm;
    private final int delaiMinJours;

    public MatchingService(DonorClient donorClient,
                           @Value("${bloodlink.matching.rayon-km:10}") double rayonKm,
                           @Value("${bloodlink.matching.delai-min-jours:56}") int delaiMinJours) {
        this.donorClient = donorClient;
        this.rayonKm = rayonKm;
        this.delaiMinJours = delaiMinJours;
    }

    public List<DonneurTrouve> trouverDonneurs(DemandeCreeeEvent demande) {
        GroupeSanguin receveur = GroupeSanguin.depuis(demande.groupeSanguin());
        if (receveur == null) {
            log.warn("Groupe sanguin inconnu : {}", demande.groupeSanguin());
            return List.of();
        }
        Set<GroupeSanguin> groupesCompatibles = CompatibiliteSanguine.donneursCompatibles(receveur);
        log.info("Groupes donneurs compatibles pour {} : {}", receveur, groupesCompatibles);

        if (demande.latitude() == null || demande.longitude() == null) {
            log.warn("Demande {} sans position : impossible de calculer les distances", demande.demandeId());
            return List.of();
        }

        List<DonneurDto> candidats;
        try {
            candidats = donorClient.rechercherParGroupes(groupesCompatibles);
        } catch (RuntimeException e) {
            log.error("donor-service indisponible : {}", e.getMessage());
            return List.of();
        }

        List<DonneurTrouve> retenus = filtrer(receveur, demande.latitude(), demande.longitude(),
                candidats, LocalDate.now());
        log.info("{} donneur(s) retenu(s) sur {} candidat(s) (rayon {} km)",
                retenus.size(), candidats.size(), rayonKm);
        return retenus;
    }

    List<DonneurTrouve> filtrer(GroupeSanguin receveur, double lat, double lon,
                                List<DonneurDto> candidats, LocalDate aujourdhui) {
        return candidats.stream()
                .filter(d -> {
                    GroupeSanguin g = GroupeSanguin.depuis(d.groupeSanguin());
                    return g != null && CompatibiliteSanguine.estCompatible(g, receveur);
                })
                .filter(d -> estEligible(d, aujourdhui))
                .filter(d -> d.latitude() != null && d.longitude() != null)
                .map(d -> new DonneurTrouve(d.id(),
                        arrondir(Distance.haversineKm(lat, lon, d.latitude(), d.longitude()))))
                .filter(t -> t.distanceKm() <= rayonKm)
                .sorted(Comparator.comparingDouble(DonneurTrouve::distanceKm))
                .toList();
    }

    /**
     * Éligible si : statut non inéligible, 18 à 65 ans, au moins 50 kg,
     * et dernier don il y a au moins `delaiMinJours` jours (ou jamais donné).
     */
    boolean estEligible(DonneurDto d, LocalDate aujourdhui) {
        if (d.statutEligibilite() != null
                && STATUTS_INELIGIBLES.contains(d.statutEligibilite().trim().toUpperCase())) {
            return false;
        }
        if (d.dateNaissance() != null) {
            int age = Period.between(d.dateNaissance(), aujourdhui).getYears();
            if (age < 18 || age > 65) return false;
        }
        if (d.poids() != null && d.poids() > 0 && d.poids() < 50) {
            return false;
        }
        return d.dateDernierDon() == null
                || !d.dateDernierDon().plusDays(delaiMinJours).isAfter(aujourdhui);
    }

    private static double arrondir(double km) {
        return Math.round(km * 10) / 10.0;
    }
}