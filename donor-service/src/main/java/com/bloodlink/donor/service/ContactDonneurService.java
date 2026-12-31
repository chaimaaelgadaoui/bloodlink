package com.bloodlink.donor.service;

import com.bloodlink.donor.audit.AuditAcces;
import com.bloodlink.donor.dto.DonneurContactResponse;
import com.bloodlink.donor.exception.ProfilIntrouvableException;
import com.bloodlink.donor.repository.DonneurRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coordonnees d'un donneur pour les autres services (notification-service, request-service).
 * Chaque lecture est tracee dans le journal d'audit [SCRUM-109] (acteur = SERVICE) ;
 * un donneur introuvable leve ProfilIntrouvableException (404) et n'est pas trace.
 */
@Service
public class ContactDonneurService {

    private final DonneurRepository donneurRepository;

    public ContactDonneurService(DonneurRepository donneurRepository) {
        this.donneurRepository = donneurRepository;
    }

    /** Par id du COMPTE (X-User-Id) : la regle de BloodLink (donneurs-trouves, don-valide, reponses). */
    @Transactional(readOnly = true)
    @AuditAcces(action = "CONTACT_CONSULTE", type = "PROFIL", cible = AuditAcces.Cible.COMPTE_EN_ARGUMENT)
    public DonneurContactResponse parCompte(Long utilisateurId) {
        return donneurRepository.findByUtilisateurId(utilisateurId)
                .map(DonneurContactResponse::depuis)
                .orElseThrow(ProfilIntrouvableException::new);
    }

    /** Par id du PROFIL (Donneur.id) : seulement pour points-credites, qui porte l'id du profil. */
    @Transactional(readOnly = true)
    @AuditAcces(action = "CONTACT_CONSULTE", type = "PROFIL", cible = AuditAcces.Cible.DONNEUR_EN_ARGUMENT)
    public DonneurContactResponse parProfil(Long donneurId) {
        return donneurRepository.findById(donneurId)
                .map(DonneurContactResponse::depuis)
                .orElseThrow(ProfilIntrouvableException::new);
    }
}
