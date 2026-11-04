package com.bloodlink.request.service;

import com.bloodlink.request.dto.RepondreRequest;
import com.bloodlink.request.dto.ReponseDonneurResponse;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.entity.ReponseDonneur;
import com.bloodlink.request.enums.StatutDemande;
import com.bloodlink.request.enums.StatutDon;
import com.bloodlink.request.enums.TypeReponse;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonRepository;
import com.bloodlink.request.repository.ReponseDonneurRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ReponseService {

    private static final Logger log = LoggerFactory.getLogger(ReponseService.class);
    private static final Set<StatutDemande> STATUTS_OUVERTS =
            EnumSet.of(StatutDemande.EN_ATTENTE, StatutDemande.EN_COURS);

    private final DemandeDonRepository demandeRepository;
    private final ReponseDonneurRepository reponseRepository;
    private final DonRepository donRepository;

    @Transactional
    public ReponseDonneurResponse repondre(Long demandeId, RepondreRequest req) {
        DemandeDon demande = demandeRepository.findById(demandeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Demande " + demandeId + " introuvable"));

        if (!STATUTS_OUVERTS.contains(demande.getStatut())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La demande n'est plus ouverte (" + demande.getStatut() + ")");
        }
        if (demande.getDateExpiration() != null && demande.getDateExpiration().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La demande a expiré");
        }
        if (reponseRepository.existsByDemandeIdAndDonneurId(demandeId, req.donneurId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le donneur " + req.donneurId() + " a déjà répondu à cette demande");
        }

        ReponseDonneur reponse = reponseRepository.save(ReponseDonneur.builder()
                .demande(demande)
                .donneurId(req.donneurId())
                .reponse(req.reponse())
                .build());

        Long donId = null;
        if (req.reponse() == TypeReponse.CONFIRME) {
            Don don = donRepository.save(Don.builder()
                    .demande(demande)
                    .donneurId(req.donneurId())
                    .quantite(1)
                    .statut(StatutDon.PLANIFIE)
                    .build());
            donId = don.getId();
            if (demande.getStatut() == StatutDemande.EN_ATTENTE) {
                demande.setStatut(StatutDemande.EN_COURS);
            }
        }

        log.info("Réponse {} du donneur {} à la demande {} (don créé : {})",
                req.reponse(), req.donneurId(), demandeId, donId);
        return ReponseDonneurResponse.from(reponse, donId);
    }

    @Transactional(readOnly = true)
    public List<ReponseDonneurResponse> lister(Long demandeId) {
        return reponseRepository.findByDemandeIdOrderByDateReponseDesc(demandeId).stream()
                .map(r -> ReponseDonneurResponse.from(r, null))
                .toList();
    }
}