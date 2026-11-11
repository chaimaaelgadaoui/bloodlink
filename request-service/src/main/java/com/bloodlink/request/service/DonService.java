package com.bloodlink.request.service;

import com.bloodlink.request.dto.DonResponse;
import com.bloodlink.request.dto.ValiderDonRequest;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.StatutDemande;
import com.bloodlink.request.enums.StatutDon;
import com.bloodlink.request.kafka.DonValideProducer;
import com.bloodlink.request.repository.DonRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class DonService {

    private static final Logger log = LoggerFactory.getLogger(DonService.class);

    private final DonRepository donRepository;
    private final DonValideProducer producer;

    @Transactional
    public DonResponse valider(Long donId, ValiderDonRequest req) {
        Don don = donRepository.findById(donId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Don " + donId + " introuvable"));

        if (don.getStatut() != StatutDon.PLANIFIE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le don " + donId + " ne peut pas être validé (statut " + don.getStatut() + ")");
        }

        LocalDateTime maintenant = LocalDateTime.now();
        don.setStatut(StatutDon.VALIDE);
        don.setValidePar(req.validePar());
        don.setDateValidation(maintenant);
        if (don.getDateDon() == null) {
            don.setDateDon(maintenant);
        }

        // Si la quantité demandée est atteinte, la demande est satisfaite
        DemandeDon demande = don.getDemande();
        int totalValide = donRepository.findByDemandeIdAndStatut(demande.getId(), StatutDon.VALIDE).stream()
                .filter(d -> !Objects.equals(d.getId(), don.getId()))
                .mapToInt(Don::getQuantite)
                .sum() + don.getQuantite();
        if (totalValide >= demande.getQuantiteRequise() && demande.getStatut() != StatutDemande.ANNULEE) {
            demande.setStatut(StatutDemande.SATISFAITE);
        }

        donRepository.save(don);
        producer.publier(don);
        log.info("Don {} validé par {} ({} / {} poche(s) pour la demande {})",
                donId, req.validePar(), totalValide, demande.getQuantiteRequise(), demande.getId());
        return DonResponse.from(don);
    }

    @Transactional(readOnly = true)
    public List<DonResponse> listerParDemande(Long demandeId) {
        return donRepository.findByDemandeId(demandeId).stream().map(DonResponse::from).toList();
    }
}