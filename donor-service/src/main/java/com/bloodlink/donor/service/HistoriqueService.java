package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.DonResponse;
import com.bloodlink.donor.repository.DonHistoriqueRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Historique des dons d'un donneur [SCRUM-73]. */
@Service
public class HistoriqueService {

    private final DonHistoriqueRepository historiqueRepository;

    public HistoriqueService(DonHistoriqueRepository historiqueRepository) {
        this.historiqueRepository = historiqueRepository;
    }

    /** Les dons du donneur (id du profil), du plus recent au plus ancien. */
    @Transactional(readOnly = true)
    @com.bloodlink.donor.audit.AuditAcces(action = "HISTORIQUE_CONSULTE", type = "HISTORIQUE",
            cible = com.bloodlink.donor.audit.AuditAcces.Cible.DONNEUR_EN_ARGUMENT)
    public List<DonResponse> dons(Long donneurId) {
        return historiqueRepository.findByDonneurIdOrderByDateDonDesc(donneurId).stream()
                .map(DonResponse::from)
                .toList();
    }
}