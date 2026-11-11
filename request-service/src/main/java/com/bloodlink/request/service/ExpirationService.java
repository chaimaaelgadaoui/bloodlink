package com.bloodlink.request.service;

import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.StatutDemande;
import com.bloodlink.request.enums.StatutDon;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ExpirationService {

    private static final Logger log = LoggerFactory.getLogger(ExpirationService.class);
    static final Set<StatutDemande> STATUTS_OUVERTS = EnumSet.of(StatutDemande.EN_ATTENTE, StatutDemande.EN_COURS);

    private final DemandeDonRepository demandeRepository;
    private final DonRepository donRepository;

    /**
     * Passe en EXPIREE les demandes ouvertes dont la date d'expiration est dépassée,
     * et annule leurs dons encore PLANIFIE. Renvoie le nombre de demandes expirées.
     */
    @Transactional
    public int expirer(LocalDateTime maintenant) {
        List<DemandeDon> depassees =
                demandeRepository.findByStatutInAndDateExpirationBefore(STATUTS_OUVERTS, maintenant);

        for (DemandeDon demande : depassees) {
            demande.setStatut(StatutDemande.EXPIREE);
            List<Don> planifies = donRepository.findByDemandeIdAndStatut(demande.getId(), StatutDon.PLANIFIE);
            planifies.forEach(d -> d.setStatut(StatutDon.ANNULE));
            log.info("Demande {} expirée ({} don(s) planifié(s) annulé(s))", demande.getId(), planifies.size());
        }
        return depassees.size();
    }

    /** Demandes proposées aux donneurs : ouvertes et non expirées. */
    @Transactional(readOnly = true)
    public List<DemandeResponse> demandesProposees(LocalDateTime maintenant) {
        return demandeRepository.findByStatutIn(STATUTS_OUVERTS).stream()
                .filter(d -> d.getDateExpiration() == null || d.getDateExpiration().isAfter(maintenant))
                .sorted(Comparator.comparing(DemandeDon::getDateCreation).reversed())
                .map(DemandeResponse::from)
                .toList();
    }
}