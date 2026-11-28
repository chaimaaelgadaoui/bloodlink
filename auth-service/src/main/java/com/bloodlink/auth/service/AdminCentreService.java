package com.bloodlink.auth.service;

import com.bloodlink.auth.dto.CompteCentreResponse;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.CompteCentreIntrouvableException;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gestion des comptes des centres par l'administrateur [SCRUM-251]. */
@Service
public class AdminCentreService {

    private static final Logger log = LoggerFactory.getLogger(AdminCentreService.class);

    private final UtilisateurRepository utilisateurRepository;

    public AdminCentreService(UtilisateurRepository utilisateurRepository) {
        this.utilisateurRepository = utilisateurRepository;
    }

    /** Tous les comptes CENTRE, tries par nom (actifs et desactives). */
    @Transactional(readOnly = true)
    public List<CompteCentreResponse> lister() {
        return utilisateurRepository.findByRoleOrderByNomAsc(Role.CENTRE).stream()
                .map(CompteCentreResponse::depuis)
                .toList();
    }

    /**
     * Desactive (actif = false) ou reactive (actif = true) un compte CENTRE.
     * Rien n'est supprime : le centre ne peut plus se connecter, ses donnees restent.
     */
    @Transactional
    public CompteCentreResponse changerStatut(Long id, boolean actif) {
        Utilisateur centre = utilisateurRepository.findById(id)
                .filter(u -> u.getRole() == Role.CENTRE) // l'admin ne gere ici que les centres
                .orElseThrow(() -> new CompteCentreIntrouvableException(id));
        centre.setActif(actif);
        Utilisateur sauvegarde = utilisateurRepository.save(centre);
        log.info("Compte centre {} {} par l'administrateur", id, actif ? "reactive" : "desactive");
        return CompteCentreResponse.depuis(sauvegarde);
    }
}
