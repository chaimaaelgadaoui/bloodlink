package com.bloodlink.center.service;

import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.event.CentreStatutEvent;
import com.bloodlink.center.repository.CentreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applique l'evenement centre-statut a la fiche du centre. Rejouer le meme evenement ne change rien. */
@Service
public class CentreStatutService {

    private static final Logger log = LoggerFactory.getLogger(CentreStatutService.class);

    private final CentreRepository centreRepository;

    public CentreStatutService(CentreRepository centreRepository) {
        this.centreRepository = centreRepository;
    }

    /** @return vrai si la fiche a ete modifiee */
    @Transactional
    public boolean appliquer(CentreStatutEvent event) {
        if (event == null || event.utilisateurId() == null || event.actif() == null || event.dateChangement() == null) {
            log.warn("centre-statut ignore : utilisateurId, actif ou dateChangement manquant");
            return false;
        }
        Centre centre = centreRepository.findByUtilisateurId(event.utilisateurId()).orElse(null);
        if (centre == null) {
            // Evenement recu avant la creation de la fiche : il n'est pas garde pour plus tard (docs/kafka-events.md).
            // L'auth-service cree la fiche en meme temps que le compte, donc ce cas ne vient que d'une incoherence.
            log.warn("centre-statut ignore : aucune fiche centre pour ce compte (utilisateurId={})", event.utilisateurId());
            return false;
        }
        if (centre.getStatutModifieLe() != null && !event.dateChangement().isAfter(centre.getStatutModifieLe())) {
            log.info("centre-statut ignore : evenement plus ancien que le statut actuel (utilisateurId={})",
                    event.utilisateurId());
            return false;
        }
        centre.setActif(event.actif());
        centre.setStatutModifieLe(event.dateChangement());
        centreRepository.save(centre);
        log.info("Centre {} : actif={}", centre.getId(), event.actif());
        return true;
    }
}
